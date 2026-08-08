package com.interview.coach.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.interview.coach.common.Result;
import com.interview.coach.entity.AuditLog;
import com.interview.coach.service.AuditService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/audit")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
public class AuditController {

    private final AuditService auditService;

    @GetMapping("/logs")
    public Result<Page<AuditLog>> logs(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) Long userId,
            @RequestParam(required = false) String operation) {
        return auditService.getAuditLogs(page, size, userId, operation);
    }

    @GetMapping("/stats")
    public Result<Map<String, Object>> stats(@RequestParam(defaultValue = "7") int days) {
        return auditService.getAuditStats(days);
    }
}