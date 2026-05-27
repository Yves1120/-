package com.interview.coach.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

@Service
@Slf4j
public class ConversationSummarizer {

    private final ConcurrentHashMap<String, ConversationBuffer> buffers = new ConcurrentHashMap<>();
    private static final int SHORT_MEMORY_SIZE = 10;
    private static final int LONG_MEMORY_SIZE = 50;
    private static final long EXPIRE_MINUTES = 60;

    private static class ConversationBuffer {
        final List<Message> shortMemory = Collections.synchronizedList(new ArrayList<>());
        final List<Message> longMemory = Collections.synchronizedList(new ArrayList<>());
        String lastSummary = "";
        long lastAccessTime = System.currentTimeMillis();

        static class Message {
            String role;
            String content;
            long timestamp;

            Message(String role, String content) {
                this.role = role;
                this.content = content;
                this.timestamp = System.currentTimeMillis();
            }
        }
    }

    public void addMessage(String sessionId, String role, String content) {
        ConversationBuffer buffer = buffers.computeIfAbsent(sessionId, k -> new ConversationBuffer());
        ConversationBuffer.Message msg = new ConversationBuffer.Message(role, content);
        buffer.lastAccessTime = System.currentTimeMillis();

        buffer.shortMemory.add(msg);
        if (buffer.shortMemory.size() > SHORT_MEMORY_SIZE) {
            ConversationBuffer.Message removed = buffer.shortMemory.remove(0);
            buffer.longMemory.add(removed);
            if (buffer.longMemory.size() > LONG_MEMORY_SIZE) {
                buffer.longMemory.remove(0);
            }
        }

        if (buffer.shortMemory.size() >= SHORT_MEMORY_SIZE / 2) {
            buffer.lastSummary = buildSummary(buffer);
        }
    }

    public String getLastSummary(String sessionId) {
        ConversationBuffer buffer = buffers.get(sessionId);
        if (buffer == null) {
            return "";
        }
        buffer.lastAccessTime = System.currentTimeMillis();
        return buffer.lastSummary;
    }

    public List<String> getRecentTopics(String sessionId) {
        ConversationBuffer buffer = buffers.get(sessionId);
        if (buffer == null) {
            return Collections.emptyList();
        }
        buffer.lastAccessTime = System.currentTimeMillis();
        List<String> topics = new ArrayList<>();
        for (ConversationBuffer.Message msg : buffer.shortMemory) {
            String topic = extractTopic(msg.content);
            if (topic != null && !topics.contains(topic)) {
                topics.add(topic);
            }
        }
        return topics;
    }

    public void clearSession(String sessionId) {
        buffers.remove(sessionId);
    }

    public void cleanExpired() {
        long now = System.currentTimeMillis();
        long expireMs = TimeUnit.MINUTES.toMillis(EXPIRE_MINUTES);
        buffers.entrySet().removeIf(e -> now - e.getValue().lastAccessTime > expireMs);
    }

    public Map<String, Object> getMemoryStats() {
        Map<String, Object> stats = new LinkedHashMap<>();
        cleanExpired();
        int totalShort = 0;
        int totalLong = 0;
        for (ConversationBuffer buffer : buffers.values()) {
            totalShort += buffer.shortMemory.size();
            totalLong += buffer.longMemory.size();
        }
        stats.put("activeSessions", buffers.size());
        stats.put("totalShortMessages", totalShort);
        stats.put("totalLongMessages", totalLong);
        stats.put("maxShortPerSession", SHORT_MEMORY_SIZE);
        stats.put("maxLongPerSession", LONG_MEMORY_SIZE);
        return stats;
    }

    private String buildSummary(ConversationBuffer buffer) {
        if (buffer.shortMemory.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        sb.append("[对话摘要] 最近讨论了以下知识点：");
        Set<String> topics = new LinkedHashSet<>();
        for (ConversationBuffer.Message msg : buffer.shortMemory) {
            String topic = extractTopic(msg.content);
            if (topic != null) {
                topics.add(topic);
            }
        }
        sb.append(String.join("、", topics));
        sb.append("。当前已进行").append(buffer.shortMemory.size() + buffer.longMemory.size()).append("轮对话。");
        return sb.toString();
    }

    private String extractTopic(String content) {
        if (content == null || content.length() < 5) {
            return null;
        }
        String[] keywords = {"Java", "Spring", "数据库", "Redis", "并发", "线程", "JVM", "GC", "锁",
                "HTTP", "TCP", "REST", "SQL", "NoSQL", "设计模式", "微服务", "Docker", "缓存",
                "Python", "JavaScript", "Vue", "React", "Linux", "Kubernetes", "消息队列"};
        for (String keyword : keywords) {
            if (content.contains(keyword)) {
                return keyword;
            }
        }
        if (content.length() > 6) {
            return content.substring(0, 6) + "...";
        }
        return null;
    }
}
