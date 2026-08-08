package com.interview.coach.config;

import com.interview.coach.service.AuditService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.annotation.Pointcut;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

@Aspect
@Component
@RequiredArgsConstructor
@Slf4j
public class AuditAspect {

    private final AuditService auditService;

    @Pointcut("execution(* com.interview.coach.controller..*(..)) && !execution(* com.interview.coach.controller.AuthController.*(..))")
    public void controllerPointcut() {
    }

    @Around("controllerPointcut()")
    public Object around(ProceedingJoinPoint joinPoint) throws Throwable {
        long start = System.currentTimeMillis();
        MethodSignature signature = (MethodSignature) joinPoint.getSignature();
        String operation = signature.getMethod().getName();
        String className = signature.getDeclaringType().getSimpleName();

        String resultStatus = "SUCCESS";
        Object returnValue;
        try {
            returnValue = joinPoint.proceed();
        } catch (Exception e) {
            resultStatus = "ERROR";
            throw e;
        } finally {
            long elapsed = System.currentTimeMillis() - start;
            if (elapsed > 3000) {
                log.warn("慢操作: {}.{} 耗时{}ms", className, operation, elapsed);
            }
        }

        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        Long userId = null;
        String username = "anonymous";
        if (auth != null && auth.getPrincipal() instanceof Long) {
            userId = (Long) auth.getPrincipal();
            username = auth.getName();
        }

        String clientIp = "unknown";
        ServletRequestAttributes attrs = (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
        if (attrs != null) {
            HttpServletRequest request = attrs.getRequest();
            String xff = request.getHeader("X-Forwarded-For");
            if (xff != null && !xff.isBlank()) {
                // X-Forwarded-For 可被客户端伪造，此处仅取链路中第一个 IP。
                // 生产环境若部署反向代理，应配置可信代理列表，仅从可信代理的请求中解析该头。
                clientIp = xff.split(",")[0].trim();
            } else {
                clientIp = request.getRemoteAddr();
            }
        }

        auditService.logAsync(userId, username, className + "." + operation, className, resultStatus, clientIp);
        return returnValue;
    }
}