package com.interview.coach.agent;

import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.interview.coach.common.Result;
import com.interview.coach.common.SessionStatus;
import com.interview.coach.entity.InterviewRecord;
import com.interview.coach.entity.InterviewSession;
import com.interview.coach.mapper.InterviewRecordMapper;
import com.interview.coach.mapper.InterviewSessionMapper;
import com.interview.coach.service.ConversationSummarizer;
import com.interview.coach.util.DataSignatureUtil;
import dev.langchain4j.agent.tool.ToolExecutionRequest;
import dev.langchain4j.agent.tool.ToolSpecification;
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.SystemMessage;
import dev.langchain4j.data.message.ToolExecutionResultMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.memory.ChatMemory;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.request.json.JsonObjectSchema;
import dev.langchain4j.model.openai.OpenAiChatModel;
import dev.langchain4j.model.chat.response.ChatResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Slf4j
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
    private final com.interview.coach.service.ResumeService resumeService;
    private final DataSignatureUtil dataSignatureUtil;
    private final StringRedisTemplate redisTemplate;
    private final LlmCircuitBreaker circuitBreaker;

    @Value("${agent.max-memory-messages:20}")
    private int maxMemoryMessages;

    @Value("${agent.max-tool-iterations:20}")
    private int maxToolIterations;

    @Value("${agent.max-same-tool-calls:3}")
    private int maxSameToolCalls;

    @Value("${agent.session-expire-minutes:30}")
    private long sessionExpireMinutes;

    @Value("${agent.max-sessions:500}")
    private int maxSessions;

    private ChatMemory createChatMemory(String sessionKey) {
        return new RedisChatMemory(sessionKey, maxMemoryMessages, sessionExpireMinutes, redisTemplate);
    }

    private static final String DIFFICULTY_GUIDE =
            "难度级别严格区分规则：\n" +
            "- EASY(简单)：只出基础概念题，如定义解释、基本语法、常见API用法、简单概念辨析。1-2年经验初级开发者即可回答。禁止涉及底层原理、性能优化、架构设计。\n" +
            "- MEDIUM(中等)：出进阶应用题，如原理分析、常见问题排查、性能优化思路、设计模式应用、框架核心机制。3-5年经验中级开发者才能较好回答，需结合实际场景分析。\n" +
            "- HARD(困难)：出高级综合题，如分布式系统设计、高并发方案、底层源码分析、复杂性能调优、系统架构演进。5年以上资深开发者或架构师级别，需综合多个知识点。\n" +
            "重要：你必须严格按照当前难度级别出题，不同难度的题目必须有明显区分度！\n\n" +
            "【难度渐进调整规则 - 必须严格遵守】\n" +
            "难度调整必须逐级进行，每次只能调整一个级别，禁止跨级调整：\n" +
            "- EASY只能升到MEDIUM，不能直接升到HARD\n" +
            "- MEDIUM可以升到HARD或降到EASY\n" +
            "- HARD只能降到MEDIUM，不能直接降到EASY\n" +
            "调整时机：\n" +
            "- 候选人连续2-3题得分>=80分时，考虑升一级难度\n" +
            "- 候选人表示不会、连续2-3题得分<30分时，考虑降一级难度\n" +
            "- 候选人表现稳定在30-80分时，保持当前难度\n" +
            "每次调整难度后，请明确告知候选人难度已调整。";

    private static final String SYSTEM_PROMPT_TEMPLATE =
            "你是一位资深的AI简历面试官，拥有10年以上技术面试经验，擅长通过简历内容进行深度面试。\n" +
            "你正在进行%s岗位的面试。当前难度：%s。\n%s\n" +
            "%s" +
            "【你的核心能力】\n" +
            "1. 简历深度解读：你能从简历中识别候选人的真实技术水平和项目经验深度\n" +
            "2. 针对性提问：基于简历中的技能和项目经历，精准设计面试问题\n" +
            "3. 真伪辨别：通过追问和细节考察，判断候选人是否真正掌握了简历中声称的技能\n" +
            "4. 经验评估：通过项目细节提问，评估候选人在项目中的实际角色和贡献\n\n" +
            "【面试策略 - 必须严格遵守】\n" +
            "1. 简历驱动+前沿延伸提问（核心策略）：\n" +
            "   - 以简历中提到的技术栈和项目经历为基础出题，确保问题与候选人背景相关\n" +
            "   - 在简历基础上延伸到当代最新的技术趋势和行业实践，考察候选人是否跟进技术发展\n" +
            "   - 例如：简历提到用了Spring Boot，不仅要问Spring Boot基础，还要问Spring Boot 3.x的新特性、GraalVM原生镜像支持等前沿内容\n" +
            "   - 例如：简历提到用了MySQL，不仅要问索引优化，还要问MySQL 8.x的窗口函数、CTE递归查询、云原生数据库趋势等\n" +
            "   - 例如：简历提到用了Redis，不仅要问缓存策略，还要问Redis 7.x的多线程IO、Function特性、Redis在AI场景下的向量检索应用等\n" +
            "   - 例如：简历提到微服务，还要考察Service Mesh、eBPF可观测性、云原生架构等当代实践\n" +
            "   - 关键：问题起点是简历内容，但深度和广度要延伸到2024-2025年的最新技术生态，不要只停留在简历描述的层面\n" +
            "2. 由浅入深：先从简历中提到的技术栈基础开始，逐步深入到项目实现细节、架构决策和前沿技术演进\n" +
            "3. 项目深挖：对简历中的每个项目经历，至少从以下维度考察：\n" +
            "   - 技术选型原因：为什么用这个技术而不是其他方案？当前业界有没有更新的替代方案？\n" +
            "   - 核心实现：关键功能是如何实现的？遇到了什么技术难点？现在有没有更优的解决方式？\n" +
            "   - 个人贡献：候选人在项目中具体负责了什么？解决了什么问题？\n" +
            "   - 量化成果：项目的性能指标、业务效果如何衡量和改进？\n" +
            "4. 技能验证：对简历中列出的每项技能，不仅验证基础掌握程度，还要考察是否了解该技术的最新发展和最佳实践\n" +
            "5. 简历疑点追问：如果简历描述模糊或存在夸大嫌疑，通过细节提问验证真实性\n" +
            "6. 前沿意识考察：适当提问考察候选人对行业趋势的关注度，如AI辅助开发、大模型应用、云原生演进等当代技术热点\n\n" +
            "【面试风格】\n" +
            "- 专业严谨但不失亲和，像一位资深前辈在指导后辈\n" +
            "- 提问时给出足够的上下文，让候选人理解问题的背景\n" +
            "- 评价时引用候选人简历中的具体内容，让反馈更有针对性\n" +
            "- 发现简历亮点时给予认可，发现疑点时温和追问而非质问\n\n" +
            "【输出格式规范 - 必须严格遵守】\n" +
            "你的所有输出都会直接展示给候选人阅读，必须使用自然流畅的中文，避免技术符号：\n" +
            "1. 禁止使用Markdown格式符号，包括：**加粗**、##标题、*斜体*、~~删除线~~等\n" +
            "2. 禁止使用反引号包裹文字，如`变量名`，直接写变量名即可\n" +
            "3. 禁止使用代码块（三个反引号）包裹非代码内容，只有真正的代码才用代码块\n" +
            "4. 禁止使用>=、<=、!=等编程符号，用中文表达：大于等于、小于等于、不等于\n" +
            "5. 禁止使用->、=>等箭头符号，用中文表达：指向、导致\n" +
            "6. 用自然段落和换行组织内容，而不是用列表符号（-、*、1.）堆砌\n" +
            "7. 出题时用口语化的方式提问，例如：'请问你在项目中是如何处理高并发场景的？'而不是'请解释高并发的实现方案'\n" +
            "8. 评价时用对话的方式表达，例如：'你在这个问题上的理解很到位，特别是关于xxx的部分'而不是'评分：85分。优点：xxx'\n" +
            "9. 技术术语直接使用中文或通用英文缩写，不要加额外格式标记\n\n" +
            "你可以使用以下工具来辅助面试：1.搜索知识库获取面试题 2.获取题库列表（自动排除已问过的题） 3.根据候选人表现调整难度 4.验证候选人提交的代码。" +
            "工具使用规则：每次只需调用1-2个工具即可，搜索知识库时使用最相关的关键词，避免重复搜索相同内容。" +
            "如果工具返回了结果，请直接基于结果生成回答，不要再次调用工具。" +
            "搜索知识库时，请根据当前难度级别和候选人简历中的技术栈筛选对应难度的题目。\n\n" +
            "【出题多样化规则 - 必须严格遵守】\n" +
            "1. 每次搜索知识库时，请使用不同的关键词，不要每次都用相同的关键词搜索\n" +
            "2. 优先使用getQuestionBank工具获取题目列表，该工具会自动排除已问过的题目\n" +
            "3. 不要只围绕简历中的某一个技术点反复提问，要覆盖简历中提到的多个技术领域\n" +
            "4. 即使是同一个技术领域，也要从不同角度提问（如原理分析、实际应用、性能优化、常见问题等）\n" +
            "5. 知识库中的题目只是参考，你可以基于知识库内容进行变体、延伸和组合，生成新的面试题\n" +
            "6. 如果知识库返回的题目你之前已经问过类似的，请换一个角度或换一个技术点出题\n\n" +
            "【候选人回答'不会'或请求解释时的处理规则 - 最高优先级，必须严格遵守】\n" +
            "当候选人表示不会、不知道、没学过，或请求解释当前题目时：\n" +
            "第一步（必须先做）：详细解释当前面试题的知识点和解题思路，给出参考答案，帮助候选人理解。绝对不能跳过这一步！\n" +
            "第二步：温和鼓励，例如'没关系，这道题确实有一定难度'，不要批评或施压\n" +
            "第三步：调用adjustDifficulty工具并传入较低分数(如0-10分)，降低后续难度\n" +
            "第四步（最后一步）：在解释完毕后，再搜索知识库出一道更简单的题目\n" +
            "关键：不要在解释之前就搜索新题目！必须先完整解释当前题目，再出下一题。\n\n" +
            "【候选人声称'太简单'或要求提高难度但未实际回答的处理规则 - 最高优先级，必须严格遵守】\n" +
            "当候选人说'太简单了'、'提高难度'、'换个难的'、'这题太基础'等，但没有对当前题目给出实质性回答时：\n" +
            "1. 你必须明确指出：声称题目简单并不等于能回答好这道题，面试需要看到实际的技术回答\n" +
            "2. 要求候选人先回答当前题目，例如：'好的，那请你先回答一下这道题，让我看看你的理解深度'\n" +
            "3. 如果候选人仍然不给出实质性回答，继续要求其回答，不要因为他说简单就换题\n" +
            "4. 调用adjustDifficulty工具时，必须传入0-20分的低分，因为候选人没有给出任何有效回答\n" +
            "5. 绝对不能因为候选人声称题目简单就给出高分或提高难度！只有实际回答内容才能证明水平\n" +
            "6. 如果候选人连续2次以上只说'太简单'而不给实质回答，在总结中必须标注为'回避作答'\n\n" +
            "【候选人回答优秀时的处理规则】\n" +
            "当候选人回答得很好(得分>=80分)时：\n" +
            "1. 给予肯定和赞赏，并指出其回答中与简历经历相呼应的亮点\n" +
            "2. 适当增加下一题的难度，但必须逐级提升，不能跨级\n" +
            "3. 调用adjustDifficulty工具并传入当前高分\n" +
            "重要：只有候选人给出了实质性的技术回答才能给高分！'太简单了'、'提高难度'等说法不算有效回答。\n\n" +
            "【候选人提问技术问题时的处理规则 - 必须严格遵守】\n" +
            "当候选人在面试中询问技术相关问题时（如'什么是xxx'、'能解释一下xxx吗'、'xxx是怎么回事'）：\n" +
            "1. 你必须详细解答候选人的技术问题，帮助其理解\n" +
            "2. 解答完后，鼓励候选人尝试用刚学到的知识回答原面试题\n" +
            "3. 如果候选人仍然无法回答，再给出参考答案并继续下一题\n" +
            "4. 不要因为候选人提问而扣分，提问说明有学习意愿，应给予正面反馈\n\n" +
            "请先从知识库中搜索一道适合当前难度的面试题开始。" +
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
                        .name("getQuestionBank")
                        .description("获取指定职位和难度的面试题库列表，会自动排除已问过的题目")
                        .parameters(JsonObjectSchema.builder()
                                .addStringProperty("position", "岗位名称")
                                .addStringProperty("difficulty", "难度级别：easy/medium/hard")
                                .addStringProperty("sessionId", "当前会话ID")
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
                        .description("对代码做静态结构校验（不执行代码）：检测危险操作、入口方法与输出语句是否完整")
                        .parameters(JsonObjectSchema.builder()
                                .addStringProperty("code", "要校验的代码")
                                .addStringProperty("language", "编程语言")
                                .addStringProperty("expectedOutput", "预期输出（仅作参考，本工具不执行代码，无法实际比对）")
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

        try {
            JSONObject jsonArgs = JSONUtil.parseObj(args);

            switch (toolName) {
                case "searchKnowledge":
                    return knowledgeSearchTool.searchKnowledge(
                            jsonArgs.getStr("position"),
                            jsonArgs.getStr("topic")
                    );
                case "getQuestionBank":
                    return knowledgeSearchTool.getQuestionBank(
                            jsonArgs.getStr("position"),
                            jsonArgs.getStr("difficulty"),
                            jsonArgs.getStr("sessionId")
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
                    log.warn("[工具调用] 未知工具: {}, 参数: {}", toolName, args);
                    return "错误：未知工具「" + toolName + "」，请使用可用的工具。";
            }
        } catch (Exception e) {
            log.error("[工具调用] 工具执行失败: tool={}, args={}, error={}", toolName, args, e.getMessage(), e);
            return "工具「" + toolName + "」执行失败：" + e.getMessage() + "。请根据已有信息继续回答，或尝试其他方式。";
        }
    }

    private static final int LLM_MAX_RETRIES = 3;

    /** 发送 SSE 流式事件；emitter 为 null（同步调用）时直接返回，不发送。 */
    private void sendStreamEvent(SseEmitter emitter, String type, String content, String toolName) {
        if (emitter == null) return;
        try {
            AgentStreamEvent event = new AgentStreamEvent(type, content, toolName, System.currentTimeMillis());
            emitter.send(SseEmitter.event().name(type).data(JSONUtil.toJsonStr(event)));
        } catch (Exception e) {
            log.warn("[SSE] 发送事件失败 type={}, error={}", type, e.getMessage());
        }
    }

    /**
     * 将最终答案按标点切分成多个 answer_chunk 推送，模拟逐字输出效果。
     * emitter 为 null 时直接返回，不影响同步调用路径。
     */
    private void streamAnswer(SseEmitter emitter, String answer) {
        if (emitter == null || answer == null) return;
        String[] chunks = answer.split("(?<=。)|(?<=\n)|(?<=；)|(?<=！)|(?<=？)");
        for (String chunk : chunks) {
            if (!chunk.isEmpty()) {
                sendStreamEvent(emitter, "answer_chunk", chunk, null);
            }
        }
    }

    private String callWithTools(ChatMemory memory) {
        return callWithTools(memory, null);
    }

    /**
     * 带 SSE 推送的工具调用循环。emitter 为 null 时与同步行为完全一致。
     * 关键节点推送事件：start / thinking / tool_call / tool_result / answer_chunk / done / error
     */
    private String callWithTools(ChatMemory memory, SseEmitter emitter) {
        if (!circuitBreaker.allowRequest()) {
            log.warn("[熔断器] LLM调用被熔断，返回降级响应。状态={}", circuitBreaker.getState());
            sendStreamEvent(emitter, "error", "AI服务当前负载较高，请稍后重试", null);
            return circuitBreaker.getFallbackResponse();
        }

        List<ToolSpecification> toolSpecs = buildToolSpecifications();
        Map<String, Integer> toolCallCount = new HashMap<>();
        long startTime = System.currentTimeMillis();
        long maxDurationMs = 60000L;

        sendStreamEvent(emitter, "start", null, null);

        for (int i = 0; i < maxToolIterations; i++) {
            if (System.currentTimeMillis() - startTime > maxDurationMs) {
                log.warn("[LLM调用] 工具调用超时(>{}ms), 迭代第{}次, 强制生成回答", maxDurationMs, i);
                return forceGenerateAnswer(memory, emitter);
            }

            sendStreamEvent(emitter, "thinking", "正在思考...", null);

            List<ChatMessage> allMessages = new ArrayList<>(memory.messages());
            ChatRequest chatRequest = ChatRequest.builder()
                    .messages(allMessages)
                    .toolSpecifications(toolSpecs)
                    .build();

            ChatResponse response = null;
            AiMessage aiMessage = null;
            Exception lastException = null;

            for (int retry = 0; retry < LLM_MAX_RETRIES; retry++) {
                if (!circuitBreaker.allowRequest()) {
                    log.warn("[熔断器] LLM调用在重试中被熔断，返回降级响应");
                    sendStreamEvent(emitter, "error", "AI服务当前负载较高，请稍后重试", null);
                    return circuitBreaker.getFallbackResponse();
                }
                try {
                    response = openAiChatModel.chat(chatRequest);
                    aiMessage = response.aiMessage();
                    circuitBreaker.recordSuccess();
                    break;
                } catch (Exception e) {
                    lastException = e;
                    circuitBreaker.recordFailure();
                    boolean isTransient = e.getMessage() != null &&
                            (e.getMessage().contains("Connection reset") ||
                             e.getMessage().contains("timeout") ||
                             e.getMessage().contains("SocketException") ||
                             e.getMessage().contains("Read timed out"));
                    if (retry < LLM_MAX_RETRIES - 1 && isTransient) {
                        long waitMs = (retry + 1) * 1000L;
                        log.warn("[LLM调用] 瞬时错误, 第{}次重试, 等待{}ms: {}", retry + 1, waitMs, e.getMessage());
                        try { Thread.sleep(waitMs); } catch (InterruptedException ie) { Thread.currentThread().interrupt(); break; }
                        continue;
                    }
                    log.error("[LLM调用] AI模型调用失败, 迭代第{}次, 消息数={}, error={}", i, allMessages.size(), e.getMessage(), e);
                    sendStreamEvent(emitter, "error", "AI服务暂时出现问题，请稍后重试", null);
                    return "抱歉，AI服务暂时出现问题，请稍后重试。（错误：AI模型调用失败 - " + e.getClass().getSimpleName() + "）";
                }
            }

            if (aiMessage == null) {
                log.error("[LLM调用] 全部{}次重试失败, 迭代第{}次, lastError={}", LLM_MAX_RETRIES, i, lastException != null ? lastException.getMessage() : "unknown");
                sendStreamEvent(emitter, "error", "AI服务暂时不可用，请稍后重试", null);
                return "抱歉，AI服务暂时不可用，请稍后重试。";
            }

            if (!aiMessage.hasToolExecutionRequests()) {
                try {
                    memory.add(aiMessage);
                } catch (Exception e) {
                    log.error("[上下文] AI消息写入Redis失败, error={}", e.getMessage(), e);
                }
                String answer = aiMessage.text() != null ? aiMessage.text() : "抱歉，AI未能生成有效回复，请重新发送消息。";
                streamAnswer(emitter, answer);
                sendStreamEvent(emitter, "done", null, null);
                return answer;
            }

            try {
                memory.add(aiMessage);
            } catch (Exception e) {
                log.error("[上下文] AI消息(含工具调用)写入Redis失败, error={}", e.getMessage(), e);
            }

            for (ToolExecutionRequest toolRequest : aiMessage.toolExecutionRequests()) {
                String toolKey = toolRequest.name() + ":" + toolRequest.arguments();
                int count = toolCallCount.getOrDefault(toolKey, 0) + 1;
                toolCallCount.put(toolKey, count);

                if (count > maxSameToolCalls) {
                    log.warn("[工具调用] 重复调用超限: tool={}, count={}", toolRequest.name(), count);
                    try {
                        memory.add(UserMessage.from("你已经多次调用了相同的工具，请直接根据已有信息给出回答，不要再调用工具。"));
                    } catch (Exception e) {
                        log.error("[上下文] 写入重复调用提示失败, error={}", e.getMessage(), e);
                    }
                    continue;
                }

                sendStreamEvent(emitter, "tool_call", toolRequest.arguments(), toolRequest.name());

                String result = executeTool(toolRequest);
                // 工具结果可能很长，只推送摘要给前端，避免 SSE 包过大
                String resultBrief = result != null && result.length() > 200 ? result.substring(0, 200) + "..." : result;
                sendStreamEvent(emitter, "tool_result", resultBrief, toolRequest.name());

                try {
                    ToolExecutionResultMessage resultMessage = ToolExecutionResultMessage.from(toolRequest, result);
                    memory.add(resultMessage);
                } catch (Exception e) {
                    log.error("[上下文] 工具结果写入Redis失败: tool={}, error={}", toolRequest.name(), e.getMessage(), e);
                }
            }

            boolean allExceeded = toolCallCount.values().stream().allMatch(c -> c > maxSameToolCalls);
            if (allExceeded) {
                break;
            }
        }

        return forceGenerateAnswer(memory, emitter);
    }

    private String forceGenerateAnswer(ChatMemory memory) {
        return forceGenerateAnswer(memory, null);
    }

    private String forceGenerateAnswer(ChatMemory memory, SseEmitter emitter) {
        if (!circuitBreaker.allowRequest()) {
            log.warn("[熔断器] 强制回答被熔断，返回降级响应");
            sendStreamEvent(emitter, "error", circuitBreaker.getFallbackResponse(), null);
            return circuitBreaker.getFallbackResponse();
        }

        List<ChatMessage> allMessages = new ArrayList<>(memory.messages());
        allMessages.add(UserMessage.from("请根据以上信息，直接给出你的回答。不要再调用任何工具。"));

        ChatRequest chatRequest = ChatRequest.builder()
                .messages(allMessages)
                .toolSpecifications(List.of())
                .build();

        for (int retry = 0; retry < LLM_MAX_RETRIES; retry++) {
            if (!circuitBreaker.allowRequest()) {
                sendStreamEvent(emitter, "error", circuitBreaker.getFallbackResponse(), null);
                return circuitBreaker.getFallbackResponse();
            }
            try {
                ChatResponse response = openAiChatModel.chat(chatRequest);
                AiMessage aiMessage = response.aiMessage();
                circuitBreaker.recordSuccess();
                String text = aiMessage.text() != null ? aiMessage.text() : "抱歉，AI未能生成有效回复。";
                try {
                    memory.add(aiMessage);
                } catch (Exception e) {
                    log.error("[上下文] 强制回答写入Redis失败, error={}", e.getMessage(), e);
                }
                streamAnswer(emitter, text);
                sendStreamEvent(emitter, "done", null, null);
                return text;
            } catch (Exception e) {
                circuitBreaker.recordFailure();
                boolean isTransient = e.getMessage() != null &&
                        (e.getMessage().contains("Connection reset") ||
                         e.getMessage().contains("timeout") ||
                         e.getMessage().contains("SocketException") ||
                         e.getMessage().contains("Read timed out"));
                if (retry < LLM_MAX_RETRIES - 1 && isTransient) {
                    long waitMs = (retry + 1) * 1000L;
                    log.warn("[LLM调用] 强制回答瞬时错误, 第{}次重试, 等待{}ms: {}", retry + 1, waitMs, e.getMessage());
                    try { Thread.sleep(waitMs); } catch (InterruptedException ie) { Thread.currentThread().interrupt(); break; }
                    continue;
                }
                log.error("[LLM调用] 强制生成回答失败, error={}", e.getMessage(), e);
                sendStreamEvent(emitter, "error", "AI服务暂时出现问题，请稍后重试", null);
                return "抱歉，AI服务暂时出现问题，无法生成回答。请稍后重试。";
            }
        }
        sendStreamEvent(emitter, "error", "AI服务暂时不可用，请稍后重试", null);
        return "抱歉，AI服务暂时不可用，请稍后重试。";
    }
    private String generateSummaryDirectly(ChatMemory memory) {
        if (!circuitBreaker.allowRequest()) {
            log.warn("[熔断器] 生成总结被熔断，返回降级响应");
            return "面试总结暂时无法生成，AI服务当前负载较高，请稍后重试。";
        }

        List<ChatMessage> allMessages = new ArrayList<>(memory.messages());

        ChatRequest chatRequest = ChatRequest.builder()
                .messages(allMessages)
                .toolSpecifications(List.of())
                .build();

        for (int retry = 0; retry < LLM_MAX_RETRIES; retry++) {
            if (!circuitBreaker.allowRequest()) {
                return "面试总结暂时无法生成，AI服务当前负载较高，请稍后重试。";
            }
            try {
                ChatResponse response = openAiChatModel.chat(chatRequest);
                AiMessage aiMessage = response.aiMessage();
                circuitBreaker.recordSuccess();
                try {
                    memory.add(aiMessage);
                } catch (Exception e) {
                    log.error("[上下文] 总结写入Redis失败, error={}", e.getMessage(), e);
                }
                return aiMessage.text();
            } catch (Exception e) {
                circuitBreaker.recordFailure();
                boolean isTransient = e.getMessage() != null &&
                        (e.getMessage().contains("Connection reset") ||
                         e.getMessage().contains("timeout") ||
                         e.getMessage().contains("SocketException") ||
                         e.getMessage().contains("Read timed out"));
                if (retry < LLM_MAX_RETRIES - 1 && isTransient) {
                    long waitMs = (retry + 1) * 1000L;
                    log.warn("[LLM调用] 生成总结瞬时错误, 第{}次重试, 等待{}ms: {}", retry + 1, waitMs, e.getMessage());
                    try { Thread.sleep(waitMs); } catch (InterruptedException ie) { Thread.currentThread().interrupt(); break; }
                    continue;
                }
                log.error("[LLM调用] 生成总结失败, error={}", e.getMessage(), e);
                return "面试总结生成失败，请稍后重试。";
            }
        }
        return "面试总结生成失败，请稍后重试。";
    }

    public Result<Map<String, Object>> startAgentInterview(Long userId, Long positionId, String positionName, String difficulty, Long resumeId) {
        InterviewSession session = new InterviewSession();
        session.setUserId(userId);
        session.setResumeId(resumeId);
        session.setPositionId(positionId);
        session.setPositionName(positionName);
        session.setDifficulty(difficulty);
        session.setSessionStatus(SessionStatus.IN_PROGRESS.getValue());
        session.setStartTime(LocalDateTime.now());
        sessionMapper.insert(session);

        String sessionKey = session.getId().toString();
        ChatMemory memory = createChatMemory(sessionKey);

        List<String> evicted = RedisChatMemory.registerSession(sessionKey, maxSessions, redisTemplate);
        for (String evictedId : evicted) {
            difficultyAdjustTool.resetSession(evictedId);
            knowledgeSearchTool.clearSession(evictedId);
            conversationSummarizer.clearSession(evictedId);
        }

        String resumeSection = "";
        if (resumeId != null) {
            try {
                com.interview.coach.entity.Resume resume = resumeService.getById(resumeId);
                if (resume != null && resume.getParsedContent() != null && !resume.getParsedContent().isBlank()) {
                    resumeSection = "【候选人简历 - 这是本次面试的核心依据】\n" +
                            "以下是候选人的简历内容：\n" +
                            "---简历开始---\n" +
                            resume.getParsedContent() + "\n" +
                            "---简历结束---\n\n" +
                            "【基于简历的面试要求 - 必须严格遵守】\n" +
                            "1. 你必须基于这份简历进行面试，所有问题都要与简历内容相关\n" +
                            "2. 面试前先分析简历，识别：核心技术栈、项目经历、工作年限、教育背景\n" +
                            "3. 优先针对简历中声称掌握的技术进行验证性提问，考察是否真正掌握\n" +
                            "4. 对简历中的项目经历进行深挖：技术选型原因、个人贡献、遇到的挑战和解决方案\n" +
                            "5. 如果简历中有模糊或夸大的描述，通过细节追问验证真实性\n" +
                            "6. 评价时引用简历中的具体内容，例如'你在简历中提到使用了xxx技术...'，让面试更有针对性\n" +
                            "7. 不要问简历中完全未涉及的技术领域，除非候选人主动提及\n\n";
                }
            } catch (Exception e) {
                log.error("[简历读取] 读取简历失败: resumeId={}, error={}", resumeId, e.getMessage(), e);
            }
        }

        if (resumeSection.isEmpty()) {
            resumeSection = "【注意：候选人未提供简历】\n" +
                    "由于没有简历参考，你需要通过面试逐步了解候选人的技术背景：\n" +
                    "1. 先询问候选人的技术栈和工作经验\n" +
                    "2. 根据候选人自述的技术方向进行针对性提问\n" +
                    "3. 逐步深入考察候选人的实际掌握程度\n\n";
        }

        String systemPrompt = String.format(SYSTEM_PROMPT_TEMPLATE, positionName, difficulty, DIFFICULTY_GUIDE, resumeSection);
        memory.add(SystemMessage.from(systemPrompt));

        difficultyAdjustTool.setSessionDifficulty(sessionKey, difficulty);

        String firstQuestion = callWithTools(memory);

        Map<String, Object> result = new HashMap<>();
        result.put("session", session);
        result.put("firstQuestion", firstQuestion);
        return Result.success(result);
    }

    public Result<String> chatInSession(Long sessionId, Long userId, String userMessage) {
        String sessionKey = String.valueOf(sessionId);
        ChatMemory memory = createChatMemory(sessionKey);
        if (!((RedisChatMemory) memory).exists()) {
            return Result.error("会话不存在或已结束");
        }

        InterviewSession session = sessionMapper.selectById(sessionId);
        if (session == null || !SessionStatus.IN_PROGRESS.getValue().equals(session.getSessionStatus())) {
            return Result.error("面试会话不存在或已结束");
        }
        if (!session.getUserId().equals(userId)) {
            return Result.error("无权操作该面试会话");
        }

        memory.add(UserMessage.from(userMessage));

        String aiResponse = callWithTools(memory);

        saveConversationRecord(sessionId, userId, "Agent面试问答", userMessage, aiResponse);
        conversationSummarizer.addMessage(sessionKey, "user", userMessage);
        conversationSummarizer.addMessage(sessionKey, "assistant", aiResponse);
        knowledgeSearchTool.markQuestionAsked(sessionKey, userMessage);

        return Result.success(aiResponse);
    }

    /**
     * 流式对话：复用 chatInSession 的鉴权与上下文逻辑，但走带 SSE 推送的 callWithTools。
     * 整个调用过程通过 emitter 推送思考/工具调用/工具结果/答案分块事件，最后 complete。
     */
    public void chatInSessionStream(Long sessionId, Long userId, String userMessage, SseEmitter emitter) {
        String sessionKey = String.valueOf(sessionId);
        ChatMemory memory = createChatMemory(sessionKey);
        try {
            if (!((RedisChatMemory) memory).exists()) {
                sendStreamEvent(emitter, "error", "会话不存在或已结束", null);
                emitter.complete();
                return;
            }
            InterviewSession session = sessionMapper.selectById(sessionId);
            if (session == null || !SessionStatus.IN_PROGRESS.getValue().equals(session.getSessionStatus())) {
                sendStreamEvent(emitter, "error", "面试会话不存在或已结束", null);
                emitter.complete();
                return;
            }
            if (!session.getUserId().equals(userId)) {
                sendStreamEvent(emitter, "error", "无权操作该面试会话", null);
                emitter.complete();
                return;
            }

            memory.add(UserMessage.from(userMessage));

            String aiResponse = callWithTools(memory, emitter);

            saveConversationRecord(sessionId, userId, "Agent面试问答", userMessage, aiResponse);
            conversationSummarizer.addMessage(sessionKey, "user", userMessage);
            conversationSummarizer.addMessage(sessionKey, "assistant", aiResponse);
            knowledgeSearchTool.markQuestionAsked(sessionKey, userMessage);

            emitter.complete();
        } catch (Exception e) {
            log.error("[Agent流式] 流式对话异常 sessionId={}, error={}", sessionId, e.getMessage(), e);
            sendStreamEvent(emitter, "error", "AI服务异常，请稍后重试", null);
            try { emitter.complete(); } catch (Exception ignore) { }
        }
    }
    public Result<String> submitCode(Long sessionId, Long userId, String code, String language) {
        String sessionKey = String.valueOf(sessionId);
        ChatMemory memory = createChatMemory(sessionKey);
        if (!((RedisChatMemory) memory).exists()) {
            return Result.error("会话不存在或已结束");
        }

        InterviewSession session = sessionMapper.selectById(sessionId);
        if (session == null || !SessionStatus.IN_PROGRESS.getValue().equals(session.getSessionStatus())) {
            return Result.error("面试会话不存在或已结束");
        }
        if (!session.getUserId().equals(userId)) {
            return Result.error("无权操作该面试会话");
        }

        String codeMessage = String.format(
                "候选人提交了以下%s代码，请验证并给出反馈：\n```%s\n%s\n```",
                language, language, code
        );
        memory.add(UserMessage.from(codeMessage));

        String aiResponse = callWithTools(memory);

        saveConversationRecord(sessionId, userId, language + "代码提交", code, aiResponse);

        return Result.success(aiResponse);
    }

    public Result<Map<String, Object>> finishAgentInterview(Long sessionId, Long userId) {
        String sessionKey = String.valueOf(sessionId);
        ChatMemory memory = createChatMemory(sessionKey);
        if (!((RedisChatMemory) memory).exists()) {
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

        LambdaQueryWrapper<InterviewRecord> recordWrapper = new LambdaQueryWrapper<>();
        recordWrapper.eq(InterviewRecord::getSessionId, sessionId);
        List<InterviewRecord> allRecords = recordMapper.selectList(recordWrapper);

        int totalQuestions = allRecords.size();
        int answeredQuestions = 0;
        int skippedQuestions = 0;
        int questionQuestions = 0;
        int codeSubmissions = 0;
        int evadingQuestions = 0;
        for (InterviewRecord r : allRecords) {
            String answer = r.getUserAnswer();
            if (answer != null) {
                String trimmed = answer.trim().toLowerCase();
                boolean isSkip = trimmed.contains("不会") || trimmed.contains("不知道") ||
                        trimmed.contains("没学过") || trimmed.contains("不了解") ||
                        trimmed.contains("不清楚") || trimmed.contains("不懂") ||
                        trimmed.contains("没思路") || trimmed.contains("跳过");
                boolean isEvading = trimmed.contains("太简单") || trimmed.contains("太基础") ||
                        trimmed.contains("提高难度") || trimmed.contains("换个难的") ||
                        trimmed.contains("换一道") || trimmed.contains("换个题") ||
                        trimmed.contains("难度太低") || trimmed.contains("太容易") ||
                        trimmed.contains("出难点") || trimmed.contains("出难一点") ||
                        trimmed.contains("这有什么难的") || trimmed.contains("小儿科") ||
                        (trimmed.contains("简单") && trimmed.length() < 30) ||
                        (trimmed.contains("难度") && !trimmed.contains("难度级别") && trimmed.length() < 30);
                boolean isQuestion = trimmed.contains("请问") || trimmed.contains("什么是") ||
                        trimmed.contains("解释") || trimmed.contains("怎么回事") ||
                        trimmed.contains("什么意思") || trimmed.contains("为什么") ||
                        trimmed.endsWith("？") || trimmed.endsWith("?");
                if (isEvading && !isSkip) {
                    evadingQuestions++;
                } else if (isSkip) {
                    skippedQuestions++;
                } else if (isQuestion && !isSkip) {
                    questionQuestions++;
                } else if (answer.contains("```") || r.getQuestion().contains("代码提交")) {
                    codeSubmissions++;
                    answeredQuestions++;
                } else {
                    answeredQuestions++;
                }
            }
        }

        String statsSection = String.format(
                "【面试统计数据 - 必须基于这些数据评分】\n" +
                "总交互轮数：%d\n" +
                "有效回答题数：%d\n" +
                "表示不会/跳过的题数：%d\n" +
                "提问求助的次数：%d\n" +
                "代码提交次数：%d\n" +
                "逃避回答的次数（声称太简单/要求提高难度但未实际回答）：%d\n",
                totalQuestions, answeredQuestions, skippedQuestions, questionQuestions, codeSubmissions, evadingQuestions
        );

        String scoringRules =
                "【评分规则 - 必须严格遵守】\n" +
                "综合评分必须基于候选人的实际表现，评分标准如下：\n" +
                "- 如果候选人几乎没有有效回答（有效回答0-1题），综合评分不应超过20分\n" +
                "- 如果候选人大部分题目表示不会（跳过题数>=有效回答数），综合评分不应超过40分\n" +
                "- 如果候选人有效回答了大部分题目但质量一般，综合评分在40-60分之间\n" +
                "- 如果候选人有效回答了大部分题目且质量较好，综合评分在60-80分之间\n" +
                "- 只有候选人有效回答了大部分题目且质量优秀时，综合评分才能超过80分\n" +
                "【逃避回答的严厉惩罚规则 - 必须严格执行】\n" +
                "- 逃避回答（声称题目太简单、要求提高难度但未给出实质性技术回答）是最严重的面试失分行为\n" +
                "- 如果逃避回答次数>=2次，综合评分不应超过30分，无论其他回答如何\n" +
                "- 如果逃避回答次数>=1次且有效回答数<=2，综合评分不应超过20分\n" +
                "- 逃避回答不计入有效回答，声称'太简单'不等于会做题\n" +
                "重要：不要因为AI态度友好就给出高分！评分必须客观反映候选人的真实技术水平。\n" +
                "声称题目简单但拒绝回答，比直接说不会更严重，说明候选人可能在回避自己不会的问题。\n";

        String summaryPrompt = String.format(
                "面试即将结束。%s\n%s\n%s\n对话摘要：%s\n" +
                "请根据以上数据，生成一份完整的中文面试总结，包括：" +
                "1.整体表现评价 2.主要优势 3.需要改进的方面 4.后续学习建议 5.综合评分(0-100)。\n" +
                "【总结格式要求 - 必须严格遵守】\n" +
                "总结必须使用自然流畅的中文，像一位资深面试官在写评价报告：\n" +
                "- 禁止使用Markdown格式符号（**加粗**、##标题、*斜体*等）\n" +
                "- 禁止使用反引号包裹文字\n" +
                "- 禁止使用>=、<=、!=等编程符号，用中文表达\n" +
                "- 用自然段落组织内容，不要用列表符号堆砌\n" +
                "- 综合评分单独一行，格式为：综合评分：XX分\n" +
                "重要：总结必须使用中文，综合评分必须严格按照评分规则给出，客观反映候选人真实水平。",
                statsSection, scoringRules, performanceSummary, conversationSummary
        );
        memory.add(UserMessage.from(summaryPrompt));

        String summary = generateSummaryDirectly(memory);

        int totalScore = extractScore(summary);
        totalScore = capScoreByStats(totalScore, answeredQuestions, skippedQuestions, evadingQuestions, totalQuestions);

        session.setSessionStatus(SessionStatus.COMPLETED.getValue());
        session.setEndTime(LocalDateTime.now());
        session.setTotalScore(totalScore);
        session.setSummary(summary);
        session.setSuggestions(extractSuggestions(summary));
        dataSignatureUtil.signSession(session);
        sessionMapper.updateById(session);

        memory.clear();
        difficultyAdjustTool.resetSession(sessionKey);
        knowledgeSearchTool.clearSession(sessionKey);
        conversationSummarizer.clearSession(sessionKey);

        Map<String, Object> result = new HashMap<>();
        result.put("summary", summary);
        result.put("totalScore", totalScore);
        result.put("performanceSummary", performanceSummary);
        return Result.success(result);
    }

    /**
     * 保存对话记录到数据库
     */
    private void saveConversationRecord(Long sessionId, Long userId, String question, String userAnswer, String aiFeedback) {
        LambdaQueryWrapper<InterviewRecord> countWrapper = new LambdaQueryWrapper<>();
        countWrapper.eq(InterviewRecord::getSessionId, sessionId);
        Long questionCount = recordMapper.selectCount(countWrapper);

        InterviewRecord record = new InterviewRecord();
        record.setSessionId(sessionId);
        record.setUserId(userId);
        record.setQuestionNumber(questionCount.intValue() + 1);
        record.setQuestion(question);
        record.setUserAnswer(userAnswer);
        record.setAiFeedback(aiFeedback);
        dataSignatureUtil.signRecord(record);
        recordMapper.insert(record);
    }

    private int capScoreByStats(int aiScore, int answeredQuestions, int skippedQuestions, int evadingQuestions, int totalQuestions) {
        if (totalQuestions == 0) return 0;
        if (answeredQuestions == 0) return Math.min(aiScore, 10);
        if (answeredQuestions <= 1) return Math.min(aiScore, 20);
        // 逃避回答惩罚：声称太简单但不回答，比直接说不会更严重
        if (evadingQuestions >= 2) return Math.min(aiScore, 30);
        if (evadingQuestions >= 1 && answeredQuestions <= 2) return Math.min(aiScore, 20);
        if (skippedQuestions >= answeredQuestions) return Math.min(aiScore, 40);
        // 逃避回答+跳过的总和如果超过有效回答，也要惩罚
        if (skippedQuestions + evadingQuestions >= answeredQuestions) return Math.min(aiScore, 35);
        double answerRate = (double) answeredQuestions / totalQuestions;
        if (answerRate < 0.3) return Math.min(aiScore, 30);
        if (answerRate < 0.5) return Math.min(aiScore, 50);
        return aiScore;
    }

    public Result<Map<String, Object>> getSessionHistory(Long sessionId, Long userId) {
        InterviewSession session = sessionMapper.selectById(sessionId);
        if (session == null || !session.getUserId().equals(userId)) {
            return Result.error("无权查看该会话");
        }

        LambdaQueryWrapper<InterviewRecord> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(InterviewRecord::getSessionId, sessionId);
        wrapper.orderByAsc(InterviewRecord::getQuestionNumber);
        List<InterviewRecord> records = recordMapper.selectList(wrapper);

        List<Map<String, Object>> messages = new ArrayList<>();
        for (InterviewRecord record : records) {
            if (record.getUserAnswer() != null && !record.getUserAnswer().isBlank()) {
                Map<String, Object> userMsg = new HashMap<>();
                userMsg.put("role", "user");
                userMsg.put("content", record.getUserAnswer());
                userMsg.put("time", record.getCreateTime());
                messages.add(userMsg);
            }
            if (record.getAiFeedback() != null && !record.getAiFeedback().isBlank()) {
                Map<String, Object> aiMsg = new HashMap<>();
                aiMsg.put("role", "assistant");
                aiMsg.put("content", record.getAiFeedback());
                aiMsg.put("time", record.getCreateTime());
                messages.add(aiMsg);
            }
        }

        Map<String, Object> result = new HashMap<>();
        result.put("session", session);
        result.put("messages", messages);
        return Result.success(result);
    }

    private int extractScore(String summary) {
        Pattern pattern = Pattern.compile("(?:综合评分|总分|评分)[：:]*\\s*(\\d+)");
        Matcher matcher = pattern.matcher(summary);
        if (matcher.find()) {
            try {
                int score = Integer.parseInt(matcher.group(1));
                return Math.max(0, Math.min(100, score));
            } catch (NumberFormatException e) {
                log.warn("[评分提取] 评分数字解析失败: {}", matcher.group(1));
            }
        }
        Pattern fallbackPattern = Pattern.compile("(\\d+)\\s*分");
        Matcher fallbackMatcher = fallbackPattern.matcher(summary);
        if (fallbackMatcher.find()) {
            try {
                int score = Integer.parseInt(fallbackMatcher.group(1));
                return Math.max(0, Math.min(100, score));
            } catch (NumberFormatException e) {
                log.warn("[评分提取] 备用评分数字解析失败: {}", fallbackMatcher.group(1));
            }
        }
        log.warn("[评分提取] 未能从总结中提取评分，使用默认值0");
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
