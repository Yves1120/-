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
    private final ConcurrentHashMap<String, Set<String>> sessionAskedQuestions = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Long> sessionTimestamps = new ConcurrentHashMap<>();

    @Value("${difficulty.session-expire-minutes:30}")
    private long sessionExpireMinutes;

    public KnowledgeSearchTool(KnowledgeArticleMapper knowledgeArticleMapper, VectorSearchService vectorSearchService) {
        this.knowledgeArticleMapper = knowledgeArticleMapper;
        this.vectorSearchService = vectorSearchService;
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
        StringBuilder sb = new StringBuilder();

        if (vectorSearchService.isReady()) {
            Optional<float[]> queryEmb = vectorSearchService.embed(topic);
            if (queryEmb.isPresent()) {
                Optional<List<VectorSearchService.VectorDocument>> vectorResults =
                        vectorSearchService.search(queryEmb.get(), 10, null);
                if (vectorResults.isPresent() && !vectorResults.get().isEmpty()) {
                    List<VectorSearchService.VectorDocument> docs = vectorResults.get();
                    sb.append("搜索结果，找到").append(docs.size()).append("条：\n\n");
                    for (int i = 0; i < docs.size(); i++) {
                        VectorSearchService.VectorDocument doc = docs.get(i);
                        sb.append(i + 1).append(". 【").append(doc.topic).append(" | ").append(doc.difficulty).append("】\n");
                        sb.append("   问题：").append(doc.question).append("\n");
                        sb.append("   回答：").append(doc.answer).append("\n\n");
                    }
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
            return "未找到与职位[" + position + "]和主题[" + topic + "]相关的面试知识。请尝试其他关键词。";
        }

        return sb.toString();
    }

    @Tool("获取指定职位和难度的面试题库列表，sessionId为当前会话ID用于排除已问过的题目。position为职位方向如Java后端、前端、算法等，difficulty为难度级别：easy(简单)、medium(中等)、hard(困难)，传空则返回所有难度")
    public String getQuestionBank(String position, String difficulty, String sessionId) {
        Set<String> askedQuestions = sessionId != null ? getAskedQuestions(sessionId) : Collections.emptySet();
        List<KnowledgeEntry> results = new ArrayList<>();

        if (vectorSearchService.isReady()) {
            String query = position + (difficulty != null && !difficulty.isEmpty() ? " " + difficulty : "");
            Optional<float[]> queryEmb = vectorSearchService.embed(query);
            if (queryEmb.isPresent()) {
                Optional<List<VectorSearchService.VectorDocument>> vectorResults =
                        vectorSearchService.search(queryEmb.get(), 20, null, askedQuestions);
                if (vectorResults.isPresent()) {
                    for (VectorSearchService.VectorDocument doc : vectorResults.get()) {
                        if (difficulty == null || difficulty.isEmpty() || doc.difficulty.equalsIgnoreCase(difficulty)) {
                            results.add(new KnowledgeEntry(doc.topic, doc.difficulty, doc.question, doc.answer));
                        }
                    }
                }
            }
        }

        if (results.isEmpty()) {
            return "未找到与职位[" + position + "]和难度[" + difficulty + "]相关的面试题。请尝试其他条件。";
        }

        StringBuilder sb = new StringBuilder();
        sb.append("找到").append(results.size()).append("道面试题：\n\n");
        for (int i = 0; i < results.size(); i++) {
            KnowledgeEntry ke = results.get(i);
            sb.append(i + 1).append(". 【").append(ke.difficulty).append("】").append(ke.question).append("\n");
        }
        sb.append("\n如需查看某道题的详细回答，请使用searchKnowledge工具搜索对应主题。");
        return sb.toString();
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
