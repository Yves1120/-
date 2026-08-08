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
public class InterviewController {

    private final InterviewService interviewService;

    @RateLimit(permits = 2.0, message = "开始面试请求太频繁，请稍后再试")
    @PostMapping("/start")
    public Result<InterviewSession> startInterview(Authentication authentication, @RequestBody Map<String, Object> params) {
        Long userId = (Long) authentication.getPrincipal();
        Object posIdObj = params.get("positionId");
        if (posIdObj == null) {
            return Result.error("岗位ID不能为空");
        }
        Long positionId = Long.valueOf(posIdObj.toString());
        Long resumeId = params.get("resumeId") != null ? Long.valueOf(params.get("resumeId").toString()) : null;
        String difficulty = (String) params.getOrDefault("difficulty", "MEDIUM");
        InterviewSession session = interviewService.startInterview(userId, positionId, resumeId, difficulty);
        return Result.success(session);
    }

    @GetMapping("/session/{id}/question")
    public Result<String> getNextQuestion(Authentication authentication, @PathVariable Long id) {
        Long userId = (Long) authentication.getPrincipal();
        InterviewSession session = interviewService.getById(id);
        if (session == null || !session.getUserId().equals(userId)) {
            return Result.error("无权访问该面试会话");
        }
        String question = interviewService.getNextQuestion(id);
        return Result.success(question);
    }

    @RateLimit(permits = 5.0, message = "答题请求太频繁，请稍后再试")
    @PostMapping("/session/{id}/answer")
    public Result<InterviewRecord> submitAnswer(Authentication authentication, @PathVariable Long id, @RequestBody Map<String, String> params) {
        Long userId = (Long) authentication.getPrincipal();
        InterviewSession session = interviewService.getById(id);
        if (session == null || !session.getUserId().equals(userId)) {
            return Result.error("无权操作该面试会话");
        }
        String answer = params.get("answer");
        InterviewRecord record = interviewService.submitAnswer(id, answer);
        return Result.success(record);
    }

    @PostMapping("/session/{id}/finish")
    public Result<InterviewSession> finishInterview(Authentication authentication, @PathVariable Long id) {
        Long userId = (Long) authentication.getPrincipal();
        InterviewSession session = interviewService.getById(id);
        if (session == null || !session.getUserId().equals(userId)) {
            return Result.error("无权操作该面试会话");
        }
        InterviewSession result = interviewService.finishInterview(id);
        return Result.success(result);
    }

    @GetMapping("/sessions")
    public Result<Map<String, Object>> getUserSessions(Authentication authentication,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size) {
        Long userId = (Long) authentication.getPrincipal();
        return Result.success(interviewService.getUserSessions(userId, page, size));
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

    @RateLimit(permits = 3.0, message = "删除请求太频繁，请稍后再试")
    @DeleteMapping("/session/{id}")
    public Result<Void> deleteSession(Authentication authentication, @PathVariable Long id) {
        Long userId = (Long) authentication.getPrincipal();
        interviewService.deleteSession(id, userId);
        return Result.success(null);
    }

    @GetMapping("/study-days")
    public Result<Integer> getStudyDays(Authentication authentication) {
        Long userId = (Long) authentication.getPrincipal();
        return Result.success(interviewService.getStudyDays(userId));
    }

    @GetMapping("/session/{id}/verify")
    public Result<Map<String, Object>> verifySession(Authentication authentication, @PathVariable Long id) {
        Long userId = (Long) authentication.getPrincipal();
        InterviewSession session = interviewService.getById(id);
        if (session == null || !session.getUserId().equals(userId)) {
            return Result.error("无权查看该面试会话");
        }
        return Result.success(interviewService.verifySessionSignature(id));
    }

    @GetMapping("/record/{id}/verify")
    public Result<Map<String, Object>> verifyRecord(Authentication authentication, @PathVariable Long id) {
        Long userId = (Long) authentication.getPrincipal();
        return Result.success(interviewService.verifyRecordSignature(id, userId));
    }
}