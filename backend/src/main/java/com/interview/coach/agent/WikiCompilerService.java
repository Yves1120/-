package com.interview.coach.agent;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.interview.coach.common.WikiPageType;
import com.interview.coach.entity.KnowledgeArticle;
import com.interview.coach.entity.WikiLink;
import com.interview.coach.entity.WikiLog;
import com.interview.coach.entity.WikiPage;
import com.interview.coach.mapper.KnowledgeArticleMapper;
import com.interview.coach.mapper.WikiLinkMapper;
import com.interview.coach.mapper.WikiLogMapper;
import com.interview.coach.mapper.WikiPageMapper;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.SystemMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.response.ChatResponse;
import dev.langchain4j.model.openai.OpenAiChatModel;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Wiki 编译服务：LLM Wiki 模式的核心。
 *
 * 两步 CoT 摄入：
 * 1. Analyze：LLM 读取原始 knowledge_article，提取概念、面试题、摘要、链接
 * 2. Generate：LLM 根据分析结果生成结构化 Wiki 页面正文
 *
 * 编译完成后：
 * - 持久化 CONCEPT/QUESTION/SUMMARY 页到 wiki_page
 * - 向量化页面并存入 wiki_page.embedding
 * - 建立 wiki_link 互链（同源 DIRECT + 概念亲和 CONCEPT_AFFINITY）
 * - 更新 INDEX 目录页
 * - 写入 wiki_log 操作日志
 *
 * 增量缓存：对 article.title+content 做 SHA256，未变化则跳过。
 */
@Slf4j
@Service
public class WikiCompilerService {

    private final OpenAiChatModel openAiChatModel;
    private final LlmCircuitBreaker circuitBreaker;
    private final WikiEmbeddingService embeddingService;
    private final WikiPageMapper wikiPageMapper;
    private final WikiLinkMapper wikiLinkMapper;
    private final WikiLogMapper wikiLogMapper;
    private final KnowledgeArticleMapper knowledgeArticleMapper;

    private static final int MAX_CONCEPTS = 5;
    private static final int MAX_QUESTIONS = 5;
    private static final int MAX_EXISTING_TITLES = 50;
    private static final int EMBED_TEXT_MAX_LEN = 2000;

    public WikiCompilerService(OpenAiChatModel openAiChatModel,
                               LlmCircuitBreaker circuitBreaker,
                               WikiEmbeddingService embeddingService,
                               WikiPageMapper wikiPageMapper,
                               WikiLinkMapper wikiLinkMapper,
                               WikiLogMapper wikiLogMapper,
                               KnowledgeArticleMapper knowledgeArticleMapper) {
        this.openAiChatModel = openAiChatModel;
        this.circuitBreaker = circuitBreaker;
        this.embeddingService = embeddingService;
        this.wikiPageMapper = wikiPageMapper;
        this.wikiLinkMapper = wikiLinkMapper;
        this.wikiLogMapper = wikiLogMapper;
        this.knowledgeArticleMapper = knowledgeArticleMapper;
    }

    // ===================== 摄入入口 =====================

    /**
     * 异步摄入单篇文章。在 KnowledgeService.create/update 后触发。
     * 延迟 500ms 等待事务提交后再读取。
     */
    @Async("agentExecutor")
    public void ingest(Long articleId) {
        try {
            Thread.sleep(500);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return;
        }
        doIngest(articleId);
    }

    /**
     * 全量重建：遍历所有已发布文章并逐篇摄入。同步执行。
     */
    public String rebuildAll() {
        List<KnowledgeArticle> articles = knowledgeArticleMapper.selectList(
                new LambdaQueryWrapper<KnowledgeArticle>()
                        .eq(KnowledgeArticle::getStatus, "PUBLISHED")
                        .orderByAsc(KnowledgeArticle::getId)
        );
        log.info("[Wiki] rebuildAll 开始，共 {} 篇文章", articles.size());

        int success = 0, skipped = 0, failed = 0;
        for (KnowledgeArticle article : articles) {
            try {
                Status s = doIngest(article.getId());
                switch (s) {
                    case SUCCESS -> success++;
                    case SKIPPED -> skipped++;
                    case FAILED -> failed++;
                }
            } catch (Exception e) {
                log.error("[Wiki] rebuildAll 处理异常 id={}", article.getId(), e);
                failed++;
            }
        }
        String msg = String.format("rebuildAll 完成: %d 篇成功, %d 篇跳过, %d 篇失败",
                success, skipped, failed);
        log.info("[Wiki] {}", msg);
        return msg;
    }

    // ===================== 核心逻辑 =====================

    private enum Status { SUCCESS, SKIPPED, FAILED }

    private Status doIngest(Long articleId) {
        KnowledgeArticle article = knowledgeArticleMapper.selectById(articleId);
        if (article == null) {
            log.warn("[Wiki] 文章不存在: {}", articleId);
            writeLog("INGEST", "ARTICLE", articleId, "文章不存在", "FAILED");
            return Status.FAILED;
        }

        // SHA256 增量缓存
        String hash = sha256(article.getTitle() + "\n"
                + (article.getContent() != null ? article.getContent() : ""));
        List<WikiPage> existing = wikiPageMapper.selectList(
                new LambdaQueryWrapper<WikiPage>()
                        .apply("FIND_IN_SET({0}, sources) > 0", articleId)
                        .ne(WikiPage::getPageType, WikiPageType.INDEX.getValue())
        );
        if (!existing.isEmpty()
                && existing.stream().anyMatch(p -> hash.equals(p.getSourceHash()))) {
            log.info("[Wiki] 文章内容未变化，跳过: id={}, title={}", articleId, article.getTitle());
            writeLog("INGEST", "ARTICLE", articleId, "内容未变化", "SKIPPED");
            return Status.SKIPPED;
        }

        // 删除旧页面及关联链接
        deleteOldPages(existing);

        // Step 1: 分析
        String existingTitles = getExistingTitles(article.getPosition());
        String analysisText = callLlm(
                "你是知识库分析专家。分析文章并输出结构化JSON，不要输出其他内容。",
                buildAnalyzePrompt(article, existingTitles)
        );
        if (analysisText == null) {
            writeLog("INGEST", "ARTICLE", articleId, "分析步骤LLM调用失败", "FAILED");
            return Status.FAILED;
        }
        JSONObject analysis = extractJson(analysisText);
        if (analysis == null) {
            writeLog("INGEST", "ARTICLE", articleId, "分析步骤JSON解析失败", "FAILED");
            return Status.FAILED;
        }

        // Step 2: 生成
        String generateText = callLlm(
                "你是技术Wiki编写专家。根据分析结果生成结构化的Wiki页面内容，只输出JSON。",
                buildGeneratePrompt(analysis)
        );
        if (generateText == null) {
            writeLog("INGEST", "ARTICLE", articleId, "生成步骤LLM调用失败", "FAILED");
            return Status.FAILED;
        }
        JSONObject generated = extractJson(generateText);
        if (generated == null) {
            writeLog("INGEST", "ARTICLE", articleId, "生成步骤JSON解析失败", "FAILED");
            return Status.FAILED;
        }

        // 持久化页面
        String sourcesStr = String.valueOf(articleId);
        List<WikiPage> createdPages = new ArrayList<>();

        createdPages.addAll(createConceptPages(generated, article, sourcesStr, hash));
        createdPages.addAll(createQuestionPages(generated, article, sourcesStr, hash));
        createSummaryPage(generated, article, sourcesStr, hash, createdPages);

        if (createdPages.isEmpty()) {
            writeLog("INGEST", "ARTICLE", articleId, "未生成任何Wiki页", "FAILED");
            return Status.FAILED;
        }

        // 向量化
        embedPages(createdPages);

        // 建立互链
        createInternalLinks(createdPages);
        JSONArray linkTitles = analysis.getJSONArray("links");
        createExternalLinks(createdPages, linkTitles);

        // 更新目录页
        updateIndexPage(article.getPosition());

        writeLog("INGEST", "ARTICLE", articleId,
                String.format("生成 %d 页Wiki", createdPages.size()), "SUCCESS");
        log.info("[Wiki] ingest 成功: id={}, title={}, 生成 {} 页",
                articleId, article.getTitle(), createdPages.size());
        return Status.SUCCESS;
    }

    // ===================== 页面创建 =====================

    private List<WikiPage> createConceptPages(JSONObject generated, KnowledgeArticle article,
                                               String sourcesStr, String hash) {
        List<WikiPage> pages = new ArrayList<>();
        JSONArray concepts = generated.getJSONArray("concepts");
        if (concepts == null) return pages;
        int limit = Math.min(concepts.size(), MAX_CONCEPTS);
        for (int i = 0; i < limit; i++) {
            JSONObject c = concepts.getJSONObject(i);
            WikiPage page = new WikiPage();
            page.setPageType(WikiPageType.CONCEPT.getValue());
            page.setTitle(c.getStr("title"));
            page.setContent(c.getStr("content"));
            page.setPosition(article.getPosition());
            page.setDifficulty(article.getDifficulty());
            String tags = c.getStr("tags");
            page.setTags(tags != null && !tags.isEmpty() ? tags : article.getTags());
            page.setSources(sourcesStr);
            page.setSourceHash(hash);
            page.setVersion(1);
            wikiPageMapper.insert(page);
            pages.add(page);
        }
        return pages;
    }

    private List<WikiPage> createQuestionPages(JSONObject generated, KnowledgeArticle article,
                                                String sourcesStr, String hash) {
        List<WikiPage> pages = new ArrayList<>();
        JSONArray questions = generated.getJSONArray("questions");
        if (questions == null) return pages;
        int limit = Math.min(questions.size(), MAX_QUESTIONS);
        for (int i = 0; i < limit; i++) {
            JSONObject q = questions.getJSONObject(i);
            WikiPage page = new WikiPage();
            page.setPageType(WikiPageType.QUESTION.getValue());
            page.setTitle(q.getStr("question"));
            page.setContent(q.getStr("answer"));
            page.setPosition(article.getPosition());
            String diff = q.getStr("difficulty");
            page.setDifficulty(diff != null && !diff.isEmpty() ? diff : article.getDifficulty());
            page.setTags(article.getTags());
            page.setSources(sourcesStr);
            page.setSourceHash(hash);
            page.setVersion(1);
            wikiPageMapper.insert(page);
            pages.add(page);
        }
        return pages;
    }

    private void createSummaryPage(JSONObject generated, KnowledgeArticle article,
                                   String sourcesStr, String hash, List<WikiPage> createdPages) {
        String summary = generated.getStr("summary");
        if (summary == null || summary.isBlank()) return;
        WikiPage page = new WikiPage();
        page.setPageType(WikiPageType.SUMMARY.getValue());
        page.setTitle(article.getTitle() + " - 摘要");
        page.setContent(summary);
        page.setPosition(article.getPosition());
        page.setDifficulty(article.getDifficulty());
        page.setTags(article.getTags());
        page.setSources(sourcesStr);
        page.setSourceHash(hash);
        page.setVersion(1);
        wikiPageMapper.insert(page);
        createdPages.add(page);
    }

    // ===================== 向量化 =====================

    private void embedPages(List<WikiPage> pages) {
        if (!embeddingService.ready() || pages.isEmpty()) return;
        List<String> texts = pages.stream()
                .map(p -> truncate(p.getTitle() + " " + p.getContent(), EMBED_TEXT_MAX_LEN))
                .collect(Collectors.toList());
        List<float[]> embeddings = embeddingService.embedBatch(texts);
        for (int i = 0; i < pages.size() && i < embeddings.size(); i++) {
            WikiPage page = pages.get(i);
            page.setEmbedding(embeddingService.toCsv(embeddings.get(i)));
            wikiPageMapper.updateById(page);
        }
    }

    // ===================== 互链 =====================

    /** 同源页面互链（DIRECT）。 */
    private void createInternalLinks(List<WikiPage> pages) {
        for (int i = 0; i < pages.size(); i++) {
            for (int j = i + 1; j < pages.size(); j++) {
                WikiLink link = new WikiLink();
                link.setSourcePageId(pages.get(i).getId());
                link.setTargetPageId(pages.get(j).getId());
                link.setLinkType("DIRECT");
                link.setWeight(1.0f);
                wikiLinkMapper.insert(link);
            }
        }
    }

    /** 与已有 Wiki 页面的概念亲和链接。 */
    private void createExternalLinks(List<WikiPage> createdPages, JSONArray linkTitles) {
        if (linkTitles == null || linkTitles.isEmpty()) return;
        Set<String> titles = new HashSet<>();
        Set<Long> createdIds = createdPages.stream()
                .map(WikiPage::getId).collect(Collectors.toSet());
        for (int i = 0; i < linkTitles.size(); i++) {
            String t = linkTitles.getStr(i);
            if (t != null && !t.isBlank()) titles.add(t.trim());
        }
        for (String title : titles) {
            List<WikiPage> matches = wikiPageMapper.selectList(
                    new LambdaQueryWrapper<WikiPage>().eq(WikiPage::getTitle, title)
            );
            for (WikiPage target : matches) {
                if (createdIds.contains(target.getId())) continue;
                for (WikiPage source : createdPages) {
                    WikiLink link = new WikiLink();
                    link.setSourcePageId(source.getId());
                    link.setTargetPageId(target.getId());
                    link.setLinkType("CONCEPT_AFFINITY");
                    link.setWeight(0.7f);
                    wikiLinkMapper.insert(link);
                }
            }
        }
    }

    // ===================== 目录页 =====================

    private void updateIndexPage(String position) {
        List<WikiPage> pages = wikiPageMapper.selectList(
                new LambdaQueryWrapper<WikiPage>()
                        .eq(WikiPage::getPosition, position)
                        .ne(WikiPage::getPageType, WikiPageType.INDEX.getValue())
                        .orderByAsc(WikiPage::getPageType)
        );
        if (pages.isEmpty()) return;

        StringBuilder sb = new StringBuilder();
        String posName = position != null ? position : "通用";
        sb.append("# ").append(posName).append(" 知识目录\n\n");

        appendSection(sb, "## 知识点", pages, "CONCEPT");
        appendSection(sb, "## 面试题", pages, "QUESTION");
        appendSection(sb, "## 摘要", pages, "SUMMARY");

        WikiPage index = wikiPageMapper.selectOne(
                new LambdaQueryWrapper<WikiPage>()
                        .eq(WikiPage::getPageType, WikiPageType.INDEX.getValue())
                        .eq(WikiPage::getPosition, position)
                        .last("LIMIT 1")
        );
        if (index == null) {
            index = new WikiPage();
            index.setPageType(WikiPageType.INDEX.getValue());
            index.setTitle(posName + " 知识目录");
            index.setContent(sb.toString());
            index.setPosition(position);
            index.setVersion(1);
            wikiPageMapper.insert(index);
        } else {
            index.setContent(sb.toString());
            index.setVersion(index.getVersion() != null ? index.getVersion() + 1 : 2);
            wikiPageMapper.updateById(index);
        }

        // 向量化目录页
        if (embeddingService.ready()) {
            float[] emb = embeddingService.embed(
                    truncate(index.getTitle() + " " + index.getContent(), EMBED_TEXT_MAX_LEN));
            if (emb != null) {
                index.setEmbedding(embeddingService.toCsv(emb));
                wikiPageMapper.updateById(index);
            }
        }

        // 目录页 -> 各页 DIRECT 链接
        wikiLinkMapper.delete(new LambdaQueryWrapper<WikiLink>()
                .eq(WikiLink::getSourcePageId, index.getId()));
        for (WikiPage p : pages) {
            WikiLink link = new WikiLink();
            link.setSourcePageId(index.getId());
            link.setTargetPageId(p.getId());
            link.setLinkType("DIRECT");
            link.setWeight(1.0f);
            wikiLinkMapper.insert(link);
        }
    }

    private void appendSection(StringBuilder sb, String heading,
                               List<WikiPage> pages, String type) {
        List<WikiPage> filtered = pages.stream()
                .filter(p -> type.equals(p.getPageType()))
                .collect(Collectors.toList());
        if (filtered.isEmpty()) return;
        sb.append(heading).append("\n");
        for (WikiPage p : filtered) {
            sb.append("- ").append(p.getTitle()).append("\n");
        }
        sb.append("\n");
    }

    // ===================== LLM 调用 =====================

    private String callLlm(String systemPrompt, String userPrompt) {
        if (!circuitBreaker.allowRequest()) {
            log.warn("[Wiki] 熔断器开启，跳过LLM调用");
            return null;
        }
        try {
            List<ChatMessage> messages = List.of(
                    SystemMessage.from(systemPrompt),
                    UserMessage.from(userPrompt)
            );
            ChatRequest chatRequest = ChatRequest.builder().messages(messages).build();
            ChatResponse response = openAiChatModel.chat(chatRequest);
            circuitBreaker.recordSuccess();
            return response.aiMessage().text();
        } catch (Exception e) {
            circuitBreaker.recordFailure();
            log.error("[Wiki] LLM调用失败: {}", e.getMessage());
            return null;
        }
    }

    private String buildAnalyzePrompt(KnowledgeArticle article, String existingTitles) {
        return "请分析以下面试知识文章，提取核心概念和面试题。\n\n"
                + "文章标题：" + article.getTitle() + "\n"
                + "文章内容：" + (article.getContent() != null ? article.getContent() : "") + "\n"
                + "标签：" + (article.getTags() != null ? article.getTags() : "") + "\n"
                + "分类：" + (article.getCategory() != null ? article.getCategory() : "") + "\n"
                + "职位方向：" + (article.getPosition() != null ? article.getPosition() : "") + "\n"
                + "难度：" + (article.getDifficulty() != null ? article.getDifficulty() : "") + "\n\n"
                + "已有的Wiki页面标题（如有相关请标记链接）：\n" + existingTitles + "\n\n"
                + "请输出JSON（不要输出其他内容）：\n"
                + "{\"concepts\":[{\"title\":\"概念标题\",\"brief\":\"该概念应包含的核心内容概述\"}],"
                + "\"questions\":[{\"question\":\"面试问题\",\"brief\":\"答案要点\",\"difficulty\":\"easy\"}],"
                + "\"summary\":\"文章摘要(50-100字)\","
                + "\"links\":[\"相关已有Wiki页面标题\"]}";
    }

    private String buildGeneratePrompt(JSONObject analysis) {
        return "根据以下分析结果，为每个概念和问题生成结构化的Wiki页面正文。\n\n"
                + "分析结果：\n" + analysis.toString() + "\n\n"
                + "要求：\n"
                + "1. 概念页：包含定义、原理、示例、最佳实践等结构化内容\n"
                + "2. 问题页：包含清晰的参考答案，结构化呈现\n"
                + "3. 摘要页：凝练的文章摘要\n\n"
                + "输出JSON（不要输出其他内容）：\n"
                + "{\"concepts\":[{\"title\":\"\",\"content\":\"结构化正文\",\"tags\":\"tag1,tag2\"}],"
                + "\"questions\":[{\"question\":\"\",\"answer\":\"结构化答案\",\"difficulty\":\"medium\"}],"
                + "\"summary\":\"\"}";
    }

    // ===================== 辅助方法 =====================

    private void deleteOldPages(List<WikiPage> oldPages) {
        for (WikiPage p : oldPages) {
            wikiLinkMapper.delete(new LambdaQueryWrapper<WikiLink>()
                    .eq(WikiLink::getSourcePageId, p.getId())
                    .or().eq(WikiLink::getTargetPageId, p.getId()));
            wikiPageMapper.deleteById(p.getId());
        }
    }

    private String getExistingTitles(String position) {
        List<WikiPage> pages = wikiPageMapper.selectList(
                new LambdaQueryWrapper<WikiPage>()
                        .ne(WikiPage::getPageType, WikiPageType.INDEX.getValue())
                        .orderByDesc(WikiPage::getCreateTime)
                        .last("LIMIT " + MAX_EXISTING_TITLES)
        );
        if (pages.isEmpty()) return "（暂无已有页面）";
        return pages.stream()
                .map(WikiPage::getTitle)
                .collect(Collectors.joining("\n"));
    }

    private void writeLog(String operation, String targetType, Long targetId,
                          String detail, String status) {
        try {
            WikiLog entry = new WikiLog();
            entry.setOperation(operation);
            entry.setTargetType(targetType);
            entry.setTargetId(targetId);
            entry.setDetail(detail);
            entry.setStatus(status);
            wikiLogMapper.insert(entry);
        } catch (Exception e) {
            log.error("[Wiki] 写日志失败", e);
        }
    }

    private String sha256(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] hash = md.digest(input.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(hash.length * 2);
            for (byte b : hash) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (Exception e) {
            return "";
        }
    }

    private String truncate(String s, int max) {
        if (s == null) return "";
        return s.length() <= max ? s : s.substring(0, max);
    }

    private JSONObject extractJson(String text) {
        if (text == null || text.isBlank()) return null;
        String cleaned = text.trim();
        int start = cleaned.indexOf('{');
        int end = cleaned.lastIndexOf('}');
        if (start >= 0 && end > start) {
            cleaned = cleaned.substring(start, end + 1);
        }
        try {
            return JSONUtil.parseObj(cleaned);
        } catch (Exception e) {
            log.error("[Wiki] JSON解析失败: {}", e.getMessage());
            return null;
        }
    }
}