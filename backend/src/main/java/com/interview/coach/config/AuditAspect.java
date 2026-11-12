package com.interview.coach.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.interview.coach.entity.AuditLog;
import com.interview.coach.service.AuditService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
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
import org.springframework.validation.BindingResult;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.multipart.MultipartFile;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

@Aspect
@Component
@RequiredArgsConstructor
@Slf4j
public class AuditAspect {

    private final AuditService auditService;
    private final ObjectMapper objectMapper;

    /** 敏感字段脱敏：password/token/secret/apiKey 等字段的值替换为 *** */
    private static final Pattern SENSITIVE_PATTERN =
            Pattern.compile("(\"(password|passwd|token|secret|apiKey|api_key)\"\\s*:\\s*\")([^\"]*)(\")", Pattern.CASE_INSENSITIVE);
    /** 入参最大记录长度，防止大报文撑爆审计表 */
    private static final int MAX_PARAMS_LENGTH = 500;
    /** 慢操作阈值（毫秒） */
    private static final long SLOW_THRESHOLD_MS = 3000;

    @Pointcut("execution(* com.interview.coach.controller..*(..)) && !execution(* com.interview.coach.controller.AuthController.*(..))")
    public void controllerPointcut() {
    }

    @Around("controllerPointcut()")
    public Object around(ProceedingJoinPoint joinPoint) throws Throwable {
        long start = System.currentTimeMillis();
        MethodSignature signature = (MethodSignature) joinPoint.getSignature();
        String operation = signature.getMethod().getName();
        String className = signature.getDeclaringType().getSimpleName();

        // 提取 HTTP 请求信息（异步线程里 RequestContextHolder 不可用，必须在切面线程内取）
        HttpServletRequest request = null;
        ServletRequestAttributes attrs = (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
        if (attrs != null) {
            request = attrs.getRequest();
        }
        String httpMethod = request != null ? request.getMethod() : "unknown";
        String requestUri = request != null ? request.getRequestURI() : "unknown";

        long elapsed;
        String resultStatus = "SUCCESS";
        Object returnValue;
        try {
            returnValue = joinPoint.proceed();
        } catch (Exception e) {
            resultStatus = "ERROR";
            throw e;
        } finally {
            elapsed = System.currentTimeMillis() - start;
            // 每个请求都记录访问日志：方法/路径/结果/耗时，线上排查的第一入口
            log.info("[API访问] {} {} -> {}.{} 结果:{} 耗时{}ms",
                    httpMethod, requestUri, className, operation, resultStatus, elapsed);
            if (elapsed > SLOW_THRESHOLD_MS) {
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

        String clientIp = resolveClientIp(request);

        AuditLog auditLog = new AuditLog();
        auditLog.setUserId(userId);
        auditLog.setUsername(username);
        auditLog.setOperation(className + "." + operation);
        auditLog.setTarget(className);
        auditLog.setResult(resultStatus);
        auditLog.setClientIp(clientIp);
        auditLog.setHttpMethod(httpMethod);
        auditLog.setRequestUri(requestUri);
        auditLog.setElapsedMs((int) elapsed);
        auditLog.setRequestParams(sanitizeParams(joinPoint.getArgs()));

        auditService.logAsync(auditLog);
        return returnValue;
    }

    /** 解析客户端 IP：优先 X-Forwarded-For（仅取第一个 IP），否则用远端地址 */
    private String resolveClientIp(HttpServletRequest request) {
        if (request == null) {
            return "unknown";
        }
        String xff = request.getHeader("X-Forwarded-For");
        if (xff != null && !xff.isBlank()) {
            // X-Forwarded-For 可被客户端伪造，此处仅取链路中第一个 IP。
            // 生产环境若部署反向代理，应配置可信代理列表，仅从可信代理的请求中解析该头。
            return xff.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }

    /**
     * 序列化 Controller 入参并脱敏：过滤框架对象（request/response/校验结果等），
     * password/token/secret 类字段替换为 ***，超长截断，序列化失败不影响主流程。
     */
    private String sanitizeParams(Object[] args) {
        if (args == null || args.length == 0) {
            return null;
        }
        List<Object> filtered = new ArrayList<>();
        for (Object arg : args) {
            if (arg == null) {
                continue;
            }
            // 框架自带对象不记录（无排查价值且可能无法序列化）
            if (arg instanceof HttpServletRequest || arg instanceof HttpServletResponse
                    || arg instanceof MultipartFile || arg instanceof BindingResult
                    || arg instanceof Authentication) {
                continue;
            }
            filtered.add(arg);
        }
        if (filtered.isEmpty()) {
            return null;
        }
        try {
            String json = objectMapper.writeValueAsString(filtered);
            json = SENSITIVE_PATTERN.matcher(json).replaceAll("$1***$4");
            if (json.length() > MAX_PARAMS_LENGTH) {
                json = json.substring(0, MAX_PARAMS_LENGTH) + "...(截断)";
            }
            return json;
        } catch (Exception e) {
            // 参数序列化失败不能影响业务，仅提示存在参数
            log.debug("[审计] 入参序列化失败: {}", e.getMessage());
            return "(参数序列化失败)";
        }
    }
}
