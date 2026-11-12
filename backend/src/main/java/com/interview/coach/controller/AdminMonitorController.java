package com.interview.coach.controller;

import com.interview.coach.common.Result;
import com.interview.coach.service.AdminUserService;
import com.interview.coach.service.OnlineUserService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * 管理员监控接口：在线用户、登录日志
 */
@RestController
@RequestMapping("/api/admin")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
public class AdminMonitorController {

    private final OnlineUserService onlineUserService;
    private final AdminUserService adminUserService;

    /** 在线用户列表 */
    @GetMapping("/online")
    public Result<List<Map<String, Object>>> online() {
        return Result.success(onlineUserService.listOnline());
    }

    /** 强制下线 */
    @DeleteMapping("/online/{userId}")
    public Result<Void> kick(@PathVariable Long userId) {
        onlineUserService.kick(userId);
        return Result.success();
    }

    /** 登录日志：分页 + 用户名/结果筛选 */
    @GetMapping("/login-logs")
    public Result<Map<String, Object>> loginLogs(
            @RequestParam(defaultValue = "1") long page,
            @RequestParam(defaultValue = "20") long size,
            @RequestParam(required = false) String username,
            @RequestParam(required = false) String result) {
        return Result.success(adminUserService.pageLoginLogs(page, size, username, result));
    }
}
