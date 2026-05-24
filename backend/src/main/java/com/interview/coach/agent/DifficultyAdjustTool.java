package com.interview.coach.agent;

import dev.langchain4j.agent.tool.Tool;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class DifficultyAdjustTool {

    private static final int MAX_SCORES_PER_SESSION = 50;

    private final ConcurrentHashMap<String, List<Double>> sessionScores = new ConcurrentHashMap<>();

    private List<Double> getOrCreateScoreList(String sessionId) {
        return sessionScores.computeIfAbsent(sessionId, k -> Collections.synchronizedList(new ArrayList<>()));
    }

    @Tool("根据当前答题得分动态调整面试难度，sessionId为会话ID，currentScore为当前得分0-100，questionNumber为当前题号")
    public String adjustDifficulty(String sessionId, double currentScore, int questionNumber) {
        List<Double> scores = getOrCreateScoreList(sessionId);
        if (scores.size() >= MAX_SCORES_PER_SESSION) {
            scores.subList(0, scores.size() / 2).clear();
        }
        scores.add(currentScore);
        double average = scores.stream().mapToDouble(Double::doubleValue).average().orElse(0.0);
        String difficulty;
        if (average > 80) {
            difficulty = "HARDER";
        } else if (average >= 50) {
            difficulty = "MEDIUM";
        } else {
            difficulty = "EASIER";
        }
        return "建议调整难度为：" + difficulty + "，当前平均得分：" + String.format("%.1f", average);
    }

    @Tool("获取用户在指定会话中的表现总结，包括平均得分、趋势和推荐难度，sessionId为会话ID")
    public String getPerformanceSummary(String sessionId) {
        List<Double> scores = sessionScores.get(sessionId);
        if (scores == null || scores.isEmpty()) {
            return "暂无表现数据，会话ID：" + sessionId;
        }
        double average = scores.stream().mapToDouble(Double::doubleValue).average().orElse(0.0);
        String trend;
        if (scores.size() >= 3) {
            int mid = scores.size() / 2;
            double firstHalfAvg = new ArrayList<>(scores.subList(0, mid)).stream().mapToDouble(Double::doubleValue).average().orElse(0.0);
            double secondHalfAvg = new ArrayList<>(scores.subList(mid, scores.size())).stream().mapToDouble(Double::doubleValue).average().orElse(0.0);
            double diff = secondHalfAvg - firstHalfAvg;
            if (diff > 5) {
                trend = "improving";
            } else if (diff < -5) {
                trend = "declining";
            } else {
                trend = "stable";
            }
        } else {
            trend = "stable";
        }
        String recommendedDifficulty;
        if (average > 80) {
            recommendedDifficulty = "HARDER";
        } else if (average >= 50) {
            recommendedDifficulty = "MEDIUM";
        } else {
            recommendedDifficulty = "EASIER";
        }
        return "表现总结 - 平均得分：" + String.format("%.1f", average)
                + "，趋势：" + trend
                + "，推荐难度：" + recommendedDifficulty
                + "，答题数：" + scores.size();
    }

    @Tool("重置指定会话的表现数据，sessionId为会话ID")
    public String resetSession(String sessionId) {
        sessionScores.remove(sessionId);
        return "已重置会话表现数据，会话ID：" + sessionId;
    }
}
