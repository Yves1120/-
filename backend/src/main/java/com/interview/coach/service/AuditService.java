package com.interview.coach.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.interview.coach.common.Result;
import com.interview.coach.entity.AuditLog;
import com.interview.coach.mapper.AuditLogMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Map;

@Service
@RequiredArgsConstructor
@Slf4j
public class AuditService {

    private final AuditLogMapper auditLogMapper;

    @Async
    public void logAsync(Long userId, String username, String operation, String target, String result, String clientIp) {
        AuditLog auditLog = new AuditLog();
        auditLog.setUserId(userId);
        auditLog.setUsername(username);
        auditLog.setOperation(operation);
        auditLog.setTarget(target);
        auditLog.setResult(result);
        auditLog.setClientIp(clientIp);
        auditLogMapper.insert(auditLog);
    }

    public Result<Page<AuditLog>> getAuditLogs(int page, int size, Long userId, String operation) {
        com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<AuditLog> wrapper =
                new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<>();
        if (userId != null) {
            wrapper.eq(AuditLog::getUserId, userId);
        }
        if (operation != null && !operation.isEmpty()) {
            wrapper.eq(AuditLog::getOperation, operation);
        }
        wrapper.orderByDesc(AuditLog::getCreateTime);
        Page<AuditLog> result = auditLogMapper.selectPage(new Page<>(page, size), wrapper);
        return Result.success(result);
    }

    public Result<Map<String, Object>> getAuditStats(int days) {
        Map<String, Object> stats = new LinkedHashMap<>();
        stats.put("queryDays", days);

        com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<AuditLog> wrapper =
                new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<>();
        wrapper.ge(AuditLog::getCreateTime,
                LocalDateTime.now().minusDays(days).format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")));
        long total = auditLogMapper.selectCount(wrapper);
        stats.put("totalOperations", total);

        wrapper.eq(AuditLog::getResult, "ERROR");
        long errors = auditLogMapper.selectCount(wrapper);
        stats.put("errorCount", errors);
        stats.put("errorRate", total > 0 ? String.format("%.2f%%", errors * 100.0 / total) : "0%");

        return Result.success(stats);
    }
}
