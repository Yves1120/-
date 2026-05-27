package com.interview.coach.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.interview.coach.common.Result;
import com.interview.coach.entity.TokenUsage;
import com.interview.coach.mapper.TokenUsageMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Service
@Slf4j
public class TokenUsageService {

    private final TokenUsageMapper tokenUsageMapper;

    public TokenUsageService(TokenUsageMapper tokenUsageMapper) {
        this.tokenUsageMapper = tokenUsageMapper;
    }

    @Async
    public void recordUsage(Long userId, String model, String purpose, int promptTokens, int completionTokens, long costMillis, boolean cacheHit) {
        TokenUsage usage = new TokenUsage();
        usage.setUserId(userId);
        usage.setModel(model);
        usage.setPurpose(purpose);
        usage.setPromptTokens(promptTokens);
        usage.setCompletionTokens(completionTokens);
        usage.setTotalTokens(promptTokens + completionTokens);
        usage.setCostMillis(costMillis);
        usage.setCacheHit(cacheHit);
        tokenUsageMapper.insert(usage);
    }

    public Result<Map<String, Object>> getUsageStats(Long userId, int days) {
        Map<String, Object> stats = new LinkedHashMap<>();

        LambdaQueryWrapper<TokenUsage> wrapper = new LambdaQueryWrapper<>();
        if (userId != null) {
            wrapper.eq(TokenUsage::getUserId, userId);
        }
        wrapper.ge(TokenUsage::getCreateTime, LocalDateTime.now().minusDays(days));
        java.util.List<TokenUsage> usages = tokenUsageMapper.selectList(wrapper);

        long totalTokens = usages.stream().mapToLong(TokenUsage::getTotalTokens).sum();
        long cacheHits = usages.stream().filter(u -> Boolean.TRUE.equals(u.getCacheHit())).count();

        stats.put("queryDays", days);
        stats.put("totalCalls", usages.size());
        stats.put("totalTokens", totalTokens);
        stats.put("estimatedCost", String.format("$%.4f", totalTokens / 1000000.0 * 2.0));
        stats.put("cacheHits", cacheHits);
        stats.put("cacheHitRate", usages.size() > 0 ? String.format("%.1f%%", cacheHits * 100.0 / usages.size()) : "0%");
        stats.put("avgTokensPerCall", usages.size() > 0 ? totalTokens / usages.size() : 0);

        return Result.success(stats);
    }

    public Result<String> clearOldLogs(int days) {
        LambdaQueryWrapper<TokenUsage> wrapper = new LambdaQueryWrapper<>();
        wrapper.le(TokenUsage::getCreateTime,
                LocalDateTime.now().minusDays(days).format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")));
        int deleted = tokenUsageMapper.delete(wrapper);
        log.info("清理旧Token记录: {}条", deleted);
        return Result.success("已清理" + deleted + "条旧记录");
    }
}
