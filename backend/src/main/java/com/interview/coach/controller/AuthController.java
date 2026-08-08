package com.interview.coach.controller;

import com.interview.coach.annotation.RateLimit;
import com.interview.coach.common.BusinessException;
import com.interview.coach.common.Result;
import com.interview.coach.dto.LoginRequest;
import com.interview.coach.dto.LoginResponse;
import com.interview.coach.dto.RegisterRequest;
import com.interview.coach.dto.UserInfoResponse;
import com.interview.coach.entity.User;
import com.interview.coach.service.UserService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
@Slf4j
public class AuthController {

    private final UserService userService;

    @RateLimit(permits = 1.0, message = "登录请求太频繁，请稍后再试")
    @PostMapping("/login")
    public Result<LoginResponse> login(@RequestBody LoginRequest request) {
        try {
            LoginResponse response = userService.login(request);
            return Result.success(response);
        } catch (BusinessException e) {
            log.warn("登录失败(业务): username={}, error={}", request.getUsername(), e.getMessage());
            return Result.error(e.getMessage());
        } catch (Exception e) {
            log.error("登录失败(系统): username={}, error={}", request.getUsername(), e.getMessage(), e);
            return Result.error("登录服务异常，请稍后重试");
        }
    }

    @RateLimit(permits = 0.5, message = "注册请求太频繁，请稍后再试")
    @PostMapping("/register")
    public Result<Void> register(@RequestBody RegisterRequest request) {
        try {
            userService.register(request);
            return Result.success();
        } catch (BusinessException e) {
            log.warn("注册失败(业务): username={}, error={}", request.getUsername(), e.getMessage());
            return Result.error(e.getMessage());
        } catch (Exception e) {
            log.error("注册失败(系统): username={}, error={}", request.getUsername(), e.getMessage(), e);
            return Result.error("注册服务异常，请稍后重试");
        }
    }

    @GetMapping("/user/info")
    public Result<UserInfoResponse> getUserInfo(Authentication authentication) {
        Long userId = (Long) authentication.getPrincipal();
        User user = userService.getUserInfo(userId);
        UserInfoResponse userInfo = new UserInfoResponse(
                user.getId(), user.getUsername(), user.getNickname(),
                user.getRole(), user.getEmail(), user.getPhone(), user.getAvatar()
        );
        return Result.success(userInfo);
    }
}