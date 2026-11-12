package com.interview.coach.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 在线用户服务：基于 Redis 的心跳在线状态 + 强制下线（踢人）
 *
 * 在线判定：每个携带合法 JWT 的请求都会刷新 online:{userId}（TTL 30 分钟），
 * TTL 过期即视为离线；踢人通过 kick:{userId} 标记实现，过滤器命中标记即拒绝。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class OnlineUserService {

    private final StringRedisTemplate redisTemplate;

    private static final String ONLINE_KEY_PREFIX = "online:";
    private static final String KICK_KEY_PREFIX = "kick:";
    private static final Duration ONLINE_TTL = Duration.ofMinutes(30);
    private static final Duration KICK_TTL = Duration.ofHours(24);
    private static final ObjectMapper MAPPER = new ObjectMapper();

    /** 请求心跳：刷新在线状态，保留首次登录时间 */
    public void heartbeat(Long userId, String username, String nickname, String ip) {
        try {
            String key = ONLINE_KEY_PREFIX + userId;
            long now = System.currentTimeMillis();
            long loginTime = now;
            String old = redisTemplate.opsForValue().get(key);
            if (old != null) {
                try {
                    loginTime = MAPPER.readTree(old).path("loginTime").asLong(now);
                } catch (Exception ignored) {
                }
            }
            Map<String, Object> value = new HashMap<>();
            value.put("userId", userId);
            value.put("username", username);
            value.put("nickname", nickname);
            value.put("ip", ip);
            value.put("loginTime", loginTime);
            value.put("lastActiveTime", now);
            redisTemplate.opsForValue().set(key, MAPPER.writeValueAsString(value), ONLINE_TTL);
        } catch (Exception e) {
            // 心跳失败不影响业务
            log.debug("在线心跳写入失败: {}", e.getMessage());
        }
    }

    /** 在线用户列表（按最后活跃时间倒序） */
    public List<Map<String, Object>> listOnline() {
        List<Map<String, Object>> result = new ArrayList<>();
        Set<String> keys = redisTemplate.keys(ONLINE_KEY_PREFIX + "*");
        if (keys == null || keys.isEmpty()) {
            return result;
        }
        for (String key : keys) {
            try {
                String value = redisTemplate.opsForValue().get(key);
                if (value == null) {
                    continue;
                }
                Map<String, Object> item = MAPPER.readValue(value, new TypeReference<Map<String, Object>>() {
                });
                result.add(item);
            } catch (Exception ignored) {
            }
        }
        result.sort(Comparator.comparingLong((Map<String, Object> m) -> toLong(m.get("lastActiveTime"))).reversed());
        return result;
    }

    /** 单个用户的在线信息（用于用户列表展示最近活跃），不在线返回 null */
    public Map<String, Object> getOnlineInfo(Long userId) {
        try {
            String value = redisTemplate.opsForValue().get(ONLINE_KEY_PREFIX + userId);
            if (value == null) {
                return null;
            }
            return MAPPER.readValue(value, new TypeReference<Map<String, Object>>() {
            });
        } catch (Exception e) {
            return null;
        }
    }

    /** 踢下线：写踢人标记 + 清在线状态，下一次请求即被拦截 */
    public void kick(Long userId) {
        redisTemplate.opsForValue().set(KICK_KEY_PREFIX + userId, String.valueOf(System.currentTimeMillis()), KICK_TTL);
        redisTemplate.delete(ONLINE_KEY_PREFIX + userId);
    }

    /** 是否已被强制下线 */
    public boolean isKicked(Long userId) {
        return Boolean.TRUE.equals(redisTemplate.hasKey(KICK_KEY_PREFIX + userId));
    }

    /** 清除踢人标记（重新登录 / 重新启用时调用） */
    public void removeKick(Long userId) {
        redisTemplate.delete(KICK_KEY_PREFIX + userId);
    }

    private static long toLong(Object value) {
        return value instanceof Number n ? n.longValue() : 0L;
    }
}
