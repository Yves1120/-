package com.interview.coach.controller;

import com.interview.coach.common.Result;
import com.interview.coach.service.AdminUserService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * 管理员用户管理接口
 */
@RestController
@RequestMapping("/api/admin/users")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
public class AdminUserController {

    private final AdminUserService adminUserService;

    /** 用户列表：分页 + 关键词/角色/状态筛选 */
    @GetMapping
    public Result<Map<String, Object>> list(
            @RequestParam(defaultValue = "1") long page,
            @RequestParam(defaultValue = "10") long size,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String role,
            @RequestParam(required = false) Integer status) {
        return Result.success(adminUserService.pageUsers(page, size, keyword, role, status));
    }

    /** 禁用/启用用户 */
    @PutMapping("/{id}/status")
    public Result<Void> updateStatus(@PathVariable Long id, @RequestBody Map<String, Integer> body) {
        adminUserService.updateStatus(id, body.get("status"));
        return Result.success();
    }

    /** 分配角色（USER / ADMIN） */
    @PutMapping("/{id}/role")
    public Result<Void> updateRole(@PathVariable Long id, @RequestBody Map<String, String> body) {
        adminUserService.updateRole(id, body.get("role"));
        return Result.success();
    }

    /** 重置密码；不传密码则生成随机密码并在本次响应中明文返回一次 */
    @PostMapping("/{id}/reset-password")
    public Result<Map<String, Object>> resetPassword(@PathVariable Long id,
                                                     @RequestBody(required = false) Map<String, String> body) {
        String password = body != null ? body.get("password") : null;
        return Result.success(adminUserService.resetPassword(id, password));
    }
}
