package com.interview.coach.config;

import com.google.common.util.concurrent.RateLimiter;
import com.interview.coach.annotation.RateLimit;
import com.interview.coach.common.Result;
import jakarta.servlet.http.HttpServletRequest;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.lang.reflect.Method;
import java.util.concurrent.ConcurrentHashMap;

@Aspect
@Component
public class RateLimitAspect {

    private final ConcurrentHashMap<String, RateLimiter> limiters = new ConcurrentHashMap<>();

    @Around("@annotation(com.interview.coach.annotation.RateLimit)")
    public Object around(ProceedingJoinPoint pjp) throws Throwable {
        MethodSignature signature = (MethodSignature) pjp.getSignature();
        Method method = signature.getMethod();
        RateLimit rateLimit = method.getAnnotation(RateLimit.class);

        String key = buildKey(method);
        RateLimiter limiter = limiters.computeIfAbsent(key, k -> RateLimiter.create(rateLimit.permits()));

        if (!limiter.tryAcquire()) {
            return Result.error(rateLimit.message());
        }

        return pjp.proceed();
    }

    private String buildKey(Method method) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() != null) {
            return method.getDeclaringClass().getSimpleName() + ":" + method.getName() + ":" + auth.getPrincipal();
        }
        // 未认证接口（登录/注册）按客户端IP限流：避免所有匿名请求共享同一个"anonymous"限流器，
        // 既起不到防爆破作用，也会被单客户端耗尽后锁死全站登录
        return method.getDeclaringClass().getSimpleName() + ":" + method.getName() + ":ip:" + resolveClientIp();
    }

    private String resolveClientIp() {
        try {
            ServletRequestAttributes attrs = (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
            if (attrs == null) {
                return "unknown";
            }
            HttpServletRequest request = attrs.getRequest();
            String forwarded = request.getHeader("X-Forwarded-For");
            // 生产环境若经反向代理，需把代理配置为可信并覆盖该头，否则 X-Forwarded-For 可被伪造
            if (forwarded != null && !forwarded.isBlank()) {
                return forwarded.split(",")[0].trim();
            }
            return request.getRemoteAddr();
        } catch (Exception e) {
            return "unknown";
        }
    }
}
