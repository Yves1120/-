package com.interview.coach.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.interview.coach.entity.InterviewSession;
import com.interview.coach.entity.InterviewRecord;

import java.util.List;

public interface InterviewService extends IService<InterviewSession> {
    InterviewSession startInterview(Long userId, Long positionId, Long resumeId, String difficulty);
    String getNextQuestion(Long sessionId);
    InterviewRecord submitAnswer(Long sessionId, String answer);
    InterviewSession finishInterview(Long sessionId);
    List<InterviewSession> getUserSessions(Long userId);
    List<InterviewRecord> getSessionRecords(Long sessionId);
    void deleteSession(Long sessionId, Long userId);
}