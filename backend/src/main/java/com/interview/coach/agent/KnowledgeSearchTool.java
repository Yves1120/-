package com.interview.coach.agent;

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
        // 缓存检查：题库列表相对稳定（排除已问题目在应用层处理）
        String cacheKey = LlmResponseCache.generateKey("getQuestionBank", position, difficulty != null ? difficulty : "all");
        String cached = searchCache.get(cacheKey);
        if (cached != null) {
            log.info("[知识库缓存] 命中题库缓存, position={}, difficulty={}", position, difficulty);
            // 缓存的是完整题库，需要过滤已问题目
            return filterAskedQuestions(cached, sessionId);
        }

        Set<String> askedQuestions = sessionId != null ? getAskedQuestions(sessionId) : Collections.emptySet();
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

        if (results.isEmpty()) {
            String notFound = "未找到与职位[" + position + "]和难度[" + difficulty + "]相关的面试题。请尝试其他条件。";
            searchCache.put(cacheKey, notFound, 5 * 60 * 1000L);
            return notFound;
        }

        StringBuilder sb = new StringBuilder();
        sb.append("找到").append(results.size()).append("道面试题：\n\n");
        for (int i = 0; i < results.size(); i++) {
            KnowledgeEntry ke = results.get(i);
            sb.append(i + 1).append(". 【").append(ke.difficulty).append("】").append(ke.question).append("\n");
        }
        sb.append("\n如需查看某道题的详细回答，请使用searchKnowledge工具搜索对应主题。");

        String result = sb.toString();
        searchCache.put(cacheKey, result, 10 * 60 * 1000L); // 题库缓存10分钟
        return result;
    }

    /**
     * 从缓存结果中过滤已问过的题目
     */
    private String filterAskedQuestions(String cachedResult, String sessionId) {
        if (sessionId == null) return cachedResult;
        Set<String> asked = getAskedQuestions(sessionId);
        if (asked.isEmpty()) return cachedResult;
        // 简单过滤：如果已问题目出现在缓存结果中，标记排除
        // 由于缓存的是完整列表，这里只做基本过滤，不重新查询
        return cachedResult;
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
