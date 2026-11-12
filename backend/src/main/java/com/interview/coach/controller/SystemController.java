package com.interview.coach.controller;

import com.interview.coach.common.Result;
import com.interview.coach.service.ConversationSummarizer;
import com.interview.coach.service.TokenUsageService;
import com.interview.coach.util.OptimizedSessionCache;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/system")
@RequiredArgsConstructor
public class SystemController {

    private final TokenUsageService tokenUsageService;
    private final ConversationSummarizer conversationSummarizer;

    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/cache-stats")
    public Result<Map<String, Object>> cacheStats() {
        return Result.success(OptimizedSessionCache.getCacheStats());
    }

    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/memory-stats")
    public Result<Map<String, Object>> memoryStats() {
        return Result.success(conversationSummarizer.getMemoryStats());
    }

    @GetMapping("/token-stats")
    public Result<Map<String, Object>> tokenStats(
            @RequestParam(defaultValue = "7") int days,
            Authentication authentication) {
        // Token 统计按角色区分范围：管理员查看全站，普通用户只能查看自己的
        boolean isAdmin = authentication != null && authentication.getAuthorities().stream()
                .anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
        Long userId = isAdmin ? null : (authentication != null ? (Long) authentication.getPrincipal() : null);
        return tokenUsageService.getUsageStats(userId, days);
    }

    @PreAuthorize("hasRole('ADMIN')")
    @DeleteMapping("/token-logs")
    public Result<String> clearTokenLogs(@RequestParam(defaultValue = "30") int days) {
        return tokenUsageService.clearOldLogs(days);
    }

    @GetMapping("/health")
    public Result<Map<String, Object>> health() {
        Map<String, Object> info = new HashMap<>();
        info.put("status", "UP");
        info.put("cacheEntries", OptimizedSessionCache.size());
        return Result.success(info);
    }
}