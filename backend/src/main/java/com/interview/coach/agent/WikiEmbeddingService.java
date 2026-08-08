package com.interview.coach.agent;

import cn.hutool.http.HttpRequest;
import cn.hutool.http.HttpResponse;
import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Wiki 向量化服务：调用 DashScope text-embedding-v3 生成向量，
 * 并提供余弦相似度与向量的序列化（存取 MySQL LONGTEXT）。
 * 独立于 VectorSearchService，避免影响现有 RAG 路径。
 */
@Slf4j
@Service
public class WikiEmbeddingService {

    @Value("${agent.base-url}")
    private String baseUrl;

    @Value("${agent.api-key}")
    private String apiKey;

    @Value("${agent.embedding.model:text-embedding-v3}")
    private String embeddingModel;

    private static final int TIMEOUT_MS = 120000;
    private static final int MAX_RETRIES = 2;

    public boolean ready() {
        String key = apiKey != null ? apiKey.trim() : "";
        return !key.isEmpty() && !key.startsWith("${");
    }

    /** 单条文本向量化，失败返回 null。 */
    public float[] embed(String text) {
        if (!ready() || text == null || text.isBlank()) {
            return null;
        }
        List<float[]> list = embedBatch(List.of(text));
        return list.isEmpty() ? null : list.get(0);
    }

    /** 批量向量化。 */
    public List<float[]> embedBatch(List<String> texts) {
        List<float[]> result = new ArrayList<>();
        if (!ready() || texts == null || texts.isEmpty()) {
            return result;
        }
        String url = baseUrl + "/embeddings";
        Map<String, Object> body = new HashMap<>();
        body.put("model", embeddingModel);
        body.put("input", texts);

        Exception last = null;
        for (int attempt = 1; attempt <= MAX_RETRIES; attempt++) {
            try (HttpResponse response = HttpRequest.post(url)
                    .header("Authorization", "Bearer " + apiKey)
                    .header("Content-Type", "application/json")
                    .body(JSONUtil.toJsonStr(body))
                    .timeout(TIMEOUT_MS)
                    .execute()) {
                if (response.getStatus() != 200) {
                    throw new RuntimeException("Embedding API 状态码: " + response.getStatus());
                }
                JSONObject json = JSONUtil.parseObj(response.body());
                JSONArray data = json.getJSONArray("data");
                for (int i = 0; i < data.size(); i++) {
                    JSONArray emb = data.getJSONObject(i).getJSONArray("embedding");
                    float[] vec = new float[emb.size()];
                    for (int j = 0; j < emb.size(); j++) {
                        vec[j] = emb.getFloat(j).floatValue();
                    }
                    result.add(vec);
                }
                return result;
            } catch (Exception e) {
                last = e;
                log.warn("[WikiEmbedding] 调用失败 {}/{}: {}", attempt, MAX_RETRIES, e.getMessage());
                if (attempt < MAX_RETRIES) {
                    try { Thread.sleep(1000L * attempt); } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                        return result;
                    }
                }
            }
        }
        log.error("[WikiEmbedding] 最终失败", last);
        return result;
    }

    /** 向量转逗号分隔字符串，便于存 LONGTEXT。 */
    public String toCsv(float[] vec) {
        if (vec == null) return null;
        StringBuilder sb = new StringBuilder(vec.length * 9);
        for (int i = 0; i < vec.length; i++) {
            if (i > 0) sb.append(',');
            sb.append(Float.toString(vec[i]));
        }
        return sb.toString();
    }

    /** 逗号分隔字符串解析回向量。 */
    public float[] parse(String csv) {
        if (csv == null || csv.isBlank()) return null;
        String[] parts = csv.split(",");
        float[] vec = new float[parts.length];
        for (int i = 0; i < parts.length; i++) {
            vec[i] = Float.parseFloat(parts[i].trim());
        }
        return vec;
    }

    public float cosine(float[] a, float[] b) {
        if (a == null || b == null || a.length != b.length || a.length == 0) return 0f;
        float dot = 0f, na = 0f, nb = 0f;
        for (int i = 0; i < a.length; i++) {
            dot += a[i] * b[i];
            na += a[i] * a[i];
            nb += b[i] * b[i];
        }
        return (na == 0 || nb == 0) ? 0f : dot / ((float) Math.sqrt(na) * (float) Math.sqrt(nb));
    }
}