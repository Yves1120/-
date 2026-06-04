package com.interview.coach.util;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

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
        AtomicReference<String> result = new AtomicReference<>(null);
        cache.computeIfPresent(key, (k, entry) -> {
            if (entry.isExpired()) {
                return null; // removes the entry atomically
            }
            result.set(entry.value);
            return entry; // keeps the entry
        });
        return result.get();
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
        return get(key) != null;
    }

    public static void cleanExpired() {
        cache.entrySet().removeIf(entry -> entry.getValue().isExpired());
    }

    private static String questionKey(Long sessionId) {
        return "interview:session:" + sessionId + ":currentQuestion";
    }

    private static String countKey(Long sessionId) {
        return "interview:session:" + sessionId + ":questionCount";
    }

    public static void setCurrentQuestion(Long sessionId, String question) {
        set(questionKey(sessionId), question);
    }

    public static String getCurrentQuestion(Long sessionId) {
        return get(questionKey(sessionId));
    }

    public static void deleteCurrentQuestion(Long sessionId) {
        delete(questionKey(sessionId));
    }

    public static void setQuestionCount(Long sessionId, int count) {
        set(countKey(sessionId), String.valueOf(count));
    }

    public static int getQuestionCount(Long sessionId) {
        String countStr = get(countKey(sessionId));
        return countStr != null ? Integer.parseInt(countStr) : 1;
    }

    public static void deleteQuestionCount(Long sessionId) {
        delete(countKey(sessionId));
    }
}
