package com.interview.coach.controller;

import com.interview.coach.annotation.RateLimit;
import com.interview.coach.common.Result;
import com.interview.coach.dto.LoginRequest;
import com.interview.coach.dto.LoginResponse;
import com.interview.coach.dto.RegisterRequest;
import com.interview.coach.entity.User;
import com.interview.coach.service.UserService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
@CrossOrigin
@Slf4j
public class AuthController {

    private final UserService userService;

    @RateLimit(permits = 1.0, message = "登录请求太频繁，请稍后再试")
    @PostMapping("/login")
    public Result<LoginResponse> login(@RequestBody LoginRequest request) {
        try {
            LoginResponse response = userService.login(request);
            return Result.success(response);
        } catch (Exception e) {
            log.warn("登录失败: username={}, error={}", request.getUsername(), e.getMessage());
            return Result.error("用户名或密码错误");
        }
    }

    @RateLimit(permits = 0.5, message = "注册请求太频繁，请稍后再试")
    @PostMapping("/register")
    public Result<Void> register(@RequestBody RegisterRequest request) {
        try {
            userService.register(request);
            return Result.success();
        } catch (Exception e) {
            log.warn("注册失败: username={}, error={}", request.getUsername(), e.getMessage());
            return Result.error("注册失败，请稍后重试");
        }
    }

    @GetMapping("/user/info")
    public Result<User> getUserInfo(Authentication authentication) {
        Long userId = (Long) authentication.getPrincipal();
        User user = userService.getUserInfo(userId);
        user.setPassword(null);
        return Result.success(user);
    }
}