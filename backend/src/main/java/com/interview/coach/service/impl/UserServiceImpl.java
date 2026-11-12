package com.interview.coach.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.interview.coach.common.BusinessException;
import com.interview.coach.common.UserRole;
import com.interview.coach.dto.LoginRequest;
import com.interview.coach.dto.LoginResponse;
import com.interview.coach.dto.RegisterRequest;
import com.interview.coach.entity.LoginLog;
import com.interview.coach.entity.User;
import com.interview.coach.mapper.LoginLogMapper;
import com.interview.coach.mapper.UserMapper;
import com.interview.coach.service.OnlineUserService;
import com.interview.coach.service.UserService;
import com.interview.coach.util.IpUtil;
import com.interview.coach.util.JwtUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class UserServiceImpl extends ServiceImpl<UserMapper, User> implements UserService {

    private final PasswordEncoder passwordEncoder;
    private final JwtUtil jwtUtil;
    private final LoginLogMapper loginLogMapper;
    private final OnlineUserService onlineUserService;

    @Override
    public LoginResponse login(LoginRequest request) {
        LambdaQueryWrapper<User> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(User::getUsername, request.getUsername());
        User user = getOne(wrapper);

        try {
            // 统一返回"用户名或密码错误"，避免用户名枚举
            if (user == null) {
                throw new BusinessException("用户名或密码错误");
            }
            if (user.getStatus() != 1) {
                throw new BusinessException("用户已被禁用");
            }
            if (!passwordEncoder.matches(request.getPassword(), user.getPassword())) {
                throw new BusinessException("用户名或密码错误");
            }

            // 登录成功：清除历史踢人标记，允许再次使用系统
            onlineUserService.removeKick(user.getId());
            saveLoginLog(user.getId(), request.getUsername(), "SUCCESS", "登录成功");

            Map<String, Object> claims = new HashMap<>();
            String token = jwtUtil.generateToken(user.getId(), user.getUsername(), claims);

            return new LoginResponse(
                    token,
                    user.getId(),
                    user.getUsername(),
                    user.getNickname(),
                    user.getRole()
            );
        } catch (BusinessException e) {
            // 登录失败记录（用户名不存在时 userId 为空），日志失败不影响主流程
            saveLoginLog(user != null ? user.getId() : null, request.getUsername(), "FAILURE", e.getMessage());
            throw e;
        }
    }

    @Override
    public void register(RegisterRequest request) {
        if (request.getPassword() == null || request.getPassword().length() < 6) {
            throw new BusinessException("密码长度不能少于6位");
        }

        if (request.getEmail() != null && !request.getEmail().matches("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+$")) {
            throw new BusinessException("邮箱格式不正确");
        }

        LambdaQueryWrapper<User> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(User::getUsername, request.getUsername());
        if (count(wrapper) > 0) {
            throw new BusinessException("用户名已存在");
        }

        if (request.getEmail() != null) {
            LambdaQueryWrapper<User> emailWrapper = new LambdaQueryWrapper<>();
            emailWrapper.eq(User::getEmail, request.getEmail());
            if (count(emailWrapper) > 0) {
                throw new BusinessException("邮箱已被注册");
            }
        }

        User user = new User();
        user.setUsername(request.getUsername());
        user.setPassword(passwordEncoder.encode(request.getPassword()));
        user.setEmail(request.getEmail());
        user.setNickname(request.getNickname() != null ? request.getNickname() : request.getUsername());
        user.setRole(UserRole.USER.getValue());
        user.setStatus(1);
        save(user);
    }

    @Override
    public User getUserInfo(Long userId) {
        return getById(userId);
    }

    /** 写登录日志；日志写入失败只打日志，不影响登录主流程 */
    private void saveLoginLog(Long userId, String username, String result, String message) {
        try {
            LoginLog loginLog = new LoginLog();
            loginLog.setUserId(userId);
            loginLog.setUsername(username);
            loginLog.setResult(result);
            loginLog.setMessage(message);
            if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attrs) {
                loginLog.setIp(IpUtil.getClientIp(attrs.getRequest()));
                String userAgent = attrs.getRequest().getHeader("User-Agent");
                loginLog.setUserAgent(userAgent != null && userAgent.length() > 255 ? userAgent.substring(0, 255) : userAgent);
            }
            loginLog.setCreateTime(LocalDateTime.now());
            loginLogMapper.insert(loginLog);
        } catch (Exception e) {
            log.warn("登录日志写入失败: {}", e.getMessage());
        }
    }
}