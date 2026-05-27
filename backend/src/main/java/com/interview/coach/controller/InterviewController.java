package com.interview.coach.controller;

import com.interview.coach.annotation.RateLimit;
import com.interview.coach.common.Result;
import com.interview.coach.entity.InterviewRecord;
import com.interview.coach.entity.InterviewSession;
import com.interview.coach.service.InterviewService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/interview")
@RequiredArgsConstructor
@CrossOrigin
public class InterviewController {

    private final InterviewService interviewService;

    @RateLimit(permits = 2.0, message = "开始面试请求太频繁，请稍后再试")
    @PostMapping("/start")
    public Result<InterviewSession> startInterview(Authentication authentication, @RequestBody Map<String, Object> params) {
        try {
            Long userId = (Long) authentication.getPrincipal();
            Long positionId = Long.valueOf(params.get("positionId").toString());
            Long resumeId = params.get("resumeId") != null ? Long.valueOf(params.get("resumeId").toString()) : null;
            String difficulty = (String) params.getOrDefault("difficulty", "MEDIUM");
            InterviewSession session = interviewService.startInterview(userId, positionId, resumeId, difficulty);
            return Result.success(session);
        } catch (Exception e) {
            return Result.error(e.getMessage());
        }
    }

    @GetMapping("/session/{id}/question")
    public Result<String> getNextQuestion(Authentication authentication, @PathVariable Long id) {
        try {
            Long userId = (Long) authentication.getPrincipal();
            InterviewSession session = interviewService.getById(id);
            if (session == null || !session.getUserId().equals(userId)) {
                return Result.error("无权访问该面试会话");
            }
            String question = interviewService.getNextQuestion(id);
            return Result.success(question);
        } catch (Exception e) {
            return Result.error(e.getMessage());
        }
    }

    @RateLimit(permits = 5.0, message = "答题请求太频繁，请稍后再试")
    @PostMapping("/session/{id}/answer")
    public Result<InterviewRecord> submitAnswer(Authentication authentication, @PathVariable Long id, @RequestBody Map<String, String> params) {
        try {
            Long userId = (Long) authentication.getPrincipal();
            InterviewSession session = interviewService.getById(id);
            if (session == null || !session.getUserId().equals(userId)) {
                return Result.error("无权操作该面试会话");
            }
            String answer = params.get("answer");
            InterviewRecord record = interviewService.submitAnswer(id, answer);
            return Result.success(record);
        } catch (Exception e) {
            return Result.error(e.getMessage());
        }
    }

    @PostMapping("/session/{id}/finish")
    public Result<InterviewSession> finishInterview(Authentication authentication, @PathVariable Long id) {
        try {
            Long userId = (Long) authentication.getPrincipal();
            InterviewSession session = interviewService.getById(id);
            if (session == null || !session.getUserId().equals(userId)) {
                return Result.error("无权操作该面试会话");
            }
            InterviewSession result = interviewService.finishInterview(id);
            return Result.success(result);
        } catch (Exception e) {
            return Result.error(e.getMessage());
        }
    }

    @GetMapping("/sessions")
    public Result<List<InterviewSession>> getUserSessions(Authentication authentication) {
        Long userId = (Long) authentication.getPrincipal();
        return Result.success(interviewService.getUserSessions(userId));
    }

    @GetMapping("/session/{id}")
    public Result<InterviewSession> getSession(Authentication authentication, @PathVariable Long id) {
        Long userId = (Long) authentication.getPrincipal();
        InterviewSession session = interviewService.getById(id);
        if (session == null || !session.getUserId().equals(userId)) {
            return Result.error("无权查看该面试会话");
        }
        return Result.success(session);
    }

    @GetMapping("/session/{id}/records")
    public Result<List<InterviewRecord>> getSessionRecords(Authentication authentication, @PathVariable Long id) {
        Long userId = (Long) authentication.getPrincipal();
        InterviewSession session = interviewService.getById(id);
        if (session == null || !session.getUserId().equals(userId)) {
            return Result.error("无权查看该面试记录");
        }
        return Result.success(interviewService.getSessionRecords(id));
    }

    @DeleteMapping("/session/{id}")
    public Result<Void> deleteSession(Authentication authentication, @PathVariable Long id) {
        try {
            Long userId = (Long) authentication.getPrincipal();
            interviewService.deleteSession(id, userId);
            return Result.success(null);
        } catch (Exception e) {
            return Result.error(e.getMessage());
        }
    }
}