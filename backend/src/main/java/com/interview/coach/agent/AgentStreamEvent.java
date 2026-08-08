package com.interview.coach.agent;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Agent 流式事件，通过 SSE 推送给前端。
 * type 取值：start / thinking / tool_call / tool_result / answer_chunk / done / error
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class AgentStreamEvent {
    /** 事件类型：start/thinking/tool_call/tool_result/answer_chunk/done/error */
    private String type;
    /** 事件文本内容（答案分块、工具参数摘要、状态描述等） */
    private String content;
    /** 工具名（仅 tool_call / tool_result 有值） */
    private String toolName;
    /** 事件时间戳（毫秒） */
    private long timestamp;
}