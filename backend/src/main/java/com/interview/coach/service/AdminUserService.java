package com.interview.coach.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.interview.coach.common.BusinessException;
import com.interview.coach.entity.InterviewSession;
import com.interview.coach.entity.LoginLog;
import com.interview.coach.entity.User;
import com.interview.coach.mapper.InterviewSessionMapper;
import com.interview.coach.mapper.LoginLogMapper;
import com.interview.coach.mapper.UserMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 管理员用户管理服务：用户列表、禁用/启用、角色分配、重置密码、登录日志查询
 */
@Service
@RequiredArgsConstructor
public class AdminUserService {

    private final UserMapper userMapper;
    private final InterviewSessionMapper interviewSessionMapper;
    private final LoginLogMapper loginLogMapper;
    private final OnlineUserService onlineUserService;
    private final PasswordEncoder passwordEncoder;

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final String PASSWORD_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghjkmnpqrstuvwxyz23456789";

    /** 分页查询用户列表（不返回密码），附带面试次数与在线状态 */
    public Map<String, Object> pageUsers(long page, long size, String keyword, String role, Integer status) {
        LambdaQueryWrapper<User> wrapper = new LambdaQueryWrapper<>();
        if (StringUtils.hasText(keyword)) {
            String kw = keyword.trim();
            wrapper.and(w -> w.like(User::getUsername, kw)
                    .or().like(User::getNickname, kw)
                    .or().like(User::getEmail, kw));
        }
        if (StringUtils.hasText(role)) {
            wrapper.eq(User::getRole, role);
        }
        if (status != null) {
            wrapper.eq(User::getStatus, status);
        }
        wrapper.orderByDesc(User::getCreateTime);

        Page<User> result = userMapper.selectPage(new Page<>(page, size), wrapper);

        // 各用户面试次数（一次会话 = 一次面试）
        Map<Long, Long> interviewCounts = new HashMap<>();
        List<Map<String, Object>> countRows = interviewSessionMapper.selectMaps(
                new QueryWrapper<InterviewSession>().select("user_id", "count(*) as cnt").groupBy("user_id"));
        for (Map<String, Object> row : countRows) {
            Object userId = row.get("user_id");
            Object cnt = row.get("cnt");
            if (userId instanceof Number idNum && cnt instanceof Number cntNum) {
                interviewCounts.put(idNum.longValue(), cntNum.longValue());
            }
        }

        List<Map<String, Object>> records = new ArrayList<>();
        for (User user : result.getRecords()) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", user.getId());
            item.put("username", user.getUsername());
            item.put("nickname", user.getNickname());
            item.put("email", user.getEmail());
            item.put("phone", user.getPhone());
            item.put("role", user.getRole());
            item.put("status", user.getStatus());
            item.put("createTime", user.getCreateTime());
            item.put("interviewCount", interviewCounts.getOrDefault(user.getId(), 0L));
            Map<String, Object> online = onlineUserService.getOnlineInfo(user.getId());
            item.put("online", online != null);
            item.put("lastActiveTime", online != null ? online.get("lastActiveTime") : null);
            records.add(item);
        }

        Map<String, Object> response = new HashMap<>();
        response.put("records", records);
        response.put("total", result.getTotal());
        response.put("pages", result.getPages());
        return response;
    }

    /** 禁用/启用用户；禁用同时踢下线，启用清除踢人标记 */
    public void updateStatus(Long id, Integer status) {
        if (status == null || (status != 0 && status != 1)) {
            throw new BusinessException("非法的状态值");
        }
        if (id.equals(currentUserId())) {
            throw new BusinessException("不能禁用当前登录的管理员自己");
        }
        User user = userMapper.selectById(id);
        if (user == null) {
            throw new BusinessException("用户不存在");
        }
        User update = new User();
        update.setId(id);
        update.setStatus(status);
        userMapper.updateById(update);

        if (status == 0) {
            onlineUserService.kick(id);
        } else {
            onlineUserService.removeKick(id);
        }
    }

    /** 分配角色（仅 USER / ADMIN），不允许修改自己的角色 */
    public void updateRole(Long id, String role) {
        // UserRole.fromString 对非法值会兜底为 USER，这里必须显式校验
        if (!"USER".equals(role) && !"ADMIN".equals(role)) {
            throw new BusinessException("非法的角色值");
        }
        if (id.equals(currentUserId())) {
            throw new BusinessException("不能修改当前登录管理员自己的角色");
        }
        User user = userMapper.selectById(id);
        if (user == null) {
            throw new BusinessException("用户不存在");
        }
        User update = new User();
        update.setId(id);
        update.setRole(role);
        userMapper.updateById(update);
    }

    /**
     * 重置密码；password 为空时生成随机 10 位密码并明文返回一次（仅本次响应可见）
     */
    public Map<String, Object> resetPassword(Long id, String password) {
        User user = userMapper.selectById(id);
        if (user == null) {
            throw new BusinessException("用户不存在");
        }
        boolean generated = !StringUtils.hasText(password);
        String plain = generated ? generateRandomPassword() : password;
        if (!generated && plain.length() < 6) {
            throw new BusinessException("密码长度不能少于6位");
        }

        User update = new User();
        update.setId(id);
        update.setPassword(passwordEncoder.encode(plain));
        userMapper.updateById(update);

        // 密码重置后踢下线，强制用新密码重新登录
        onlineUserService.kick(id);

        Map<String, Object> response = new HashMap<>();
        response.put("generated", generated);
        if (generated) {
            response.put("password", plain);
        }
        return response;
    }

    /** 分页查询登录日志 */
    public Map<String, Object> pageLoginLogs(long page, long size, String username, String result) {
        LambdaQueryWrapper<LoginLog> wrapper = new LambdaQueryWrapper<>();
        if (StringUtils.hasText(username)) {
            wrapper.like(LoginLog::getUsername, username.trim());
        }
        if (StringUtils.hasText(result)) {
            wrapper.eq(LoginLog::getResult, result);
        }
        wrapper.orderByDesc(LoginLog::getId);
        Page<LoginLog> result1 = loginLogMapper.selectPage(new Page<>(page, size), wrapper);

        Map<String, Object> response = new HashMap<>();
        response.put("records", result1.getRecords());
        response.put("total", result1.getTotal());
        response.put("pages", result1.getPages());
        return response;
    }

    /** 当前登录用户ID（JWT 过滤器把 userId 作为 principal） */
    private Long currentUserId() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof Long userId) {
            return userId;
        }
        return null;
    }

    private static String generateRandomPassword() {
        StringBuilder sb = new StringBuilder(10);
        for (int i = 0; i < 10; i++) {
            sb.append(PASSWORD_CHARS.charAt(RANDOM.nextInt(PASSWORD_CHARS.length())));
        }
        return sb.toString();
    }
}
