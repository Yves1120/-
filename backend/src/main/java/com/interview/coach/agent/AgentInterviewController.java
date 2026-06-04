package com.interview.coach.agent;

import java.net.SocketTimeoutException;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeoutException;

import com.interview.coach.annotation.RateLimit;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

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

    @RateLimit(permits = 2.0, message = "AI面试请求太频繁，请稍后再试")
    @PostMapping("/start")
    public Result<Map<String, Object>> startInterview(@RequestBody Map<String, Object> request) {
        Long userId = (Long) SecurityContextHolder.getContext().getAuthentication().getPrincipal();
        if (request.get("positionId") == null) {
            return Result.error("岗位ID不能为空");
        }
        if (request.get("positionName") == null) {
            return Result.error("岗位名称不能为空");
        }
        Long positionId = Long.parseLong(request.get("positionId").toString());
        String positionName = (String) request.get("positionName");
        String difficulty = (String) request.getOrDefault("difficulty", "MEDIUM");
        Long resumeId = request.get("resumeId") != null ? Long.parseLong(request.get("resumeId").toString()) : null;
        return interviewAgentService.startAgentInterview(userId, positionId, positionName, difficulty, resumeId);
    }

    @RateLimit(permits = 3.0, message = "AI对话请求太频繁，请稍后再试")
    @PostMapping("/message")
    public CompletableFuture<Result<String>> chat(@RequestBody Map<String, Object> request) {
        Long userId = (Long) SecurityContextHolder.getContext().getAuthentication().getPrincipal();
        Long sessionId = Long.parseLong(request.get("sessionId").toString());
        String message = (String) request.get("message");
        return CompletableFuture.supplyAsync(
                () -> interviewAgentService.chatInSession(sessionId, userId, message),
                agentExecutor
        ).exceptionally(ex -> handleAsyncException("Agent对话", sessionId, ex));
    }

    @RateLimit(permits = 3.0, message = "代码提交太频繁，请稍后再试")
    @PostMapping("/code")
    public CompletableFuture<Result<String>> submitCode(@RequestBody Map<String, Object> request) {
        Long userId = (Long) SecurityContextHolder.getContext().getAuthentication().getPrincipal();
        Long sessionId = Long.parseLong(request.get("sessionId").toString());
        String code = (String) request.get("code");
        String language = (String) request.get("language");
        return CompletableFuture.supplyAsync(
                () -> interviewAgentService.submitCode(sessionId, userId, code, language),
                agentExecutor
        ).exceptionally(ex -> handleAsyncException("Agent代码提交", sessionId, ex));
    }

    @GetMapping("/history")
    public Result<Map<String, Object>> getHistory(@RequestParam Long sessionId) {
        Long userId = (Long) SecurityContextHolder.getContext().getAuthentication().getPrincipal();
        return interviewAgentService.getSessionHistory(sessionId, userId);
    }

    @RateLimit(permits = 2.0, message = "结束面试请求太频繁")
    @PostMapping("/finish")
    public CompletableFuture<Result<Map<String, Object>>> finishInterview(@RequestBody Map<String, Object> request) {
        Long userId = (Long) SecurityContextHolder.getContext().getAuthentication().getPrincipal();
        Long sessionId = Long.parseLong(request.get("sessionId").toString());
        return CompletableFuture.supplyAsync(
                () -> interviewAgentService.finishAgentInterview(sessionId, userId),
                agentExecutor
        ).exceptionally(ex -> handleAsyncException("Agent结束面试", sessionId, ex));
    }

    private <T> Result<T> handleAsyncException(String operation, Long sessionId, Throwable ex) {
        Throwable cause = ex instanceof CompletionException ? ex.getCause() : ex;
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
