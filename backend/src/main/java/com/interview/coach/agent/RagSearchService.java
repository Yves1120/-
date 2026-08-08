package com.interview.coach.agent;

import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.SystemMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.response.ChatResponse;
import dev.langchain4j.model.openai.OpenAiChatModel;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.stream.Collectors;

/**
 * RAG（检索增强生成）核心服务
 *
 * 三阶段架构：
 * 1. 查询改写（Query Rewriting）：LLM 将口语化查询改写为专业关键词
 * 2. 多路召回（Multi-route Recall）：向量召回 + 关键词BM25召回 + 标签召回
 * 3. 重排序（Rerank）：加权融合 + 多路命中加成，输出 Top-K
 *
 * 设计原则：
 * - 三路召回互相独立，单路失败不影响其他路
 * - 查询改写失败时降级使用原始查询
 * - 全程防御性编程，避免空指针和越界
 */
@Slf4j
@Service
public class RagSearchService {

    private final VectorSearchService vectorSearchService;
    private final OpenAiChatModel openAiChatModel;
    private final LlmCircuitBreaker circuitBreaker;

    // 召回与重排序参数
    private static final int RECALL_TOP_K = 20;
    private static final int RERANK_TOP_K = 5;
    private static final float VECTOR_WEIGHT = 0.4f;
    private static final float KEYWORD_WEIGHT = 0.35f;
    private static final float TAG_WEIGHT = 0.25f;

    // 向量召回阈值
    private static final float VECTOR_SIM_THRESHOLD = 0.25f;

    // BM25 参数
    private static final double BM25_K1 = 1.5;
    private static final double BM25_B = 0.75;

    // 查询改写阈值：短查询不改写
    private static final int REWRITE_MIN_LENGTH = 4;

    public RagSearchService(VectorSearchService vectorSearchService,
                           OpenAiChatModel openAiChatModel,
                           LlmCircuitBreaker circuitBreaker) {
        this.vectorSearchService = vectorSearchService;
        this.openAiChatModel = openAiChatModel;
        this.circuitBreaker = circuitBreaker;
    }

    /**
     * RAG 检索主入口
     *
     * @param query            原始查询（如 "我想了解一下Java并发"）
     * @param positionFilter   职位过滤（可为空）
     * @param difficultyFilter 难度过滤（easy/medium/hard，可为空）
     * @param topK             返回结果数
     * @param excludeQuestions 需排除的已问题目集合（可为空）
     * @return 重排序后的结果列表
     */
    public List<RagResult> search(String query, String positionFilter, String difficultyFilter,
                                  int topK, Set<String> excludeQuestions) {
        if (query == null || query.trim().isEmpty()) {
            return Collections.emptyList();
        }
        if (!vectorSearchService.isReady()) {
            log.warn("[RAG] 向量搜索未就绪，无法执行RAG检索");
            return Collections.emptyList();
        }

        Set<String> excludes = excludeQuestions != null ? excludeQuestions : Collections.emptySet();

        // 阶段一：查询改写
        String rewrittenQuery = rewriteQuery(query);
        log.info("[RAG] 查询改写: '{}' -> '{}'", query, rewrittenQuery);

        // 阶段二：多路召回
        Map<Integer, RagResult> recalled = multiRouteRecall(rewrittenQuery, positionFilter, excludes);
        if (recalled.isEmpty()) {
            log.info("[RAG] 多路召回无结果, query={}", rewrittenQuery);
            return Collections.emptyList();
        }

        // 阶段三：重排序
        List<RagResult> reranked = rerank(recalled, difficultyFilter);
        int limit = topK > 0 ? Math.min(topK, RERANK_TOP_K) : RERANK_TOP_K;
        List<RagResult> result = reranked.stream().limit(limit).collect(Collectors.toList());

        log.info("[RAG] 检索完成: 召回{}条, 重排后返回{}条, query='{}'",
                recalled.size(), result.size(), rewrittenQuery);
        return result;
    }

    // ===================== 阶段一：查询改写 =====================

    /**
     * 使用 LLM 将口语化查询改写为专业检索关键词
     * 失败或短查询时降级返回原始查询
     */
    private String rewriteQuery(String originalQuery) {
        // 短查询不改写，直接返回
        if (originalQuery.length() <= REWRITE_MIN_LENGTH) {
            return originalQuery;
        }
        // 熔断器开启时不调用 LLM
        if (!circuitBreaker.allowRequest()) {
            log.warn("[RAG] 熔断器开启，跳过查询改写");
            return originalQuery;
        }

        try {
            String prompt = "你是一个查询改写助手。请将下面的口语化查询改写为适合知识库检索的专业关键词组合。\n" +
                    "要求：\n" +
                    "1. 只输出改写后的关键词，不要任何解释\n" +
                    "2. 保留核心技术名词\n" +
                    "3. 补充相关的专业术语\n" +
                    "4. 输出长度不超过30个字\n\n" +
                    "原始查询：" + originalQuery;

            List<ChatMessage> messages = List.of(
                    SystemMessage.from("你是查询改写专家，只输出改写后的关键词。"),
                    UserMessage.from(prompt)
            );

            ChatRequest chatRequest = ChatRequest.builder()
                    .messages(messages)
                    .build();

            ChatResponse response = openAiChatModel.chat(chatRequest);
            AiMessage aiMessage = response.aiMessage();
            circuitBreaker.recordSuccess();

            String rewritten = aiMessage.text();
            if (rewritten == null || rewritten.trim().isEmpty()) {
                return originalQuery;
            }
            // 清理 LLM 可能添加的多余内容
            String cleaned = rewritten.trim();
            // 移除引号、方括号、花括号等包裹符号
            cleaned = cleaned.replaceAll("[\\[\\]{}'\"()]", "");
            // 移除前缀引导词
            cleaned = cleaned.replaceAll("^(.{0,6}?)([:\uFF1A])\\s*", "");
            return cleaned.isEmpty() ? originalQuery : cleaned;
        } catch (Exception e) {
            circuitBreaker.recordFailure();
            log.warn("[RAG] 查询改写失败，使用原始查询: {}", e.getMessage());
            return originalQuery;
        }
    }

    // ===================== 阶段二：多路召回 =====================

    /**
     * 多路召回：向量召回 + 关键词BM25召回 + 标签召回
     * 结果按文档索引合并到 Map 中
     */
    private Map<Integer, RagResult> multiRouteRecall(String query, String positionFilter,
                                                     Set<String> excludeQuestions) {
        List<VectorSearchService.VectorDocument> documents = vectorSearchService.getDocuments();
        if (documents == null || documents.isEmpty()) {
            return Collections.emptyMap();
        }

        Map<Integer, RagResult> merged = new LinkedHashMap<>();

        // 路由1：向量召回
        try {
            recallByVector(query, documents, excludeQuestions, merged);
        } catch (Exception e) {
            log.warn("[RAG] 向量召回失败: {}", e.getMessage());
        }

        // 路由2：关键词BM25召回
        try {
            recallByKeyword(query, documents, excludeQuestions, merged);
        } catch (Exception e) {
            log.warn("[RAG] 关键词召回失败: {}", e.getMessage());
        }

        // 路由3：标签召回
        try {
            recallByTag(query, positionFilter, documents, excludeQuestions, merged);
        } catch (Exception e) {
            log.warn("[RAG] 标签召回失败: {}", e.getMessage());
        }

        return merged;
    }

    /**
     * 路由1：向量召回（基于余弦相似度）
     */
    private void recallByVector(String query, List<VectorSearchService.VectorDocument> documents,
                                Set<String> excludeQuestions, Map<Integer, RagResult> merged) {
        Optional<float[]> queryEmbOpt = vectorSearchService.embed(query);
        if (queryEmbOpt.isEmpty()) {
            log.info("[RAG] 向量召回：查询向量化失败，跳过");
            return;
        }
        float[] queryEmb = queryEmbOpt.get();

        List<Map.Entry<Integer, Float>> scored = new ArrayList<>();
        for (int i = 0; i < documents.size(); i++) {
            VectorSearchService.VectorDocument doc = documents.get(i);
            if (excludeQuestions.contains(doc.question)) continue;

            float sim = vectorSearchService.cosineSimilarityWith(queryEmb, i);
            if (sim > VECTOR_SIM_THRESHOLD) {
                scored.add(new AbstractMap.SimpleEntry<>(i, sim));
            }
        }

        // 取 Top-K
        scored.sort((a, b) -> Float.compare(b.getValue(), a.getValue()));
        int count = 0;
        for (Map.Entry<Integer, Float> entry : scored) {
            if (count++ >= RECALL_TOP_K) break;
            int docIdx = entry.getKey();
            RagResult result = merged.computeIfAbsent(docIdx, k -> new RagResult(k, documents.get(k)));
            result.vectorScore = entry.getValue();
            result.hitCount++;
        }
        log.info("[RAG] 向量召回：{}条", Math.min(count, RECALL_TOP_K));
    }

    /**
     * 路由2：关键词BM25召回
     * 使用中文2-gram + 英文分词的混合分词策略
     */
    private void recallByKeyword(String query, List<VectorSearchService.VectorDocument> documents,
                                 Set<String> excludeQuestions, Map<Integer, RagResult> merged) {
        List<String> queryTokens = tokenize(query);
        if (queryTokens.isEmpty()) {
            return;
        }

        // 计算文档长度统计
        int docCount = documents.size();
        List<List<String>> docTokensList = new ArrayList<>(docCount);
        List<Integer> validDocIndices = new ArrayList<>();
        for (int i = 0; i < docCount; i++) {
            VectorSearchService.VectorDocument doc = documents.get(i);
            if (excludeQuestions.contains(doc.question)) {
                docTokensList.add(Collections.emptyList());
                continue;
            }
            // 文档文本 = topic + question + answer
            String docText = (doc.topic != null ? doc.topic : "") + " " +
                    (doc.question != null ? doc.question : "") + " " +
                    (doc.answer != null ? doc.answer : "");
            docTokensList.add(tokenize(docText));
            validDocIndices.add(i);
        }

        if (validDocIndices.isEmpty()) return;

        // 平均文档长度
        double avgDl = validDocIndices.stream()
                .mapToInt(i -> docTokensList.get(i).size())
                .average().orElse(1.0);

        // 计算每个查询词的 df（文档频率）
        Map<String, Integer> dfMap = new HashMap<>();
        for (String token : queryTokens) {
            int df = 0;
            for (int idx : validDocIndices) {
                if (docTokensList.get(idx).contains(token)) df++;
            }
            dfMap.put(token, df);
        }

        // 计算每个文档的 BM25 得分
        List<Map.Entry<Integer, Double>> scored = new ArrayList<>();
        for (int idx : validDocIndices) {
            List<String> docTokens = docTokensList.get(idx);
            int docLen = docTokens.size();
            double score = 0.0;

            for (String token : queryTokens) {
                int tf = Collections.frequency(docTokens, token);
                if (tf == 0) continue;

                int df = dfMap.getOrDefault(token, 0);
                double idf = Math.log((docCount - df + 0.5) / (df + 0.5) + 1.0);
                double tfNorm = (tf * (BM25_K1 + 1)) / (tf + BM25_K1 * (1 - BM25_B + BM25_B * docLen / avgDl));
                score += idf * tfNorm;
            }

            if (score > 0) {
                scored.add(new AbstractMap.SimpleEntry<>(idx, score));
            }
        }

        // 取 Top-K
        scored.sort((a, b) -> Double.compare(b.getValue(), a.getValue()));
        int count = 0;
        for (Map.Entry<Integer, Double> entry : scored) {
            if (count++ >= RECALL_TOP_K) break;
            int docIdx = entry.getKey();
            RagResult result = merged.computeIfAbsent(docIdx, k -> new RagResult(k, documents.get(k)));
            // 归一化到 [0,1]
            result.keywordScore = (float) Math.min(1.0, entry.getValue() / 10.0);
            result.hitCount++;
        }
        log.info("[RAG] 关键词BM25召回：{}条", Math.min(count, RECALL_TOP_K));
    }

    /**
     * 路由3：标签召回（基于 position/topic 精确或包含匹配 + 难度匹配）
     */
    private void recallByTag(String query, String positionFilter,
                             List<VectorSearchService.VectorDocument> documents,
                             Set<String> excludeQuestions, Map<Integer, RagResult> merged) {
        String q = query.toLowerCase();
        String pos = positionFilter != null ? positionFilter.toLowerCase() : "";

        List<Map.Entry<Integer, Float>> scored = new ArrayList<>();
        for (int i = 0; i < documents.size(); i++) {
            VectorSearchService.VectorDocument doc = documents.get(i);
            if (excludeQuestions.contains(doc.question)) continue;

            float score = 0f;
            String docTopic = doc.topic != null ? doc.topic.toLowerCase() : "";
            String docPosition = doc.position != null ? doc.position.toLowerCase() : "";

            // 职位精确匹配 +1.0
            if (!pos.isEmpty() && pos.equals(docPosition)) {
                score += 1.0f;
            } else if (!pos.isEmpty() && (docPosition.contains(pos) || pos.contains(docPosition))) {
                // 职位部分匹配 +0.5
                score += 0.5f;
            }

            // 主题匹配
            if (!docTopic.isEmpty() && q.contains(docTopic)) {
                score += 0.8f;
            } else if (!docTopic.isEmpty() && docTopic.contains(q)) {
                score += 0.6f;
            }

            // 查询词与主题/职位部分匹配
            if (!docTopic.isEmpty()) {
                for (String token : tokenize(q)) {
                    if (token.length() >= 2 && docTopic.contains(token)) {
                        score += 0.2f;
                        break;
                    }
                }
            }

            if (score > 0) {
                scored.add(new AbstractMap.SimpleEntry<>(i, score));
            }
        }

        // 取 Top-K
        scored.sort((a, b) -> Float.compare(b.getValue(), a.getValue()));
        int count = 0;
        for (Map.Entry<Integer, Float> entry : scored) {
            if (count++ >= RECALL_TOP_K) break;
            int docIdx = entry.getKey();
            RagResult result = merged.computeIfAbsent(docIdx, k -> new RagResult(k, documents.get(k)));
            result.tagScore = Math.min(1.0f, entry.getValue());
            result.hitCount++;
        }
        log.info("[RAG] 标签召回：{}条", Math.min(count, RECALL_TOP_K));
    }

    // ===================== 阶段三：重排序 =====================

    /**
     * 重排序：加权融合 + 多路命中加成
     * finalScore = vectorScore*0.4 + keywordScore*0.35 + tagScore*0.25
     * 多路命中加成：3路全中 +15%，2路中 +5%
     */
    private List<RagResult> rerank(Map<Integer, RagResult> recalled, String difficultyFilter) {
        for (RagResult r : recalled.values()) {
            // 加权融合
            float finalScore = r.vectorScore * VECTOR_WEIGHT
                    + r.keywordScore * KEYWORD_WEIGHT
                    + r.tagScore * TAG_WEIGHT;

            // 多路命中加成
            if (r.hitCount >= 3) {
                finalScore *= 1.15f;
            } else if (r.hitCount == 2) {
                finalScore *= 1.05f;
            }

            // 难度匹配加成
            if (difficultyFilter != null && !difficultyFilter.isEmpty()
                    && r.document.difficulty != null
                    && r.document.difficulty.equalsIgnoreCase(difficultyFilter)) {
                finalScore *= 1.10f;
            }

            r.finalScore = finalScore;
        }

        // 按最终得分降序
        return recalled.values().stream()
                .sorted((a, b) -> Float.compare(b.finalScore, a.finalScore))
                .collect(Collectors.toList());
    }

    // ===================== 工具方法 =====================

    /**
     * 混合分词：中文2-gram + 英文/数字按空格分割
     */
    private List<String> tokenize(String text) {
        if (text == null || text.trim().isEmpty()) {
            return Collections.emptyList();
        }
        String trimmed = text.trim().toLowerCase();
        List<String> tokens = new ArrayList<>();

        StringBuilder englishBuf = new StringBuilder();
        char prevCh = 0;
        for (int i = 0; i < trimmed.length(); i++) {
            char ch = trimmed.charAt(i);

            if (isChinese(ch)) {
                // 先把缓冲的英文/数字词加入
                if (englishBuf.length() > 0) {
                    addIfValid(tokens, englishBuf.toString());
                    englishBuf.setLength(0);
                }
                // 中文 2-gram
                if (isChinese(prevCh)) {
                    addIfValid(tokens, String.valueOf(prevCh) + ch);
                }
            } else if (Character.isLetterOrDigit(ch)) {
                englishBuf.append(ch);
            } else {
                // 标点或空格
                if (englishBuf.length() > 0) {
                    addIfValid(tokens, englishBuf.toString());
                    englishBuf.setLength(0);
                }
            }
            prevCh = ch;
        }
        if (englishBuf.length() > 0) {
            addIfValid(tokens, englishBuf.toString());
        }
        return tokens;
    }

    private boolean isChinese(char ch) {
        return ch >= '\u4e00' && ch <= '\u9fff';
    }

    private void addIfValid(List<String> tokens, String token) {
        if (token != null && !token.isEmpty() && token.length() >= 1) {
            tokens.add(token);
        }
    }

    // ===================== 结果对象 =====================

    /**
     * RAG 检索结果
     */
    public static class RagResult {
        public final int docIndex;
        public final VectorSearchService.VectorDocument document;
        public float vectorScore = 0f;
        public float keywordScore = 0f;
        public float tagScore = 0f;
        public float finalScore = 0f;
        public int hitCount = 0;

        RagResult(int docIndex, VectorSearchService.VectorDocument document) {
            this.docIndex = docIndex;
            this.document = document;
        }
    }
}
