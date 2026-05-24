package com.interview.coach.util;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

public class SessionCache {

    private static final ConcurrentHashMap<String, CacheEntry> cache = new ConcurrentHashMap<>();
    private static final long DEFAULT_TTL_MINUTES = 30;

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

    public static String get(String key) {
        CacheEntry entry = cache.get(key);
        if (entry == null) return null;
        if (entry.isExpired()) {
            cache.remove(key);
            return null;
        }
        return entry.value;
    }

    public static void set(String key, String value) {
        set(key, value, DEFAULT_TTL_MINUTES);
    }

    public static void set(String key, String value, long ttlMinutes) {
        cache.put(key, new CacheEntry(value, ttlMinutes));
    }

    public static void delete(String key) {
        cache.remove(key);
    }

    public static boolean exists(String key) {
        String value = get(key);
        return value != null;
    }

    public static void cleanExpired() {
        cache.entrySet().removeIf(entry -> entry.getValue().isExpired());
    }
}