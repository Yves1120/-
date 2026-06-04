package com.interview.coach.agent;

import com.interview.coach.common.DifficultyLevel;
import dev.langchain4j.agent.tool.Tool;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

@Slf4j
@Component
public class DifficultyAdjustTool {

    private static final int MAX_SCORES_PER_SESSION = 50;

    @Value("${difficulty.threshold.hard:80}")
    private int hardThreshold;

    @Value("${difficulty.threshold.medium:50}")
    private int mediumThreshold;

    @Value("${difficulty.session-expire-minutes:30}")
    private long sessionExpireMinutes;

    private final ConcurrentHashMap<String, List<Double>> sessionScores = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Long> sessionTimestamps = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, String> sessionDifficulties = new ConcurrentHashMap<>();

    private List<Double> getOrCreateScoreList(String sessionId) {
        sessionTimestamps.put(sessionId, System.currentTimeMillis());
        return sessionScores.computeIfAbsent(sessionId, k -> Collections.synchronizedList(new ArrayList<>()));
    }

    private String calculateDifficulty(double average) {
        if (average > hardThreshold) {
            return "HARDER";
        } else if (average >= mediumThreshold) {
            return "MEDIUM";
        } else {
            return "EASIER";
        }
    }

    private String calculateGradualDifficulty(String currentDifficulty, double average) {
        DifficultyLevel current = DifficultyLevel.fromString(currentDifficulty);
        if (average > hardThreshold) {
            return switch (current) {
                case EASY -> DifficultyLevel.MEDIUM.getValue();
                case MEDIUM -> DifficultyLevel.HARD.getValue();
                default -> currentDifficulty;
            };
        } else if (average < mediumThreshold) {
            return switch (current) {
                case HARD -> DifficultyLevel.MEDIUM.getValue();
                case MEDIUM -> DifficultyLevel.EASY.getValue();
                default -> currentDifficulty;
            };
        }
        return currentDifficulty;
    }

    @Tool("根据当前答题得分动态调整面试难度，sessionId为会话ID，currentScore为当前得分0-100，questionNumber为当前题号")
    public String adjustDifficulty(String sessionId, double currentScore, int questionNumber) {
        List<Double> scores = getOrCreateScoreList(sessionId);
        if (scores.size() >= MAX_SCORES_PER_SESSION) {
            scores.subList(0, scores.size() / 2).clear();
        }
        scores.add(currentScore);
        double average = scores.stream().mapToDouble(Double::doubleValue).average().orElse(0.0);

        String currentDifficulty = sessionDifficulties.getOrDefault(sessionId, "MEDIUM");
        String gradualDifficulty = calculateGradualDifficulty(currentDifficulty, average);

        if (!currentDifficulty.equals(gradualDifficulty)) {
            sessionDifficulties.put(sessionId, gradualDifficulty);
        }

        String legacyResult = calculateDifficulty(average);
        return "建议调整难度为：" + gradualDifficulty +
                "（原始建议：" + legacyResult + "，已按渐进规则调整为：" + gradualDifficulty + "）" +
                "，当前平均得分：" + String.format("%.1f", average) +
                "，当前难度：" + currentDifficulty +
                "，调整后难度：" + gradualDifficulty;
    }

    public void setSessionDifficulty(String sessionId, String difficulty) {
        sessionDifficulties.put(sessionId, difficulty);
    }

    public String getSessionDifficulty(String sessionId) {
        return sessionDifficulties.getOrDefault(sessionId, "MEDIUM");
    }

    @Tool("获取用户在指定会话中的表现总结，包括平均得分、趋势和推荐难度，sessionId为会话ID")
    public String getPerformanceSummary(String sessionId) {
        sessionTimestamps.put(sessionId, System.currentTimeMillis());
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
        String recommendedDifficulty = calculateDifficulty(average);
        return "表现总结 - 平均得分：" + String.format("%.1f", average)
                + "，趋势：" + trend
                + "，推荐难度：" + recommendedDifficulty
                + "，答题数：" + scores.size();
    }

    @Tool("重置指定会话的表现数据，sessionId为会话ID")
    public String resetSession(String sessionId) {
        sessionScores.remove(sessionId);
        sessionTimestamps.remove(sessionId);
        sessionDifficulties.remove(sessionId);
        return "已重置会话表现数据，会话ID：" + sessionId;
    }

    @Scheduled(fixedRate = 300000)
    public void cleanExpiredSessions() {
        long now = System.currentTimeMillis();
        long expireMillis = TimeUnit.MINUTES.toMillis(sessionExpireMinutes);
        List<String> expiredKeys = new ArrayList<>();
        sessionTimestamps.forEach((key, timestamp) -> {
            if (now - timestamp > expireMillis) {
                expiredKeys.add(key);
            }
        });
        for (String key : expiredKeys) {
            sessionScores.remove(key);
            sessionTimestamps.remove(key);
            sessionDifficulties.remove(key);
        }
        if (!expiredKeys.isEmpty()) {
            log.info("清理过期会话表现数据，数量：{}", expiredKeys.size());
        }
    }
}
