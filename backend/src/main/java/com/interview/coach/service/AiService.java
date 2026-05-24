package com.interview.coach.service;

import org.springframework.stereotype.Service;

@Service
public interface AiService {

    String generateInterviewQuestion(String positionName, String difficulty, String resumeContent);

    String evaluateAnswer(String question, String userAnswer);

    String analyzeResume(String resumeContent);

    String generateInterviewSummary(String sessionId);
}