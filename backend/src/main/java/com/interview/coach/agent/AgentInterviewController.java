package com.interview.coach.agent;

import java.net.SocketTimeoutException;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeoutException;

import com.interview.coach.annotation.RateLimit;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import com.interview.coach.common.Result;

@Slf4j
@RestController
@RequestMapping("/api/agent/interview")
public class AgentInterviewController {

    private final InterviewAgentService interviewAgentService;
    private final Executor agentExecutor;

    public AgentInterviewController(InterviewAgentService interviewAgentService,
                                    @Qualifier("agentExecutor") Executor agentExecutor) {
        this.interviewAgentService = interviewAgentService;
        this.agentExecutor = agentExecutor;
    }

    /**
     * 从安全上下文获取当前登录用户 ID；未登录（无 Authentication）时返回 null，
     * 由调用方返回 401，避免直接 getPrincipal() 触发 NullPointerException。
     */
    private Long currentUserId() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !(auth.getPrincipal() instanceof Long)) {
            return null;
        }
        return (Long) auth.getPrincipal();
    }

    @RateLimit(permits = 2.0, message = "AI面试请求太频繁，请稍后再试")
    @PostMapping("/start")
    public CompletableFuture<Result<Map<String, Object>>> startInterview(@RequestBody Map<String, Object> request) {
        Long userId = currentUserId();
        if (userId == null) {
            return CompletableFuture.completedFuture(Result.unauthorized("请先登录"));
        }
        if (request.get("positionId") == null) {
            return CompletableFuture.completedFuture(Result.error("岗位ID不能为空"));
        }
        if (request.get("positionName") == null) {
            return CompletableFuture.completedFuture(Result.error("岗位名称不能为空"));
        }
        Long positionId = parseLong(request.get("positionId"));
        if (positionId == null) {
            return CompletableFuture.completedFuture(Result.badRequest("岗位ID格式错误"));
        }
        String positionName = (String) request.get("positionName");
        String difficulty = (String) request.getOrDefault("difficulty", "MEDIUM");
        Long resumeId = request.get("resumeId") != null ? parseLong(request.get("resumeId")) : null;
        // 启动面试包含完整 LLM 工具循环（最长 60s+），必须与其他端点一样放入 agentExecutor，
        // 避免 Tomcat 请求线程被长任务占满
        try {
            return CompletableFuture.supplyAsync(
                    () -> interviewAgentService.startAgentInterview(userId, positionId, positionName, difficulty, resumeId),
                    agentExecutor
            ).exceptionally(ex -> handleAsyncException("Agent面试启动", positionId, ex));
        } catch (RejectedExecutionException ex) {
            return CompletableFuture.completedFuture(handleAsyncException("Agent面试启动", positionId, ex));
        }
    }

    @RateLimit(permits = 3.0, message = "AI对话请求太频繁，请稍后再试")
    @PostMapping("/message")
    public CompletableFuture<Result<String>> chat(@RequestBody Map<String, Object> request) {
        Long userId = currentUserId();
        if (userId == null) {
            return CompletableFuture.completedFuture(Result.unauthorized("请先登录"));
        }
        Long sessionId = parseLong(request.get("sessionId"));
        if (sessionId == null) {
            return CompletableFuture.completedFuture(Result.badRequest("会话ID不能为空"));
        }
        String message = (String) request.get("message");
        if (message == null || message.isBlank()) {
            return CompletableFuture.completedFuture(Result.badRequest("消息不能为空"));
        }
        try {
            return CompletableFuture.supplyAsync(
                    () -> interviewAgentService.chatInSession(sessionId, userId, message),
                    agentExecutor
            ).exceptionally(ex -> handleAsyncException("Agent对话", sessionId, ex));
        } catch (RejectedExecutionException ex) {
            return CompletableFuture.completedFuture(handleAsyncException("Agent对话", sessionId, ex));
        }
    }

    @RateLimit(permits = 3.0, message = "AI对话请求太频繁，请稍后再试")
    @PostMapping(value = "/message/stream", produces = org.springframework.http.MediaType.TEXT_EVENT_STREAM_VALUE)
    public ResponseEntity<SseEmitter> chatStream(@RequestBody Map<String, Object> request) {
        Long userId = currentUserId();
        if (userId == null) {
            return ResponseEntity.status(org.springframework.http.HttpStatus.UNAUTHORIZED).build();
        }
        Long sessionId = parseLong(request.get("sessionId"));
        if (sessionId == null) {
            return ResponseEntity.badRequest().build();
        }
        String message = (String) request.get("message");
        if (message == null || message.isBlank()) {
            return ResponseEntity.badRequest().build();
        }

        SseEmitter emitter = new SseEmitter(120_000L);
        final Long sid = sessionId;
        final Long uid = userId;
        final String msg = message;
        try {
            CompletableFuture.runAsync(() -> {
                interviewAgentService.chatInSessionStream(sid, uid, msg, emitter);
            }, agentExecutor).exceptionally(ex -> {
                Throwable cause = ex instanceof CompletionException ? ex.getCause() : ex;
                log.error("[Agent对话流式] 异常 sessionId={}, error={}", sid, cause.getMessage(), cause);
                try { emitter.complete(); } catch (Exception ignore) { }
                return null;
            });
        } catch (RejectedExecutionException ex) {
            log.warn("[Agent对话流式] 线程池已满 sessionId={}", sid);
            return ResponseEntity.status(org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE).build();
        }
        emitter.onTimeout(() -> { log.warn("[Agent对话流式] 超时 sessionId={}", sid); emitter.complete(); });
        emitter.onError(ex -> log.warn("[Agent对话流式] emitter错误 sessionId={}, error={}", sid, ex.getMessage()));
        return ResponseEntity.ok(emitter);
    }
    @RateLimit(permits = 3.0, message = "代码提交太频繁，请稍后再试")
    @PostMapping("/code")
    public CompletableFuture<Result<String>> submitCode(@RequestBody Map<String, Object> request) {
        Long userId = currentUserId();
        if (userId == null) {
            return CompletableFuture.completedFuture(Result.unauthorized("请先登录"));
        }
        Long sessionId = parseLong(request.get("sessionId"));
        if (sessionId == null) {
            return CompletableFuture.completedFuture(Result.badRequest("会话ID不能为空"));
        }
        String code = (String) request.get("code");
        if (code == null || code.isBlank()) {
            return CompletableFuture.completedFuture(Result.badRequest("代码不能为空"));
        }
        String language = (String) request.get("language");
        if (language == null || language.isBlank()) {
            return CompletableFuture.completedFuture(Result.badRequest("编程语言不能为空"));
        }
        try {
            return CompletableFuture.supplyAsync(
                    () -> interviewAgentService.submitCode(sessionId, userId, code, language),
                    agentExecutor
            ).exceptionally(ex -> handleAsyncException("Agent代码提交", sessionId, ex));
        } catch (RejectedExecutionException ex) {
            return CompletableFuture.completedFuture(handleAsyncException("Agent代码提交", sessionId, ex));
        }
    }

    @GetMapping("/history")
    public Result<Map<String, Object>> getHistory(@RequestParam Long sessionId) {
        Long userId = currentUserId();
        if (userId == null) {
            return Result.unauthorized("请先登录");
        }
        return interviewAgentService.getSessionHistory(sessionId, userId);
    }

    @RateLimit(permits = 2.0, message = "结束面试请求太频繁")
    @PostMapping("/finish")
    public CompletableFuture<Result<Map<String, Object>>> finishInterview(@RequestBody Map<String, Object> request) {
        Long userId = currentUserId();
        if (userId == null) {
            return CompletableFuture.completedFuture(Result.unauthorized("请先登录"));
        }
        Long sessionId = parseLong(request.get("sessionId"));
        if (sessionId == null) {
            return CompletableFuture.completedFuture(Result.badRequest("会话ID不能为空"));
        }
        try {
            return CompletableFuture.supplyAsync(
                    () -> interviewAgentService.finishAgentInterview(sessionId, userId),
                    agentExecutor
            ).exceptionally(ex -> handleAsyncException("Agent结束面试", sessionId, ex));
        } catch (RejectedExecutionException ex) {
            return CompletableFuture.completedFuture(handleAsyncException("Agent结束面试", sessionId, ex));
        }
    }

    /**
     * 安全地将 Map 中的值解析为 Long，非法或缺失时返回 null。
     */
    private Long parseLong(Object value) {
        if (value == null) {
            return null;
        }
        try {
            return Long.parseLong(value.toString());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private <T> Result<T> handleAsyncException(String operation, Long sessionId, Throwable ex) {
        Throwable cause = ex instanceof CompletionException ? ex.getCause() : ex;
        if (isRejectedError(cause)) {
            log.warn("[{}] 线程池已满, sessionId={}", operation, sessionId);
            return Result.error("AI面试服务当前繁忙，请稍后重试");
        }
        if (isRedisError(cause)) {
            log.error("[{}] Redis连接异常, sessionId={}", operation, sessionId, cause);
            return Result.error("会话存储服务暂时不可用，请稍后重试");
        }
        if (isTimeoutError(cause)) {
            log.error("[{}] AI调用超时, sessionId={}", operation, sessionId, cause);
            return Result.error("AI响应超时，请稍后重试");
        }
        log.error("[{}] 未知异常, sessionId={}", operation, sessionId, cause);
        return Result.error("AI服务暂时不可用，请稍后重试");
    }

    private boolean isRejectedError(Throwable ex) {
        if (ex == null) return false;
        return ex instanceof RejectedExecutionException
                || (ex.getMessage() != null && ex.getMessage().contains("AI面试服务当前繁忙"));
    }

    private boolean isRedisError(Throwable ex) {
        if (ex == null) return false;
        return ex instanceof RedisConnectionFailureException
                || ex.getClass().getName().contains("Redis")
                || (ex.getMessage() != null && ex.getMessage().contains("Redis"));
    }

    private boolean isTimeoutError(Throwable ex) {
        if (ex == null) return false;
        return ex instanceof SocketTimeoutException
                || ex instanceof TimeoutException
                || (ex.getMessage() != null && ex.getMessage().toLowerCase().contains("timeout"));
    }
}
