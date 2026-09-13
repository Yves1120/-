package com.interview.coach.agent;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.interview.coach.entity.KnowledgeArticle;
import com.interview.coach.mapper.KnowledgeArticleMapper;
import dev.langchain4j.agent.tool.Tool;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

@Slf4j
@Component
public class KnowledgeSearchTool {

    private final KnowledgeArticleMapper knowledgeArticleMapper;
    private final VectorSearchService vectorSearchService;
    private final RagSearchService ragSearchService;
    private final WikiQueryService wikiQueryService;
    private final LlmResponseCache searchCache;
    private final ConcurrentHashMap<String, Set<String>> sessionAskedQuestions = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Long> sessionTimestamps = new ConcurrentHashMap<>();

    @Value("${difficulty.session-expire-minutes:30}")
    private long sessionExpireMinutes;

    public KnowledgeSearchTool(KnowledgeArticleMapper knowledgeArticleMapper,
                               VectorSearchService vectorSearchService,
                               RagSearchService ragSearchService,
                               WikiQueryService wikiQueryService,
                               LlmResponseCache searchCache) {
        this.knowledgeArticleMapper = knowledgeArticleMapper;
        this.vectorSearchService = vectorSearchService;
        this.ragSearchService = ragSearchService;
        this.wikiQueryService = wikiQueryService;
        this.searchCache = searchCache;
    }

    public void markQuestionAsked(String sessionId, String question) {
        if (sessionId == null || question == null) return;
        sessionTimestamps.put(sessionId, System.currentTimeMillis());
        sessionAskedQuestions.computeIfAbsent(sessionId, k -> ConcurrentHashMap.newKeySet()).add(question);
    }

    public Set<String> getAskedQuestions(String sessionId) {
        return sessionAskedQuestions.getOrDefault(sessionId, Collections.emptySet());
    }

    public void clearSession(String sessionId) {
        sessionAskedQuestions.remove(sessionId);
        sessionTimestamps.remove(sessionId);
    }

    @Scheduled(fixedRate = 300000)
    public void cleanExpiredSessions() {
        long now = System.currentTimeMillis();
        long expireMillis = TimeUnit.MINUTES.toMillis(sessionExpireMinutes);
        List<String> expiredKeys = new ArrayList<>();
        sessionTimestamps.forEach((key, timestamp) -> {
            if (now - timestamp > expireMillis) {
                expiredKeys.add(key);
            }
        });
        for (String key : expiredKeys) {
            sessionAskedQuestions.remove(key);
            sessionTimestamps.remove(key);
        }
        if (!expiredKeys.isEmpty()) {
            log.info("[知识库] 清理过期会话数据，数量：{}", expiredKeys.size());
        }
    }

    @Tool("根据职位和主题关键词搜索面试知识库，返回相关的面试问答内容。position为职位方向如Java后端、前端、算法等，topic为主题关键词如JVM、Spring、并发等")
    public String searchKnowledge(String position, String topic) {
        // 缓存检查：知识库搜索结果相对稳定，适合缓存
        String cacheKey = LlmResponseCache.generateKey("searchKnowledge", position, topic);
        String cached = searchCache.get(cacheKey);
        if (cached != null) {
            log.info("[知识库缓存] 命中搜索缓存, position={}, topic={}", position, topic);
            return cached;
        }

        StringBuilder sb = new StringBuilder();

        // 优先使用 Wiki 编译知识库检索
        if (wikiQueryService.ready()) {
            List<WikiQueryService.WikiResult> wikiResults = wikiQueryService.search(topic, position, null, 10);
            if (!wikiResults.isEmpty()) {
                sb.append("搜索结果，找到").append(wikiResults.size()).append("条：\n\n");
                for (int i = 0; i < wikiResults.size(); i++) {
                    WikiQueryService.WikiResult r = wikiResults.get(i);
                    sb.append(i + 1).append(". 【").append(r.page.getPageType())
                            .append(" | ").append(r.page.getDifficulty() != null ? r.page.getDifficulty() : "")
                            .append(" | 相关度:").append(String.format("%.2f", r.finalScore)).append("】\n");
                    sb.append("   标题：").append(r.page.getTitle()).append("\n");
                    sb.append("   内容：").append(r.page.getContent()).append("\n\n");
                }
            }
        }

        // Wiki 无结果时降级到 RAG 增强检索
        if (sb.length() == 0) {
            List<RagSearchService.RagResult> ragResults =
                    ragSearchService.search(topic, position, null, 10, Collections.emptySet());
            if (!ragResults.isEmpty()) {
                sb.append("搜索结果，找到").append(ragResults.size()).append("条：\n\n");
                for (int i = 0; i < ragResults.size(); i++) {
                    RagSearchService.RagResult r = ragResults.get(i);
                    VectorSearchService.VectorDocument doc = r.document;
                    sb.append(i + 1).append(". 【").append(doc.topic).append(" | ").append(doc.difficulty)
                            .append(" | 相关度:").append(String.format("%.2f", r.finalScore)).append("】\n");
                    sb.append("   问题：").append(doc.question).append("\n");
                    sb.append("   回答：").append(doc.answer).append("\n\n");
                }
            }
        }

        List<KnowledgeArticle> dbResults = queryDatabase(position, topic);
        if (!dbResults.isEmpty()) {
            sb.append("\n来自知识库的协作贡献：\n\n");
            for (int i = 0; i < Math.min(5, dbResults.size()); i++) {
                KnowledgeArticle art = dbResults.get(i);
                sb.append("  * ").append(art.getTitle()).append("（作者：" + art.getAuthorName() + "，点赞：" + art.getLikeCount() + "）\n");
            }
        }

        if (sb.length() == 0) {
            String notFound = "未找到与职位[" + position + "]和主题[" + topic + "]相关的面试知识。请尝试其他关键词。";
            searchCache.put(cacheKey, notFound, 5 * 60 * 1000L); // 未找到结果缓存5分钟
            return notFound;
        }

        String result = sb.toString();
        searchCache.put(cacheKey, result, 10 * 60 * 1000L); // 搜索结果缓存10分钟
        return result;
    }

    @Tool("获取指定职位和难度的面试题库列表，sessionId为当前会话ID用于排除已问过的题目。position为职位方向如Java后端、前端、算法等，difficulty为难度级别：easy(简单)、medium(中等)、hard(困难)，传空则返回所有难度")
    public String getQuestionBank(String position, String difficulty, String sessionId) {
        String cacheKey = LlmResponseCache.generateKey("getQuestionBank", position, difficulty != null ? difficulty : "all");
        Set<String> asked = sessionId != null ? getAskedQuestions(sessionId) : Collections.emptySet();
        String cached = searchCache.get(cacheKey);

        // 缓存里存的是原始题库（未过滤），已问题目的排除在每次访问时执行，
        // 否则缓存命中会把已问题目重新返回给面试官
        if (cached != null) {
            log.info("[知识库缓存] 命中题库缓存, position={}, difficulty={}", position, difficulty);
            if (!cached.startsWith("[")) {
                return cached; // "未找到..."的负面缓存
            }
            List<KnowledgeEntry> parsed = deserializeEntries(cached);
            if (!parsed.isEmpty()) {
                return renderQuestionList(parsed, asked);
            }
            // 反序列化失败，按缓存未命中处理，穿透重建
        }

        List<KnowledgeEntry> results = loadQuestionBank(position, difficulty, asked);

        if (results.isEmpty()) {
            String notFound = "未找到与职位[" + position + "]和难度[" + difficulty + "]相关的面试题。请尝试其他条件。";
            searchCache.put(cacheKey, notFound, 5 * 60 * 1000L);
            return notFound;
        }

        searchCache.put(cacheKey, serializeEntries(results), 10 * 60 * 1000L); // 题库原始列表缓存10分钟
        return renderQuestionList(results, asked);
    }

    private List<KnowledgeEntry> loadQuestionBank(String position, String difficulty, Set<String> askedQuestions) {
        List<KnowledgeEntry> results = new ArrayList<>();

        // 优先使用 Wiki 编译知识库检索题目
        if (wikiQueryService.ready()) {
            String query = position + (difficulty != null && !difficulty.isEmpty() ? " " + difficulty : "");
            List<WikiQueryService.WikiResult> wikiResults = wikiQueryService.search(query, position, difficulty, 20);
            for (WikiQueryService.WikiResult r : wikiResults) {
                if ("QUESTION".equals(r.page.getPageType())) {
                    String diff = r.page.getDifficulty();
                    if (difficulty == null || difficulty.isEmpty() ||
                            (diff != null && diff.equalsIgnoreCase(difficulty))) {
                        results.add(new KnowledgeEntry(
                                r.page.getTags() != null ? r.page.getTags() : "",
                                diff != null ? diff : "",
                                r.page.getTitle(),
                                r.page.getContent()
                        ));
                    }
                }
            }
        }

        // Wiki 无结果时降级到 RAG 增强检索
        if (results.isEmpty()) {
            String query = position + (difficulty != null && !difficulty.isEmpty() ? " " + difficulty : "");
            List<RagSearchService.RagResult> ragResults =
                    ragSearchService.search(query, position, difficulty, 20, askedQuestions);
            for (RagSearchService.RagResult r : ragResults) {
                VectorSearchService.VectorDocument doc = r.document;
                if (difficulty == null || difficulty.isEmpty() || doc.difficulty.equalsIgnoreCase(difficulty)) {
                    results.add(new KnowledgeEntry(doc.topic, doc.difficulty, doc.question, doc.answer));
                }
            }
        }
        return results;
    }

    /**
     * 渲染题库列表，排除本场面试已问过的题目。
     * asked 集合中存有面试官的历史回复（包含所问的题目原文），若题库题目逐字出现在
     * 某条历史回复中，即视为已问过。
     */
    private String renderQuestionList(List<KnowledgeEntry> results, Set<String> asked) {
        StringBuilder sb = new StringBuilder();
        int shown = 0;
        for (KnowledgeEntry ke : results) {
            if (isAsked(ke.question, asked)) {
                continue;
            }
            sb.append(++shown).append(". 【").append(ke.difficulty).append("】").append(ke.question).append("\n");
        }
        if (shown == 0) {
            return "题库中该职位/难度的候选题目均已在本次面试中问过，请根据已有信息继续提问、深入追问或调整难度。";
        }
        sb.append("\n如需查看某道题的详细回答，请使用searchKnowledge工具搜索对应主题。");
        return sb.toString();
    }

    private boolean isAsked(String question, Set<String> asked) {
        if (question == null || question.length() < 8 || asked.isEmpty()) {
            return false;
        }
        for (String askedText : asked) {
            if (askedText != null && askedText.length() >= 10 && askedText.contains(question)) {
                return true;
            }
        }
        return false;
    }

    private String serializeEntries(List<KnowledgeEntry> results) {
        JSONArray arr = new JSONArray();
        for (KnowledgeEntry ke : results) {
            JSONObject obj = new JSONObject();
            obj.set("topic", ke.topic);
            obj.set("difficulty", ke.difficulty);
            obj.set("question", ke.question);
            obj.set("answer", ke.answer);
            arr.add(obj);
        }
        return arr.toString();
    }

    private List<KnowledgeEntry> deserializeEntries(String json) {
        try {
            List<KnowledgeEntry> list = new ArrayList<>();
            for (Object o : JSONUtil.parseArray(json)) {
                JSONObject obj = (JSONObject) o;
                list.add(new KnowledgeEntry(
                        obj.getStr("topic", ""),
                        obj.getStr("difficulty", ""),
                        obj.getStr("question", ""),
                        obj.getStr("answer", "")
                ));
            }
            return list;
        } catch (Exception e) {
            log.warn("[知识库] 题库缓存反序列化失败，将重新加载: {}", e.getMessage());
            return Collections.emptyList();
        }
    }

    private static class KnowledgeEntry {
        String topic;
        String difficulty;
        String question;
        String answer;

        KnowledgeEntry(String topic, String difficulty, String question, String answer) {
            this.topic = topic;
            this.difficulty = difficulty;
            this.question = question;
            this.answer = answer;
        }
    }

    private List<KnowledgeArticle> queryDatabase(String position, String keyword) {
        try {
            com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<KnowledgeArticle> wrapper =
                    new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<>();
            wrapper.eq(KnowledgeArticle::getStatus, "PUBLISHED");
            if (position != null && !position.isEmpty()) {
                wrapper.and(w -> w.like(KnowledgeArticle::getPosition, position).or().like(KnowledgeArticle::getTags, position));
            }
            if (keyword != null && !keyword.isEmpty()) {
                wrapper.and(w -> w.like(KnowledgeArticle::getTitle, keyword).or().like(KnowledgeArticle::getContent, keyword));
            }
            wrapper.orderByDesc(KnowledgeArticle::getLikeCount).last("LIMIT 10");
            return knowledgeArticleMapper.selectList(wrapper);
        } catch (Exception e) {
            log.error("[知识库] 数据库查询失败: position={}, keyword={}, error={}", position, keyword, e.getMessage(), e);
            return Collections.emptyList();
        }
    }
}
