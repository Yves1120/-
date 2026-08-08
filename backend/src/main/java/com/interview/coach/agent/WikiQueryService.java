package com.interview.coach.agent;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.interview.coach.entity.WikiLink;
import com.interview.coach.entity.WikiPage;
import com.interview.coach.mapper.WikiLinkMapper;
import com.interview.coach.mapper.WikiPageMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.stream.Collectors;

/**
 * Wiki 查询服务：多路召回 + 图扩展 + 加权融合。
 *
 * 三路召回：
 * 1. 向量召回：query -> embed -> cosine vs wiki_page.embedding
 * 2. 关键词召回：中文 2-gram + 英文分词 BM25
 * 3. 图扩展：Top-K 种子页 -> 沿 wiki_link 2-hop 扩展（衰减权重）
 *
 * 融合：finalScore = vector*0.5 + keyword*0.35 + graph*0.15 + 多路命中加成
 *
 * 设计原则与 RagSearchService 一致：各路独立，单路失败不影响其他。
 */
@Slf4j
@Service
public class WikiQueryService {

    private final WikiPageMapper wikiPageMapper;
    private final WikiLinkMapper wikiLinkMapper;
    private final WikiEmbeddingService embeddingService;

    private static final float VECTOR_WEIGHT = 0.5f;
    private static final float KEYWORD_WEIGHT = 0.35f;
    private static final float GRAPH_WEIGHT = 0.15f;

    private static final float VECTOR_SIM_THRESHOLD = 0.3f;
    private static final int SEED_TOP_K = 10;
    private static final int MAX_RESULTS = 10;
    private static final float GRAPH_HOP1_WEIGHT = 0.5f;
    private static final float GRAPH_HOP2_WEIGHT = 0.25f;

    // BM25 参数
    private static final double BM25_K1 = 1.5;
    private static final double BM25_B = 0.75;

    public WikiQueryService(WikiPageMapper wikiPageMapper,
                            WikiLinkMapper wikiLinkMapper,
                            WikiEmbeddingService embeddingService) {
        this.wikiPageMapper = wikiPageMapper;
        this.wikiLinkMapper = wikiLinkMapper;
        this.embeddingService = embeddingService;
    }

    /** Wiki 知识库是否已有可用页面。 */
    public boolean ready() {
        Long count = wikiPageMapper.selectCount(
                new LambdaQueryWrapper<WikiPage>()
                        .ne(WikiPage::getPageType, "INDEX")
        );
        return count != null && count > 0;
    }

    /**
     * Wiki 检索主入口。
     *
     * @param query            查询文本
     * @param positionFilter   职位过滤
     * @param difficultyFilter 难度过滤
     * @param topK             返回数量上限
     * @return 加权排序后的结果列表
     */
    public List<WikiResult> search(String query, String positionFilter,
                                   String difficultyFilter, int topK) {
        if (query == null || query.trim().isEmpty()) {
            return Collections.emptyList();
        }

        // 加载候选页面（非 INDEX，可选职位过滤）
        LambdaQueryWrapper<WikiPage> wrapper = new LambdaQueryWrapper<WikiPage>()
                .ne(WikiPage::getPageType, "INDEX");
        if (positionFilter != null && !positionFilter.isEmpty()) {
            wrapper.eq(WikiPage::getPosition, positionFilter);
        }
        List<WikiPage> allPages = wikiPageMapper.selectList(wrapper);
        if (allPages.isEmpty()) return Collections.emptyList();

        Map<Long, WikiResult> merged = new LinkedHashMap<>();
        Map<Long, WikiPage> pageMap = allPages.stream()
                .collect(Collectors.toMap(WikiPage::getId, p -> p, (a, b) -> a));

        // 路由 1：向量召回
        try {
            recallByVector(query, allPages, merged);
        } catch (Exception e) {
            log.warn("[WikiQuery] 向量召回失败: {}", e.getMessage());
        }

        // 路由 2：关键词 BM25 召回
        try {
            recallByKeyword(query, allPages, merged);
        } catch (Exception e) {
            log.warn("[WikiQuery] 关键词召回失败: {}", e.getMessage());
        }

        if (merged.isEmpty()) return Collections.emptyList();

        // 路由 3：图扩展
        try {
            expandByGraph(merged, pageMap);
        } catch (Exception e) {
            log.warn("[WikiQuery] 图扩展失败: {}", e.getMessage());
        }

        // 重排
        List<WikiResult> results = rerank(merged, difficultyFilter);
        int limit = topK > 0 ? Math.min(topK, MAX_RESULTS) : MAX_RESULTS;

        log.info("[WikiQuery] 检索完成: query='{}', 候选 {} 页, 返回 {} 页",
                query, merged.size(), Math.min(results.size(), limit));
        return results.stream().limit(limit).collect(Collectors.toList());
    }

    // ===================== 路由 1：向量召回 =====================

    private void recallByVector(String query, List<WikiPage> pages,
                                Map<Long, WikiResult> merged) {
        if (!embeddingService.ready()) return;
        float[] queryEmb = embeddingService.embed(query);
        if (queryEmb == null) return;

        List<Map.Entry<Long, Float>> scored = new ArrayList<>();
        for (WikiPage page : pages) {
            if (page.getEmbedding() == null || page.getEmbedding().isBlank()) continue;
            float[] pageEmb = embeddingService.parse(page.getEmbedding());
            float sim = embeddingService.cosine(queryEmb, pageEmb);
            if (sim > VECTOR_SIM_THRESHOLD) {
                scored.add(new AbstractMap.SimpleEntry<>(page.getId(), sim));
            }
        }

        scored.sort((a, b) -> Float.compare(b.getValue(), a.getValue()));
        int count = 0;
        for (Map.Entry<Long, Float> entry : scored) {
            if (count++ >= SEED_TOP_K) break;
            WikiPage page = pages.stream()
                    .filter(p -> p.getId().equals(entry.getKey())).findFirst().orElse(null);
            if (page == null) continue;
            WikiResult result = merged.computeIfAbsent(page.getId(), k -> new WikiResult(page));
            result.vectorScore = entry.getValue();
            result.hitCount++;
        }
        log.info("[WikiQuery] 向量召回: {} 条", Math.min(count, SEED_TOP_K));
    }

    // ===================== 路由 2：关键词 BM25 召回 =====================

    private void recallByKeyword(String query, List<WikiPage> pages,
                                 Map<Long, WikiResult> merged) {
        List<String> queryTokens = tokenize(query);
        if (queryTokens.isEmpty()) return;

        int docCount = pages.size();
        List<List<String>> docTokensList = new ArrayList<>(docCount);
        for (int i = 0; i < docCount; i++) {
            WikiPage p = pages.get(i);
            String docText = (p.getTitle() != null ? p.getTitle() : "") + " "
                    + (p.getContent() != null ? p.getContent() : "") + " "
                    + (p.getTags() != null ? p.getTags() : "");
            docTokensList.add(tokenize(docText));
        }

        double avgDl = docTokensList.stream()
                .mapToInt(List::size).average().orElse(1.0);

        // 计算 df
        Map<String, Integer> dfMap = new HashMap<>();
        for (String token : queryTokens) {
            int df = 0;
            for (List<String> docTokens : docTokensList) {
                if (docTokens.contains(token)) df++;
            }
            dfMap.put(token, df);
        }

        // BM25 打分
        List<Map.Entry<Integer, Double>> scored = new ArrayList<>();
        for (int i = 0; i < docCount; i++) {
            List<String> docTokens = docTokensList.get(i);
            int docLen = docTokens.size();
            double score = 0.0;
            for (String token : queryTokens) {
                int tf = Collections.frequency(docTokens, token);
                if (tf == 0) continue;
                int df = dfMap.getOrDefault(token, 0);
                double idf = Math.log((docCount - df + 0.5) / (df + 0.5) + 1.0);
                double tfNorm = (tf * (BM25_K1 + 1))
                        / (tf + BM25_K1 * (1 - BM25_B + BM25_B * docLen / avgDl));
                score += idf * tfNorm;
            }
            if (score > 0) {
                scored.add(new AbstractMap.SimpleEntry<>(i, score));
            }
        }

        scored.sort((a, b) -> Double.compare(b.getValue(), a.getValue()));
        int count = 0;
        for (Map.Entry<Integer, Double> entry : scored) {
            if (count++ >= SEED_TOP_K) break;
            WikiPage page = pages.get(entry.getKey());
            WikiResult result = merged.computeIfAbsent(page.getId(), k -> new WikiResult(page));
            result.keywordScore = (float) Math.min(1.0, entry.getValue() / 10.0);
            result.hitCount++;
        }
        log.info("[WikiQuery] 关键词BM25召回: {} 条", Math.min(count, SEED_TOP_K));
    }

    // ===================== 路由 3：图扩展 =====================

    private void expandByGraph(Map<Long, WikiResult> merged, Map<Long, WikiPage> pageMap) {
        Set<Long> seedIds = new HashSet<>(merged.keySet());
        if (seedIds.isEmpty()) return;

        // Hop 1：种子页 -> 直接链接的页面
        List<WikiLink> hop1Links = wikiLinkMapper.selectList(
                new LambdaQueryWrapper<WikiLink>().in(WikiLink::getSourcePageId, seedIds)
        );
        Set<Long> hop1Targets = new HashSet<>();
        for (WikiLink link : hop1Links) {
            Long targetId = link.getTargetPageId();
            float weight = GRAPH_HOP1_WEIGHT * (link.getWeight() != null ? link.getWeight() : 1.0f);
            if (merged.containsKey(targetId)) {
                merged.get(targetId).graphScore = Math.max(merged.get(targetId).graphScore, weight);
            } else {
                WikiPage page = pageMap.get(targetId);
                if (page == null) page = wikiPageMapper.selectById(targetId);
                if (page != null) {
                    WikiResult result = new WikiResult(page);
                    result.graphScore = weight;
                    merged.put(targetId, result);
                    hop1Targets.add(targetId);
                    pageMap.put(targetId, page);
                }
            }
        }

        // Hop 2：hop1 页面 -> 它们链接的页面（衰减权重）
        if (!hop1Targets.isEmpty()) {
            List<WikiLink> hop2Links = wikiLinkMapper.selectList(
                    new LambdaQueryWrapper<WikiLink>().in(WikiLink::getSourcePageId, hop1Targets)
            );
            for (WikiLink link : hop2Links) {
                Long targetId = link.getTargetPageId();
                if (merged.containsKey(targetId)) continue; // 已在结果中
                WikiPage page = pageMap.get(targetId);
                if (page == null) page = wikiPageMapper.selectById(targetId);
                if (page != null) {
                    WikiResult result = new WikiResult(page);
                    result.graphScore = GRAPH_HOP2_WEIGHT;
                    merged.put(targetId, result);
                    pageMap.put(targetId, page);
                }
            }
        }
        log.info("[WikiQuery] 图扩展完成，总候选 {} 页", merged.size());
    }

    // ===================== 重排 =====================

    private List<WikiResult> rerank(Map<Long, WikiResult> merged, String difficultyFilter) {
        for (WikiResult r : merged.values()) {
            float score = r.vectorScore * VECTOR_WEIGHT
                    + r.keywordScore * KEYWORD_WEIGHT
                    + r.graphScore * GRAPH_WEIGHT;

            // 多路命中加成
            if (r.hitCount >= 2) {
                score *= 1.1f;
            }

            // 难度匹配加成
            if (difficultyFilter != null && !difficultyFilter.isEmpty()
                    && r.page.getDifficulty() != null
                    && r.page.getDifficulty().equalsIgnoreCase(difficultyFilter)) {
                score *= 1.1f;
            }

            r.finalScore = score;
        }

        return merged.values().stream()
                .sorted((a, b) -> Float.compare(b.finalScore, a.finalScore))
                .collect(Collectors.toList());
    }

    // ===================== 分词 =====================

    /**
     * 混合分词：中文 2-gram + 英文/数字按空格分割。
     * 与 RagSearchService.tokenize 保持一致。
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
                if (englishBuf.length() > 0) {
                    addIfValid(tokens, englishBuf.toString());
                    englishBuf.setLength(0);
                }
                if (isChinese(prevCh)) {
                    addIfValid(tokens, String.valueOf(prevCh) + ch);
                }
            } else if (Character.isLetterOrDigit(ch)) {
                englishBuf.append(ch);
            } else {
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

    public static class WikiResult {
        public final WikiPage page;
        public float vectorScore = 0f;
        public float keywordScore = 0f;
        public float graphScore = 0f;
        public float finalScore = 0f;
        public int hitCount = 0;

        WikiResult(WikiPage page) {
            this.page = page;
        }
    }
}