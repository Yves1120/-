package com.interview.coach.agent;

import java.util.List;
import java.util.Map;

import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.interview.coach.common.Result;

@RestController
@RequestMapping("/api/agent/interview")
public class AgentInterviewController {

    private final InterviewAgentService interviewAgentService;

    public AgentInterviewController(InterviewAgentService interviewAgentService) {
        this.interviewAgentService = interviewAgentService;
    }

    @PostMapping("/start")
    public Result<Map<String, Object>> startInterview(@RequestBody Map<String, Object> request) {
        Long userId = (Long) SecurityContextHolder.getContext().getAuthentication().getPrincipal();
        Long positionId = Long.parseLong(request.get("positionId").toString());
        String positionName = (String) request.get("positionName");
        String difficulty = (String) request.get("difficulty");
        return interviewAgentService.startAgentInterview(userId, positionId, positionName, difficulty);
    }

    @PostMapping("/message")
    public Result<String> chat(@RequestBody Map<String, Object> request) {
        Long userId = (Long) SecurityContextHolder.getContext().getAuthentication().getPrincipal();
        Long sessionId = Long.parseLong(request.get("sessionId").toString());
        String message = (String) request.get("message");
        return interviewAgentService.chatInSession(sessionId, userId, message);
    }

    @PostMapping("/code")
    public Result<String> submitCode(@RequestBody Map<String, Object> request) {
        Long userId = (Long) SecurityContextHolder.getContext().getAuthentication().getPrincipal();
        Long sessionId = Long.parseLong(request.get("sessionId").toString());
        String code = (String) request.get("code");
        String language = (String) request.get("language");
        return interviewAgentService.submitCode(sessionId, userId, code, language);
    }

    @GetMapping("/history")
    public Result<List<Map<String, String>>> getHistory(@RequestParam Long sessionId) {
        Long userId = (Long) SecurityContextHolder.getContext().getAuthentication().getPrincipal();
        return interviewAgentService.getSessionHistory(sessionId, userId);
    }

    @PostMapping("/finish")
    public Result<Map<String, Object>> finishInterview(@RequestBody Map<String, Object> request) {
        Long userId = (Long) SecurityContextHolder.getContext().getAuthentication().getPrincipal();
        Long sessionId = Long.parseLong(request.get("sessionId").toString());
        return interviewAgentService.finishAgentInterview(sessionId, userId);
    }
}
