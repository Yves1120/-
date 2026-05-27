package com.interview.coach.agent;

import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.interview.coach.common.Result;
import com.interview.coach.entity.InterviewRecord;
import com.interview.coach.entity.InterviewSession;
import com.interview.coach.mapper.InterviewRecordMapper;
import com.interview.coach.mapper.InterviewSessionMapper;
import com.interview.coach.service.ConversationSummarizer;
import dev.langchain4j.agent.tool.ToolExecutionRequest;
import dev.langchain4j.agent.tool.ToolSpecification;
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.SystemMessage;
import dev.langchain4j.data.message.ToolExecutionResultMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.memory.ChatMemory;
import dev.langchain4j.memory.chat.MessageWindowChatMemory;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.request.json.JsonObjectSchema;
import dev.langchain4j.model.openai.OpenAiChatModel;
import dev.langchain4j.model.chat.response.ChatResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
public class InterviewAgentService {

    private final OpenAiChatModel openAiChatModel;
    private final KnowledgeSearchTool knowledgeSearchTool;
    private final DifficultyAdjustTool difficultyAdjustTool;
    private final CodeExecutionTool codeExecutionTool;
    private final ConversationSummarizer conversationSummarizer;
    private final InterviewSessionMapper sessionMapper;
    private final InterviewRecordMapper recordMapper;

    private final ConcurrentHashMap<String, ChatMemory> sessionMemories = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Long> sessionTimestamps = new ConcurrentHashMap<>();

    private static final int MAX_MEMORY_MESSAGES = 20;
    private static final int MAX_TOOL_ITERATIONS = 20;
    private static final int MAX_SAME_TOOL_CALLS = 3;
    private static final long SESSION_EXPIRE_MINUTES = 30;

    @Scheduled(fixedRate = 60000)
    public void cleanExpiredSessions() {
        long now = System.currentTimeMillis();
        long expireMillis = TimeUnit.MINUTES.toMillis(SESSION_EXPIRE_MINUTES);
        List<String> expiredKeys = new ArrayList<>();
        sessionTimestamps.forEach((key, timestamp) -> {
            if (now - timestamp > expireMillis) {
                expiredKeys.add(key);
            }
        });
        for (String key : expiredKeys) {
            sessionMemories.remove(key);
            sessionTimestamps.remove(key);
        }
    }

    private static final String SYSTEM_PROMPT_TEMPLATE =
            "你是一位专业的AI面试官，正在对候选人进行%s岗位的面试。当前难度：%s。" +
            "你可以使用以下工具来辅助面试：1.搜索知识库获取面试题 2.根据候选人表现调整难度 3.验证候选人提交的代码。" +
            "工具使用规则：每次只需调用1-2个工具即可，搜索知识库时使用最相关的关键词，避免重复搜索相同内容。" +
            "如果工具返回了结果，请直接基于结果生成回答，不要再次调用工具。" +
            "请先从知识库中搜索一道适合的面试题开始。" +
            "重要：你必须始终使用中文进行提问、评价、反馈和总结，所有回答必须使用中文。";

    private List<ToolSpecification> buildToolSpecifications() {
        return List.of(
                ToolSpecification.builder()
                        .name("searchKnowledge")
                        .description("搜索面试知识库，获取面试题和答案")
                        .parameters(JsonObjectSchema.builder()
                                .addStringProperty("position", "岗位名称")
                                .addStringProperty("topic", "面试主题关键词")
                                .build())
                        .build(),
                ToolSpecification.builder()
                        .name("adjustDifficulty")
                        .description("根据当前答题得分动态调整面试难度")
                        .parameters(JsonObjectSchema.builder()
                                .addStringProperty("sessionId", "会话ID")
                                .addNumberProperty("currentScore", "当前得分0-100")
                                .addIntegerProperty("questionNumber", "当前题号")
                                .build())
                        .build(),
                ToolSpecification.builder()
                        .name("getPerformanceSummary")
                        .description("获取用户在指定会话中的表现总结")
                        .parameters(JsonObjectSchema.builder()
                                .addStringProperty("sessionId", "会话ID")
                                .build())
                        .build(),
                ToolSpecification.builder()
                        .name("verifyCode")
                        .description("验证代码执行结果是否与预期输出匹配")
                        .parameters(JsonObjectSchema.builder()
                                .addStringProperty("code", "要执行的代码")
                                .addStringProperty("language", "编程语言")
                                .addStringProperty("expectedOutput", "预期输出")
                                .build())
                        .build(),
                ToolSpecification.builder()
                        .name("analyzeCode")
                        .description("分析代码质量，包括语法正确性、常见模式、潜在问题和复杂度提示")
                        .parameters(JsonObjectSchema.builder()
                                .addStringProperty("code", "要分析的代码")
                                .addStringProperty("language", "编程语言")
                                .build())
                        .build()
        );
    }

    private String executeTool(ToolExecutionRequest request) {
        String toolName = request.name();
        String args = request.arguments();
        JSONObject jsonArgs = JSONUtil.parseObj(args);

        switch (toolName) {
            case "searchKnowledge":
                return knowledgeSearchTool.searchKnowledge(
                        jsonArgs.getStr("position"),
                        jsonArgs.getStr("topic")
                );
            case "adjustDifficulty":
                return difficultyAdjustTool.adjustDifficulty(
                        jsonArgs.getStr("sessionId"),
                        jsonArgs.getDouble("currentScore") != null ? jsonArgs.getDouble("currentScore") : 0.0,
                        jsonArgs.getInt("questionNumber") != null ? jsonArgs.getInt("questionNumber") : 1
                );
            case "getPerformanceSummary":
                return difficultyAdjustTool.getPerformanceSummary(
                        jsonArgs.getStr("sessionId")
                );
            case "verifyCode":
                return codeExecutionTool.verifyCode(
                        jsonArgs.getStr("code"),
                        jsonArgs.getStr("language"),
                        jsonArgs.getStr("expectedOutput")
                );
            case "analyzeCode":
                return codeExecutionTool.analyzeCode(
                        jsonArgs.getStr("code"),
                        jsonArgs.getStr("language")
                );
            default:
                return "未知工具：" + toolName;
        }
    }

    private String callWithTools(ChatMemory memory) {
        List<ToolSpecification> toolSpecs = buildToolSpecifications();
        Map<String, Integer> toolCallCount = new HashMap<>();

        for (int i = 0; i < MAX_TOOL_ITERATIONS; i++) {
            List<ChatMessage> allMessages = new ArrayList<>(memory.messages());
            ChatRequest chatRequest = ChatRequest.builder()
                    .messages(allMessages)
                    .toolSpecifications(toolSpecs)
                    .build();

            ChatResponse response = openAiChatModel.chat(chatRequest);
            AiMessage aiMessage = response.aiMessage();

            if (!aiMessage.hasToolExecutionRequests()) {
                memory.add(aiMessage);
                return aiMessage.text();
            }

            memory.add(aiMessage);

            for (ToolExecutionRequest toolRequest : aiMessage.toolExecutionRequests()) {
                String toolKey = toolRequest.name() + ":" + toolRequest.arguments();
                int count = toolCallCount.getOrDefault(toolKey, 0) + 1;
                toolCallCount.put(toolKey, count);

                if (count > MAX_SAME_TOOL_CALLS) {
                    memory.add(UserMessage.from("你已经多次调用了相同的工具，请直接根据已有信息给出回答，不要再调用工具。"));
                    continue;
                }

                String result = executeTool(toolRequest);
                ToolExecutionResultMessage resultMessage = ToolExecutionResultMessage.from(toolRequest, result);
                memory.add(resultMessage);
            }

            boolean allExceeded = toolCallCount.values().stream().allMatch(c -> c > MAX_SAME_TOOL_CALLS);
            if (allExceeded) {
                break;
            }
        }

        return forceGenerateAnswer(memory);
    }

    private String forceGenerateAnswer(ChatMemory memory) {
        List<ChatMessage> allMessages = new ArrayList<>(memory.messages());
        allMessages.add(UserMessage.from("请根据以上信息，直接给出你的回答。不要再调用任何工具。"));

        ChatRequest chatRequest = ChatRequest.builder()
                .messages(allMessages)
                .toolSpecifications(List.of())
                .build();

        ChatResponse response = openAiChatModel.chat(chatRequest);
        AiMessage aiMessage = response.aiMessage();
        memory.add(aiMessage);
        return aiMessage.text();
    }

    public Result<Map<String, Object>> startAgentInterview(Long userId, Long positionId, String positionName, String difficulty) {
        InterviewSession session = new InterviewSession();
        session.setUserId(userId);
        session.setPositionId(positionId);
        session.setPositionName(positionName);
        session.setDifficulty(difficulty);
        session.setSessionStatus("IN_PROGRESS");
        session.setStartTime(LocalDateTime.now());
        sessionMapper.insert(session);

        String sessionKey = session.getId().toString();
        ChatMemory memory = MessageWindowChatMemory.builder()
                .maxMessages(MAX_MEMORY_MESSAGES)
                .build();
        sessionMemories.put(sessionKey, memory);
        sessionTimestamps.put(sessionKey, System.currentTimeMillis());

        String systemPrompt = String.format(SYSTEM_PROMPT_TEMPLATE, positionName, difficulty);
        memory.add(SystemMessage.from(systemPrompt));

        String firstQuestion = callWithTools(memory);

        Map<String, Object> result = new HashMap<>();
        result.put("session", session);
        result.put("firstQuestion", firstQuestion);
        return Result.success(result);
    }

    public Result<String> chatInSession(Long sessionId, Long userId, String userMessage) {
        String sessionKey = String.valueOf(sessionId);
        ChatMemory memory = sessionMemories.get(sessionKey);
        if (memory == null) {
            return Result.error("会话不存在或已结束");
        }

        InterviewSession session = sessionMapper.selectById(sessionId);
        if (session == null || !"IN_PROGRESS".equals(session.getSessionStatus())) {
            return Result.error("面试会话不存在或已结束");
        }

        memory.add(UserMessage.from(userMessage));

        String aiResponse = callWithTools(memory);

        conversationSummarizer.addMessage(sessionKey, "user", userMessage);
        conversationSummarizer.addMessage(sessionKey, "assistant", aiResponse);

        LambdaQueryWrapper<InterviewRecord> countWrapper = new LambdaQueryWrapper<>();
        countWrapper.eq(InterviewRecord::getSessionId, sessionId);
        Long questionCount = recordMapper.selectCount(countWrapper);

        InterviewRecord record = new InterviewRecord();
        record.setSessionId(sessionId);
        record.setUserId(userId);
        record.setQuestionNumber(questionCount.intValue() + 1);
        record.setQuestion("Agent面试问答");
        record.setUserAnswer(userMessage);
        record.setAiFeedback(aiResponse);
        recordMapper.insert(record);

        return Result.success(aiResponse);
    }

    public Result<String> submitCode(Long sessionId, Long userId, String code, String language) {
        String sessionKey = String.valueOf(sessionId);
        ChatMemory memory = sessionMemories.get(sessionKey);
        if (memory == null) {
            return Result.error("会话不存在或已结束");
        }

        InterviewSession session = sessionMapper.selectById(sessionId);
        if (session == null || !"IN_PROGRESS".equals(session.getSessionStatus())) {
            return Result.error("面试会话不存在或已结束");
        }

        String codeMessage = String.format(
                "候选人提交了以下%s代码，请验证并给出反馈：\n```%s\n%s\n```",
                language, language, code
        );
        memory.add(UserMessage.from(codeMessage));

        String aiResponse = callWithTools(memory);

        LambdaQueryWrapper<InterviewRecord> countWrapper = new LambdaQueryWrapper<>();
        countWrapper.eq(InterviewRecord::getSessionId, sessionId);
        Long questionCount = recordMapper.selectCount(countWrapper);

        InterviewRecord record = new InterviewRecord();
        record.setSessionId(sessionId);
        record.setUserId(userId);
        record.setQuestionNumber(questionCount.intValue() + 1);
        record.setQuestion(language + "代码提交");
        record.setUserAnswer(code);
        record.setAiFeedback(aiResponse);
        recordMapper.insert(record);

        return Result.success(aiResponse);
    }

    public Result<Map<String, Object>> finishAgentInterview(Long sessionId, Long userId) {
        String sessionKey = String.valueOf(sessionId);
        ChatMemory memory = sessionMemories.get(sessionKey);
        if (memory == null) {
            return Result.error("会话不存在或已结束");
        }

        InterviewSession session = sessionMapper.selectById(sessionId);
        if (session == null) {
            return Result.error("面试会话不存在");
        }
        if (!session.getUserId().equals(userId)) {
            return Result.error("无权操作该面试会话");
        }

        String performanceSummary = difficultyAdjustTool.getPerformanceSummary(sessionKey);
        String conversationSummary = conversationSummarizer.getLastSummary(sessionKey);

        String summaryPrompt = String.format(
                "面试即将结束。以下是候选人的表现总结数据：%s\n" +
                "对话摘要：%s\n" +
                "请根据以上数据，生成一份完整的中文面试总结，包括：" +
                "1.整体表现评价 2.主要优势 3.需要改进的方面 4.后续学习建议 5.综合评分(0-100)。" +
                "重要：总结必须使用中文，包括参考答案和所有建议都必须使用中文。",
                performanceSummary, conversationSummary
        );
        memory.add(UserMessage.from(summaryPrompt));

        String summary = callWithTools(memory);

        int totalScore = extractScore(summary);

        session.setSessionStatus("COMPLETED");
        session.setEndTime(LocalDateTime.now());
        session.setTotalScore(totalScore);
        session.setSummary(summary);
        session.setSuggestions(extractSuggestions(summary));
        sessionMapper.updateById(session);

        sessionMemories.remove(sessionKey);
        sessionTimestamps.remove(sessionKey);
        difficultyAdjustTool.resetSession(sessionKey);
        conversationSummarizer.clearSession(sessionKey);

        Map<String, Object> result = new HashMap<>();
        result.put("summary", summary);
        result.put("totalScore", totalScore);
        result.put("performanceSummary", performanceSummary);
        return Result.success(result);
    }

    public Result<List<Map<String, String>>> getSessionHistory(Long sessionId, Long userId) {
        String sessionKey = String.valueOf(sessionId);
        ChatMemory memory = sessionMemories.get(sessionKey);
        if (memory == null) {
            return Result.error("会话不存在或已结束");
        }

        InterviewSession session = sessionMapper.selectById(sessionId);
        if (session == null || !session.getUserId().equals(userId)) {
            return Result.error("无权查看该会话");
        }

        List<Map<String, String>> history = new ArrayList<>();
        for (ChatMessage message : memory.messages()) {
            Map<String, String> entry = new HashMap<>();
            if (message instanceof SystemMessage) {
                entry.put("role", "system");
                entry.put("content", ((SystemMessage) message).text());
            } else if (message instanceof UserMessage) {
                entry.put("role", "user");
                entry.put("content", ((UserMessage) message).singleText());
            } else if (message instanceof AiMessage) {
                entry.put("role", "assistant");
                entry.put("content", ((AiMessage) message).text());
            } else if (message instanceof ToolExecutionResultMessage) {
                entry.put("role", "tool");
                entry.put("content", ((ToolExecutionResultMessage) message).text());
            }
            history.add(entry);
        }

        return Result.success(history);
    }

    private int extractScore(String summary) {
        Pattern pattern = Pattern.compile("(?:综合评分|总分|评分)[：:]*\\s*(\\d+)");
        Matcher matcher = pattern.matcher(summary);
        if (matcher.find()) {
            return Integer.parseInt(matcher.group(1));
        }
        return 0;
    }

    private String extractSuggestions(String summary) {
        int idx = summary.indexOf("后续学习建议");
        if (idx >= 0) {
            int endIdx = summary.indexOf("综合评分", idx);
            if (endIdx < 0) {
                endIdx = summary.length();
            }
            return summary.substring(idx, endIdx).trim();
        }
        return "";
    }
}
