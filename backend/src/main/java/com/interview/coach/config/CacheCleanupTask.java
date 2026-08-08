package com.interview.coach.config;

import com.interview.coach.util.OptimizedSessionCache;
import com.interview.coach.util.SessionCache;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 定时清理本地会话缓存中的过期条目，避免长时间运行后内存泄漏。
 */
@Slf4j
@Component
public class CacheCleanupTask {

    /**
     * 每 5 分钟清理一次过期缓存条目。
     */
    @Scheduled(fixedRate = 300000)
    public void cleanExpiredCache() {
        SessionCache.cleanExpired();
        OptimizedSessionCache.cleanExpired();
    }
}