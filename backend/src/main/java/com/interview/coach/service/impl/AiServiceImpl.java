package com.interview.coach.service.impl;

import cn.hutool.http.HttpRequest;
import cn.hutool.http.HttpResponse;
import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.interview.coach.service.AiService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
@Slf4j
public class AiServiceImpl implements AiService {

    @Value("${ai.provider:dashscope}")
    private String provider;

    @Value("${ai.dashscope.api-key}")
    private String dashscopeApiKey;

    @Value("${ai.dashscope.model:qwen-plus}")
    private String dashscopeModel;

    @Value("${ai.deepseek.api-key}")
    private String deepseekApiKey;

    @Value("${ai.deepseek.model:deepseek-chat}")
    private String deepseekModel;

    @Value("${ai.deepseek.base-url:https://api.deepseek.com/v1}")
    private String deepseekBaseUrl;

    @Override
    public String generateInterviewQuestion(String positionName, String difficulty, String resumeContent) {
        String prompt = String.format(
            "你是一位专业的%s面试官。请根据以下信息生成一道面试题：\n" +
            "难度：%s\n" +
            "简历内容：\n" +
            "%s\n\n" +
            "请只输出面试题目，不要输出其他内容。你必须使用中文输出。",
            positionName, difficulty, resumeContent != null ? resumeContent : "无简历信息");
        return callAi(prompt);
    }

    @Override
    public String evaluateAnswer(String question, String userAnswer) {
        String prompt = String.format(
            "你是一位专业面试官，请对以下回答进行评价并给出反馈：\n" +
            "面试问题：%s\n" +
            "候选人回答：%s\n\n" +
            "请按以下JSON格式输出：\n" +
            "{\"score\": 0到100的整数评分, \"feedback\": \"具体的评价和改进建议\", \"referenceAnswer\": \"参考答案\"}\n" +
            "重要：feedback和referenceAnswer必须使用中文。",
            question, userAnswer);
        return callAi(prompt);
    }

    @Override
    public String analyzeResume(String resumeContent) {
        String prompt = String.format(
            "请分析以下简历并给出建议：\n" +
            "%s\n\n" +
            "请按以下JSON格式输出：\n" +
            "{\"score\": 0到100的整数评分, \"strengths\": [\"优点1\", \"优点2\"], \"weaknesses\": [\"不足1\", \"不足2\"], \"suggestions\": \"改进建议\"}\n" +
            "重要：所有内容必须使用中文。",
            resumeContent);
        return callAi(prompt);
    }

    @Override
    public String generateInterviewSummary(String sessionId) {
        String prompt =
            "请总结本次面试，包括以下内容：\n" +
            "1. 整体表现评价\n" +
            "2. 主要优势\n" +
            "3. 需要改进的方面\n" +
            "4. 后续学习建议\n" +
            "重要：总结必须使用中文。";
        return callAi(prompt);
    }

    private String callAi(String prompt) {
        if ("deepseek".equalsIgnoreCase(provider)) {
            return callDeepSeek(prompt);
        } else {
            return callDashScope(prompt);
        }
    }

    private String callDashScope(String prompt) {
        String url = "https://dashscope.aliyuncs.com/compatible-mode/v1/chat/completions";

        Map<String, Object> message = new HashMap<>();
        message.put("role", "user");
        message.put("content", prompt);

        List<Map<String, Object>> messages = new ArrayList<>();
        messages.add(message);

        Map<String, Object> body = new HashMap<>();
        body.put("model", dashscopeModel);
        body.put("messages", messages);

        try (HttpResponse response = HttpRequest.post(url)
                .header("Authorization", "Bearer " + dashscopeApiKey)
                .header("Content-Type", "application/json")
                .body(JSONUtil.toJsonStr(body))
                .timeout(60000)
                .execute()) {
            if (response.getStatus() != 200) {
                return "AI调用失败，HTTP状态码：" + response.getStatus();
            }
            JSONObject json = JSONUtil.parseObj(response.body());
            JSONArray choices = json.getJSONArray("choices");
            if (choices != null && choices.size() > 0) {
                JSONObject choice = choices.getJSONObject(0);
                JSONObject messageObj = choice.getJSONObject("message");
                return messageObj.getStr("content");
            }
        } catch (Exception e) {
            log.error("DashScope AI调用失败", e);
        }
        return "AI调用失败，请检查配置";
    }

    private String callDeepSeek(String prompt) {
        String url = deepseekBaseUrl + "/chat/completions";

        Map<String, Object> message = new HashMap<>();
        message.put("role", "user");
        message.put("content", prompt);

        List<Map<String, Object>> messages = new ArrayList<>();
        messages.add(message);

        Map<String, Object> body = new HashMap<>();
        body.put("model", deepseekModel);
        body.put("messages", messages);

        try (HttpResponse response = HttpRequest.post(url)
                .header("Authorization", "Bearer " + deepseekApiKey)
                .header("Content-Type", "application/json")
                .body(JSONUtil.toJsonStr(body))
                .timeout(60000)
                .execute()) {
            if (response.getStatus() != 200) {
                return "AI调用失败，HTTP状态码：" + response.getStatus();
            }
            JSONObject json = JSONUtil.parseObj(response.body());
            JSONArray choices = json.getJSONArray("choices");
            if (choices != null && choices.size() > 0) {
                JSONObject choice = choices.getJSONObject(0);
                JSONObject messageObj = choice.getJSONObject("message");
                return messageObj.getStr("content");
            }
        } catch (Exception e) {
            log.error("DeepSeek AI调用失败", e);
        }
        return "AI调用失败，请检查配置";
    }
}
