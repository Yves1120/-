package com.interview.coach.config;

import com.interview.coach.common.UserRole;
import com.interview.coach.entity.User;
import com.interview.coach.mapper.UserMapper;
import com.interview.coach.service.OnlineUserService;
import com.interview.coach.util.IpUtil;
import com.interview.coach.util.JwtUtil;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.scheduling.annotation.Scheduled;

@Component
@RequiredArgsConstructor
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final JwtUtil jwtUtil;
    private final UserMapper userMapper;
    private final OnlineUserService onlineUserService;

    private static final String BEARER_PREFIX = "Bearer ";
    private static final long CACHE_EXPIRE_MILLIS = 5 * 60 * 1000L;
    private static final int MAX_CACHE_SIZE = 1000;

    private final ConcurrentHashMap<String, UserStatus> userStatusCache = new ConcurrentHashMap<>();

    private static class UserStatus {
        final Integer status;
        final String role;
        final String username;
        final String nickname;
        final long timestamp;

        UserStatus(Integer status, String role, String username, String nickname) {
            this.status = status;
            this.role = role;
            this.username = username;
            this.nickname = nickname;
            this.timestamp = System.currentTimeMillis();
        }

        boolean isExpired() {
            return System.currentTimeMillis() - timestamp > CACHE_EXPIRE_MILLIS;
        }
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        String token = getTokenFromRequest(request);

        if (StringUtils.hasText(token) && jwtUtil.validateToken(token)) {
            Long userId = jwtUtil.getUserIdFromToken(token);
            String cacheKey = String.valueOf(userId);

            // 被管理员强制下线的用户直接拒绝
            if (onlineUserService.isKicked(userId)) {
                response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
                response.setContentType("application/json;charset=UTF-8");
                response.getWriter().write("{\"code\":401,\"message\":\"登录状态已被管理员强制下线，请重新登录\"}");
                return;
            }

            UserStatus cached = userStatusCache.get(cacheKey);
            UserStatus userStatus;

            if (cached != null && !cached.isExpired()) {
                userStatus = cached;
            } else {
                User user = userMapper.selectById(userId);
                if (user == null || user.getStatus() == null || user.getStatus() != 1) {
                    response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
                    response.setContentType("application/json;charset=UTF-8");
                    response.getWriter().write("{\"code\":401,\"message\":\"用户已被禁用或不存在\"}");
                    return;
                }
                userStatus = new UserStatus(user.getStatus(), user.getRole(), user.getUsername(), user.getNickname());
                if (userStatusCache.size() < MAX_CACHE_SIZE) {
                    userStatusCache.put(cacheKey, userStatus);
                }
            }

            if (userStatus.status == null || userStatus.status != 1) {
                response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
                response.setContentType("application/json;charset=UTF-8");
                response.getWriter().write("{\"code\":401,\"message\":\"用户已被禁用\"}");
                return;
            }

            UserRole userRole = UserRole.fromString(userStatus.role);
            List<SimpleGrantedAuthority> authorities = Collections.singletonList(
                    new SimpleGrantedAuthority(userRole.getAuthority())
            );
            UsernamePasswordAuthenticationToken authentication = new UsernamePasswordAuthenticationToken(
                    userId,
                    null,
                    authorities
            );
            authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
            SecurityContextHolder.getContext().setAuthentication(authentication);

            // 在线心跳：每个认证请求刷新在线状态
            onlineUserService.heartbeat(userId, userStatus.username, userStatus.nickname, IpUtil.getClientIp(request));
        }

        filterChain.doFilter(request, response);
    }

    private String getTokenFromRequest(HttpServletRequest request) {
        String bearerToken = request.getHeader("Authorization");
        if (StringUtils.hasText(bearerToken) && bearerToken.startsWith(BEARER_PREFIX)) {
            return bearerToken.substring(BEARER_PREFIX.length());
        }
        return null;
    }

    @Scheduled(fixedRate = 300000)
    public void cleanExpiredCache() {
        List<String> expiredKeys = new ArrayList<>();
        userStatusCache.forEach((key, status) -> {
            if (status.isExpired()) {
                expiredKeys.add(key);
            }
        });
        for (String key : expiredKeys) {
            userStatusCache.remove(key);
        }
    }
}