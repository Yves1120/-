package com.interview.coach.util;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

public class OptimizedSessionCache {

    private static final int MAX_ENTRIES = 1000;
    private static final long DEFAULT_TTL_MINUTES = 30;

    private static final LinkedHashMap<String, CacheEntry> cache = new LinkedHashMap<String, CacheEntry>(16, 0.75f, true) {
        protected boolean removeEldestEntry(Map.Entry<String, CacheEntry> eldest) {
            return size() > MAX_ENTRIES;
        }
    };

    private static final AtomicLong totalGets = new AtomicLong(0);
    private static final AtomicLong hitGets = new AtomicLong(0);

    private static class CacheEntry {
        final String value;
        final long expireAt;

        CacheEntry(String value, long ttlMinutes) {
            this.value = value;
            this.expireAt = System.currentTimeMillis() + TimeUnit.MINUTES.toMillis(ttlMinutes);
        }

        boolean isExpired() {
            return System.currentTimeMillis() > expireAt;
        }
    }

    public static synchronized String get(String key) {
        totalGets.incrementAndGet();
        CacheEntry entry = cache.get(key);
        if (entry == null) {
            return null;
        }
        if (entry.isExpired()) {
            cache.remove(key);
            return null;
        }
        hitGets.incrementAndGet();
        return entry.value;
    }

    public static synchronized void set(String key, String value) {
        set(key, value, DEFAULT_TTL_MINUTES);
    }

    public static synchronized void set(String key, String value, long ttlMinutes) {
        cache.put(key, new CacheEntry(value, ttlMinutes));
    }

    public static synchronized void delete(String key) {
        cache.remove(key);
    }

    public static synchronized boolean exists(String key) {
        String value = get(key);
        return value != null;
    }

    public static synchronized void cleanExpired() {
        cache.entrySet().removeIf(entry -> entry.getValue().isExpired());
    }

    public static synchronized Map<String, Object> getCacheStats() {
        Map<String, Object> stats = new LinkedHashMap<>();
        long total = totalGets.get();
        long hits = hitGets.get();
        stats.put("totalGets", total);
        stats.put("hitGets", hits);
        stats.put("hitRate", total > 0 ? String.format("%.1f%%", hits * 100.0 / total) : "0%");
        stats.put("currentSize", cache.size());
        stats.put("maxSize", MAX_ENTRIES);
        cleanExpired();
        stats.put("afterCleanSize", cache.size());
        return stats;
    }

    public static synchronized int size() {
        return cache.size();
    }
}
