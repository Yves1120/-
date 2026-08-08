package com.interview.coach.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.interview.coach.common.BusinessException;
import com.interview.coach.common.DifficultyLevel;
import com.interview.coach.common.SessionStatus;
import com.interview.coach.entity.*;
import com.interview.coach.mapper.*;
import com.interview.coach.service.*;
import com.interview.coach.util.DataSignatureUtil;
import com.interview.coach.util.SessionCache;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
@Slf4j
public class InterviewServiceImpl extends ServiceImpl<InterviewSessionMapper, InterviewSession> implements InterviewService {

    private static final int SCORE_THRESHOLD_HIGH = 80;
    private static final int SCORE_THRESHOLD_LOW = 30;

    private final AiService aiService;
    private final JobPositionService jobPositionService;
    private final InterviewRecordService interviewRecordService;
    private final ResumeService resumeService;
    private final DataSignatureUtil dataSignatureUtil;

    @Override
    public InterviewSession startInterview(Long userId, Long positionId, Long resumeId, String difficulty) {
        JobPosition position = jobPositionService.getById(positionId);
        if (position == null) {
            throw new BusinessException("岗位不存在");
        }

        InterviewSession session = new InterviewSession();
        session.setUserId(userId);
        session.setResumeId(resumeId);
        session.setPositionId(positionId);
        session.setPositionName(position.getName());
        session.setDifficulty(difficulty);
        session.setSessionStatus(SessionStatus.IN_PROGRESS.getValue());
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
        SessionCache.setCurrentQuestion(session.getId(), firstQuestion);
        SessionCache.setQuestionCount(session.getId(), 1);

        return session;
    }

    @Override
    public String getNextQuestion(Long sessionId) {
        String question = SessionCache.getCurrentQuestion(sessionId);
        if (question != null) {
            return question;
        }
        InterviewSession session = getById(sessionId);
        if (session == null) {
            throw new BusinessException("面试会话不存在");
        }
        if (!SessionStatus.IN_PROGRESS.getValue().equals(session.getSessionStatus())) {
            throw new BusinessException("面试已结束");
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
        SessionCache.setCurrentQuestion(sessionId, question);
        return question;
    }

    @Override
    @Transactional
    public InterviewRecord submitAnswer(Long sessionId, String answer) {
        InterviewSession session = getById(sessionId);
        if (session == null || !SessionStatus.IN_PROGRESS.getValue().equals(session.getSessionStatus())) {
            throw new BusinessException("面试已结束");
        }

        String question = SessionCache.getCurrentQuestion(sessionId);
        if (question == null) {
            throw new BusinessException("没有待回答的问题");
        }

        int questionCount = SessionCache.getQuestionCount(sessionId);

        String aiResult = aiService.evaluateAnswer(question, answer);
        Integer score = null;
        String feedback = "AI评价结果解析失败";
        String referenceAnswer = "";
        String answerType = "ANSWER";

        try {
            JSONObject json = JSONUtil.parseObj(aiResult);
            score = json.getInt("score", 0);
            feedback = json.getStr("feedback", "评价内容");
            referenceAnswer = json.getStr("referenceAnswer", "");
            answerType = json.getStr("answerType", "ANSWER");
        } catch (Exception e) {
            log.warn("AI评价结果JSON解析失败，原始返回：{}", aiResult, e);
        }

        if ("QUESTION".equals(answerType)) {
            score = null;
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
        dataSignatureUtil.signRecord(record);
        interviewRecordService.save(record);

        if (!"QUESTION".equals(answerType)) {
            String currentDifficulty = session.getDifficulty();
            String newDifficulty = calculateGradualDifficulty(currentDifficulty, score, answerType);
            if (!currentDifficulty.equals(newDifficulty)) {
                session.setDifficulty(newDifficulty);
                updateById(session);
            }
            SessionCache.deleteCurrentQuestion(sessionId);
            SessionCache.setQuestionCount(sessionId, questionCount + 1);
        }

        return record;
    }

    private String calculateGradualDifficulty(String currentDifficulty, Integer score, String answerType) {
        DifficultyLevel current = DifficultyLevel.fromString(currentDifficulty);

        if ("SKIP".equals(answerType)) {
            return switch (current) {
                case HARD -> DifficultyLevel.MEDIUM.getValue();
                case MEDIUM -> DifficultyLevel.EASY.getValue();
                default -> currentDifficulty;
            };
        }

        if (score == null) return currentDifficulty;

        if (score >= SCORE_THRESHOLD_HIGH) {
            return switch (current) {
                case EASY -> DifficultyLevel.MEDIUM.getValue();
                case MEDIUM -> DifficultyLevel.HARD.getValue();
                default -> currentDifficulty;
            };
        } else if (score < SCORE_THRESHOLD_LOW) {
            return switch (current) {
                case HARD -> DifficultyLevel.MEDIUM.getValue();
                case MEDIUM -> DifficultyLevel.EASY.getValue();
                default -> currentDifficulty;
            };
        }

        return currentDifficulty;
    }

    @Override
    @Transactional
    public InterviewSession finishInterview(Long sessionId) {
        InterviewSession session = getById(sessionId);
        if (session == null || !SessionStatus.IN_PROGRESS.getValue().equals(session.getSessionStatus())) {
            throw new BusinessException("面试已结束");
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

        session.setSessionStatus(SessionStatus.COMPLETED.getValue());
        session.setTotalScore(avgScore);
        session.setEndTime(LocalDateTime.now());
        session.setSummary("面试结束，共" + count + "道题，平均分" + avgScore + "分");
        session.setSuggestions("继续加油");
        dataSignatureUtil.signSession(session);
        updateById(session);

        SessionCache.deleteCurrentQuestion(sessionId);
        SessionCache.deleteQuestionCount(sessionId);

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
    public Map<String, Object> getUserSessions(Long userId, int page, int size) {
        LambdaQueryWrapper<InterviewSession> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(InterviewSession::getUserId, userId);
        wrapper.orderByDesc(InterviewSession::getCreateTime);
        IPage<InterviewSession> result = page(new Page<>(page, size), wrapper);
        Map<String, Object> data = new HashMap<>();
        data.put("records", result.getRecords());
        data.put("total", result.getTotal());
        data.put("current", result.getCurrent());
        data.put("size", result.getSize());
        return data;
    }

    @Override
    public List<InterviewRecord> getSessionRecords(Long sessionId) {
        LambdaQueryWrapper<InterviewRecord> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(InterviewRecord::getSessionId, sessionId);
        wrapper.orderByAsc(InterviewRecord::getQuestionNumber);
        return interviewRecordService.list(wrapper);
    }

    @Override
    @Transactional
    public void deleteSession(Long sessionId, Long userId) {
        InterviewSession session = getById(sessionId);
        if (session == null || !session.getUserId().equals(userId)) {
            throw new BusinessException("无权删除该面试会话");
        }
        LambdaQueryWrapper<InterviewRecord> recordWrapper = new LambdaQueryWrapper<>();
        recordWrapper.eq(InterviewRecord::getSessionId, sessionId);
        interviewRecordService.remove(recordWrapper);
        removeById(sessionId);
    }

    @Override
    public int getStudyDays(Long userId) {
        LambdaQueryWrapper<InterviewSession> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(InterviewSession::getUserId, userId)
               .select(InterviewSession::getCreateTime);
        List<InterviewSession> sessions = list(wrapper);
        long distinctDays = sessions.stream()
                .filter(s -> s.getCreateTime() != null)
                .map(s -> s.getCreateTime().toLocalDate())
                .distinct()
                .count();
        return (int) distinctDays;
    }

    @Override
    public Map<String, Object> verifySessionSignature(Long sessionId) {
        InterviewSession session = getById(sessionId);
        return dataSignatureUtil.verifySession(session);
    }

    @Override
    public Map<String, Object> verifyRecordSignature(Long recordId, Long userId) {
        InterviewRecord record = interviewRecordService.getById(recordId);
        if (record == null) {
            return dataSignatureUtil.verifyRecord(null);
        }
        // 通过 record 反查所属 session，校验当前用户是否有权访问该记录
        InterviewSession session = getById(record.getSessionId());
        if (session == null || !session.getUserId().equals(userId)) {
            throw new BusinessException("无权查看该面试记录");
        }
        return dataSignatureUtil.verifyRecord(record);
    }
}