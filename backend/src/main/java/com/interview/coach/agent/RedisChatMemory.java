package com.interview.coach.agent;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import dev.langchain4j.agent.tool.ToolExecutionRequest;
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.SystemMessage;
import dev.langchain4j.data.message.ToolExecutionResultMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.memory.ChatMemory;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ZSetOperations;
import org.springframework.data.redis.core.script.DefaultRedisScript;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;

@Slf4j
public class RedisChatMemory implements ChatMemory {

    private static final String KEY_PREFIX = "agent:chat:";
    private static final String SESSION_INDEX_KEY = "agent:sessions";

    private static final String TRIM_SCRIPT =
            "local key = KEYS[1]\n" +
            "local maxMsg = tonumber(ARGV[1])\n" +
            "local size = redis.call('LLEN', key)\n" +
            "if size <= maxMsg then return 0 end\n" +
            "local firstMsg = redis.call('LINDEX', key, 0)\n" +
            "local isSystem = false\n" +
            "if firstMsg then\n" +
            "  local decoded = cjson.decode(firstMsg)\n" +
            "  if decoded and decoded.type == 'SYSTEM' then isSystem = true end\n" +
            "end\n" +
            "if isSystem then\n" +
            "  if size - 1 > maxMsg then\n" +
            "    redis.call('LTRIM', key, 1, maxMsg)\n" +
            "  end\n" +
            "else\n" +
            "  redis.call('LTRIM', key, size - maxMsg, -1)\n" +
            "end\n" +
            "return 1\n";

    private final String sessionId;
    private final int maxMessages;
    private final long ttlMinutes;
    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;
    private final DefaultRedisScript<Long> trimScript;

    public RedisChatMemory(String sessionId, int maxMessages, long ttlMinutes,
                           StringRedisTemplate redisTemplate) {
        this.sessionId = sessionId;
        this.maxMessages = maxMessages;
        this.ttlMinutes = ttlMinutes;
        this.redisTemplate = redisTemplate;
        this.objectMapper = new ObjectMapper();
        this.trimScript = new DefaultRedisScript<>(TRIM_SCRIPT, Long.class);
    }

    @Override
    public Object id() {
        return sessionId;
    }

    private String getKey() {
        return KEY_PREFIX + sessionId;
    }

    @Override
    public void add(ChatMessage message) {
        try {
            String json = serializeMessage(message);
            String key = getKey();
            redisTemplate.opsForList().rightPush(key, json);

            redisTemplate.execute(trimScript,
                    java.util.Collections.singletonList(key),
                    String.valueOf(maxMessages));

            redisTemplate.expire(key, ttlMinutes, TimeUnit.MINUTES);

            touchSession(sessionId, redisTemplate);
        } catch (Exception e) {
            log.error("Redis add message failed, session={}", sessionId, e);
            throw new RuntimeException("Failed to add message to Redis", e);
        }
    }

    @Override
    public List<ChatMessage> messages() {
        try {
            String key = getKey();
            List<String> jsonList = redisTemplate.opsForList().range(key, 0, -1);
            if (jsonList == null || jsonList.isEmpty()) {
                return new ArrayList<>();
            }

            List<ChatMessage> messages = new ArrayList<>();
            for (String json : jsonList) {
                ChatMessage message = deserializeMessage(json);
                if (message != null) {
                    messages.add(message);
                }
            }
            return messages;
        } catch (Exception e) {
            log.error("Redis get messages failed, session={}", sessionId, e);
            return new ArrayList<>();
        }
    }

    @Override
    public void clear() {
        redisTemplate.delete(getKey());
        unregisterSession(sessionId, redisTemplate);
    }

    public boolean exists() {
        return Boolean.TRUE.equals(redisTemplate.hasKey(getKey()));
    }

    // ==================== 会话索引管理（Sorted Set 实现 LRU 淘汰） ====================

    public static List<String> registerSession(String sessionId, int maxSessions,
                                                StringRedisTemplate redisTemplate) {
        List<String> evicted = new ArrayList<>();
        try {
            ZSetOperations<String, String> zSet = redisTemplate.opsForZSet();
            double score = System.currentTimeMillis();
            zSet.add(SESSION_INDEX_KEY, sessionId, score);

            Long total = zSet.size(SESSION_INDEX_KEY);
            if (total != null && total > maxSessions) {
                long removeCount = total - maxSessions;
                Set<ZSetOperations.TypedTuple<String>> oldest = zSet.rangeWithScores(
                        SESSION_INDEX_KEY, 0, removeCount - 1);
                if (oldest != null) {
                    for (ZSetOperations.TypedTuple<String> tuple : oldest) {
                        String evictedId = tuple.getValue();
                        if (evictedId != null) {
                            redisTemplate.delete(KEY_PREFIX + evictedId);
                            zSet.remove(SESSION_INDEX_KEY, evictedId);
                            evicted.add(evictedId);
                            log.info("LRU淘汰会话: {}", evictedId);
                        }
                    }
                }
            }
        } catch (Exception e) {
            log.error("Register session failed: {}", sessionId, e);
        }
        return evicted;
    }

    public static void unregisterSession(String sessionId, StringRedisTemplate redisTemplate) {
        try {
            redisTemplate.opsForZSet().remove(SESSION_INDEX_KEY, sessionId);
        } catch (Exception e) {
            log.error("Unregister session failed: {}", sessionId, e);
        }
    }

    private static void touchSession(String sessionId, StringRedisTemplate redisTemplate) {
        try {
            redisTemplate.opsForZSet().add(SESSION_INDEX_KEY, sessionId, System.currentTimeMillis());
        } catch (Exception e) {
            log.error("Touch session failed: {}", sessionId, e);
        }
    }

    public static long getActiveSessionCount(StringRedisTemplate redisTemplate) {
        Long size = redisTemplate.opsForZSet().size(SESSION_INDEX_KEY);
        return size != null ? size : 0;
    }

    // ==================== 消息序列化/反序列化 ====================

    private String serializeMessage(ChatMessage message) throws Exception {
        ObjectNode node = objectMapper.createObjectNode();

        if (message instanceof SystemMessage) {
            node.put("type", "SYSTEM");
            node.put("text", ((SystemMessage) message).text());
        } else if (message instanceof UserMessage) {
            node.put("type", "USER");
            node.put("text", ((UserMessage) message).singleText());
        } else if (message instanceof AiMessage) {
            AiMessage aiMessage = (AiMessage) message;
            node.put("type", "AI");
            if (aiMessage.text() != null) {
                node.put("text", aiMessage.text());
            }
            if (aiMessage.hasToolExecutionRequests()) {
                ArrayNode tools = node.putArray("toolExecutionRequests");
                for (ToolExecutionRequest req : aiMessage.toolExecutionRequests()) {
                    ObjectNode reqNode = tools.addObject();
                    if (req.id() != null) {
                        reqNode.put("id", req.id());
                    }
                    reqNode.put("name", req.name());
                    reqNode.put("arguments", req.arguments());
                }
            }
        } else if (message instanceof ToolExecutionResultMessage) {
            ToolExecutionResultMessage resultMsg = (ToolExecutionResultMessage) message;
            node.put("type", "TOOL_EXECUTION_RESULT");
            node.put("text", resultMsg.text());
            if (resultMsg.id() != null) {
                node.put("toolId", resultMsg.id());
            }
            node.put("toolName", resultMsg.toolName());
        }

        return objectMapper.writeValueAsString(node);
    }

    private ChatMessage deserializeMessage(String json) throws Exception {
        JsonNode node = objectMapper.readTree(json);
        String type = node.get("type").asText();

        switch (type) {
            case "SYSTEM":
                return SystemMessage.from(node.get("text").asText());
            case "USER":
                return UserMessage.from(node.get("text").asText());
            case "AI": {
                String text = node.has("text") ? node.get("text").asText() : null;
                List<ToolExecutionRequest> toolRequests = new ArrayList<>();
                if (node.has("toolExecutionRequests")) {
                    for (JsonNode reqNode : node.get("toolExecutionRequests")) {
                        ToolExecutionRequest.Builder builder = ToolExecutionRequest.builder()
                                .name(reqNode.get("name").asText())
                                .arguments(reqNode.get("arguments").asText());
                        if (reqNode.has("id") && !reqNode.get("id").isNull()) {
                            builder.id(reqNode.get("id").asText());
                        }
                        toolRequests.add(builder.build());
                    }
                }
                if (!toolRequests.isEmpty()) {
                    return AiMessage.aiMessage(text, toolRequests);
                }
                return AiMessage.from(text);
            }
            case "TOOL_EXECUTION_RESULT": {
                String text = node.get("text").asText();
                String toolId = node.has("toolId") ? node.get("toolId").asText() : null;
                String toolName = node.has("toolName") ? node.get("toolName").asText() : null;
                if (toolId != null && toolName != null) {
                    return ToolExecutionResultMessage.from(toolId, toolName, text);
                }
                return ToolExecutionResultMessage.toolExecutionResultMessage(toolId, toolName, text);
            }
            default:
                log.warn("Unknown message type: {}", type);
                return null;
        }
    }
}
