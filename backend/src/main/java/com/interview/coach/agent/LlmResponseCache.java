package com.interview.coach.agent;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * LLM响应缓存
 * 缓存相同输入的LLM响应，避免重复调用大模型
 * 适用场景：知识库搜索结果、常见问题的回答、面试题生成
 */
@Slf4j
@Component
public class LlmResponseCache {

    private static final int MAX_CACHE_SIZE = 500;
    private static final long DEFAULT_TTL_MS = 10 * 60 * 1000L; // 10分钟

    private final ConcurrentHashMap<String, CacheEntry> cache = new ConcurrentHashMap<>();
    private final AtomicLong hitCount = new AtomicLong(0);
    private final AtomicLong missCount = new AtomicLong(0);

    private static class CacheEntry {
        final String response;
        final long expireAt;

        CacheEntry(String response, long ttlMs) {
            this.response = response;
            this.expireAt = System.currentTimeMillis() + ttlMs;
        }

        boolean isExpired() {
            return System.currentTimeMillis() > expireAt;
        }
    }

    /**
     * 生成缓存key：对输入内容做SHA-256哈希
     */
    public static String generateKey(String... parts) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            for (String part : parts) {
                if (part != null) {
                    digest.update(part.getBytes(StandardCharsets.UTF_8));
                }
            }
            byte[] hash = digest.digest();
            StringBuilder sb = new StringBuilder();
            for (byte b : hash) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (Exception e) {
            // fallback: 直接拼接
            return String.join("|", parts);
        }
    }

    /**
     * 获取缓存
     */
    public String get(String key) {
        CacheEntry entry = cache.get(key);
        if (entry == null) {
            missCount.incrementAndGet();
            return null;
        }
        if (entry.isExpired()) {
            cache.remove(key);
            missCount.incrementAndGet();
            return null;
        }
        hitCount.incrementAndGet();
        return entry.response;
    }

    /**
     * 写入缓存
     */
    public void put(String key, String response) {
        put(key, response, DEFAULT_TTL_MS);
    }

    /**
     * 写入缓存（自定义TTL）
     */
    public void put(String key, String response, long ttlMs) {
        // 容量保护：超过上限时清理过期+最早的一半
        if (cache.size() >= MAX_CACHE_SIZE) {
            evict();
        }
        cache.put(key, new CacheEntry(response, ttlMs));
    }

    /**
     * 清理过期和超量缓存
     */
    private void evict() {
        // 先清理过期的
        cache.entrySet().removeIf(e -> e.getValue().isExpired());
        // 仍然超量，按写入时间排序后删除最早的
        if (cache.size() >= MAX_CACHE_SIZE) {
            List<Map.Entry<String, CacheEntry>> entries = new ArrayList<>(cache.entrySet());
            entries.sort((a, b) -> Long.compare(a.getValue().expireAt, b.getValue().expireAt));
            int toRemove = cache.size() - MAX_CACHE_SIZE / 2;
            for (int i = 0; i < toRemove && i < entries.size(); i++) {
                cache.remove(entries.get(i).getKey());
            }
            log.info("[LLM缓存] 容量超限，清理了{}条最早缓存", toRemove);
        }
    }

    /**
     * 获取缓存命中率
     */
    public String getStats() {
        long hits = hitCount.get();
        long misses = missCount.get();
        long total = hits + misses;
        double rate = total > 0 ? (double) hits / total * 100 : 0;
        return String.format("缓存大小=%d, 命中=%d, 未命中=%d, 命中率=%.1f%%",
                cache.size(), hits, misses, rate);
    }
}
