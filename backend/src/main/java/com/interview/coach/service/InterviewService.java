package com.interview.coach.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.interview.coach.entity.InterviewSession;
import com.interview.coach.entity.InterviewRecord;

import java.util.List;
import java.util.Map;

public interface InterviewService extends IService<InterviewSession> {
    InterviewSession startInterview(Long userId, Long positionId, Long resumeId, String difficulty);
    String getNextQuestion(Long sessionId);
    InterviewRecord submitAnswer(Long sessionId, String answer);
    InterviewSession finishInterview(Long sessionId);
    Map<String, Object> getUserSessions(Long userId, int page, int size);
    List<InterviewSession> getUserSessions(Long userId);
    List<InterviewRecord> getSessionRecords(Long sessionId);
    void deleteSession(Long sessionId, Long userId);

    int getStudyDays(Long userId);

    Map<String, Object> verifySessionSignature(Long sessionId);
    Map<String, Object> verifyRecordSignature(Long recordId, Long userId);
}