package com.interview.coach.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.interview.coach.entity.*;
import com.interview.coach.mapper.*;
import com.interview.coach.service.*;
import com.interview.coach.util.SessionCache;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class InterviewServiceImpl extends ServiceImpl<InterviewSessionMapper, InterviewSession> implements InterviewService {

    private final AiService aiService;
    private final JobPositionService jobPositionService;
    private final InterviewRecordService interviewRecordService;
    private final ResumeService resumeService;

    @Override
    public InterviewSession startInterview(Long userId, Long positionId, Long resumeId, String difficulty) {
        JobPosition position = jobPositionService.getById(positionId);
        if (position == null) {
            throw new RuntimeException("岗位不存在");
        }

        InterviewSession session = new InterviewSession();
        session.setUserId(userId);
        session.setResumeId(resumeId);
        session.setPositionId(positionId);
        session.setPositionName(position.getName());
        session.setDifficulty(difficulty);
        session.setSessionStatus("IN_PROGRESS");
        session.setStartTime(LocalDateTime.now());
        save(session);

        String resumeContent = null;
        if (resumeId != null) {
            Resume resume = resumeService.getById(resumeId);
            if (resume != null) {
                resumeContent = resume.getParsedContent();
            }
        }

        String firstQuestion = aiService.generateInterviewQuestion(position.getName(), difficulty, resumeContent);
        SessionCache.set("interview:session:" + session.getId() + ":currentQuestion", firstQuestion);
        SessionCache.set("interview:session:" + session.getId() + ":questionCount", "1");

        return session;
    }

    @Override
    public String getNextQuestion(Long sessionId) {
        String key = "interview:session:" + sessionId + ":currentQuestion";
        String question = SessionCache.get(key);
        if (question != null) {
            return question;
        }
        InterviewSession session = getById(sessionId);
        if (!"IN_PROGRESS".equals(session.getSessionStatus())) {
            throw new RuntimeException("面试已结束");
        }
        JobPosition position = jobPositionService.getById(session.getPositionId());
        String resumeContent = null;
        if (session.getResumeId() != null) {
            Resume resume = resumeService.getById(session.getResumeId());
            if (resume != null) {
                resumeContent = resume.getParsedContent();
            }
        }
        question = aiService.generateInterviewQuestion(position.getName(), session.getDifficulty(), resumeContent);
        SessionCache.set(key, question);
        return question;
    }

    @Override
    public InterviewRecord submitAnswer(Long sessionId, String answer) {
        InterviewSession session = getById(sessionId);
        if (!"IN_PROGRESS".equals(session.getSessionStatus())) {
            throw new RuntimeException("面试已结束");
        }

        String questionKey = "interview:session:" + sessionId + ":currentQuestion";
        String question = SessionCache.get(questionKey);
        if (question == null) {
            throw new RuntimeException("没有待回答的问题");
        }

        String countKey = "interview:session:" + sessionId + ":questionCount";
        String countStr = SessionCache.get(countKey);
        int questionCount = countStr != null ? Integer.parseInt(countStr) : 1;

        String aiResult = aiService.evaluateAnswer(question, answer);
        Integer score = 80;
        String feedback = "回答不错";
        String referenceAnswer = "参考答案";

        try {
            JSONObject json = JSONUtil.parseObj(aiResult);
            score = json.getInt("score", 80);
            feedback = json.getStr("feedback", "评价内容");
            referenceAnswer = json.getStr("referenceAnswer", "参考答案");
        } catch (Exception e) {
            log.warn("AI评价结果JSON解析失败，使用默认值", e);
        }

        InterviewRecord record = new InterviewRecord();
        record.setSessionId(sessionId);
        record.setUserId(session.getUserId());
        record.setQuestionNumber(questionCount);
        record.setQuestion(question);
        record.setUserAnswer(answer);
        record.setAiFeedback(feedback);
        record.setScore(score);
        record.setReferenceAnswer(referenceAnswer);
        interviewRecordService.save(record);

        SessionCache.delete(questionKey);
        SessionCache.set(countKey, String.valueOf(questionCount + 1));

        return record;
    }

    @Override
    public InterviewSession finishInterview(Long sessionId) {
        InterviewSession session = getById(sessionId);
        if (!"IN_PROGRESS".equals(session.getSessionStatus())) {
            throw new RuntimeException("面试已结束");
        }

        List<InterviewRecord> records = getSessionRecords(sessionId);
        int totalScore = 0;
        int count = 0;
        for (InterviewRecord record : records) {
            if (record.getScore() != null) {
                totalScore += record.getScore();
                count++;
            }
        }
        int avgScore = count > 0 ? totalScore / count : 0;

        session.setSessionStatus("COMPLETED");
        session.setTotalScore(avgScore);
        session.setEndTime(LocalDateTime.now());
        session.setSummary("面试结束，共" + count + "道题，平均分" + avgScore + "分");
        session.setSuggestions("继续加油");
        updateById(session);

        SessionCache.delete("interview:session:" + sessionId + ":currentQuestion");
        SessionCache.delete("interview:session:" + sessionId + ":questionCount");

        return session;
    }

    @Override
    public List<InterviewSession> getUserSessions(Long userId) {
        LambdaQueryWrapper<InterviewSession> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(InterviewSession::getUserId, userId);
        wrapper.orderByDesc(InterviewSession::getCreateTime);
        return list(wrapper);
    }

    @Override
    public List<InterviewRecord> getSessionRecords(Long sessionId) {
        LambdaQueryWrapper<InterviewRecord> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(InterviewRecord::getSessionId, sessionId);
        wrapper.orderByAsc(InterviewRecord::getQuestionNumber);
        return interviewRecordService.list(wrapper);
    }

    @Override
    public void deleteSession(Long sessionId, Long userId) {
        InterviewSession session = getById(sessionId);
        if (session == null || !session.getUserId().equals(userId)) {
            throw new RuntimeException("无权删除该面试会话");
        }
        LambdaQueryWrapper<InterviewRecord> recordWrapper = new LambdaQueryWrapper<>();
        recordWrapper.eq(InterviewRecord::getSessionId, sessionId);
        interviewRecordService.remove(recordWrapper);
        removeById(sessionId);
    }
}
