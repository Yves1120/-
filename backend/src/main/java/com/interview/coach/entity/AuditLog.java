package com.interview.coach.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("audit_log")
public class AuditLog {
    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    private String username;

    private String operation;

    private String target;

    private String detail;

    private String result;

    private String clientIp;

    /** HTTP 方法：GET/POST/PUT/DELETE */
    private String httpMethod;

    /** 请求路径，如 /api/agent/start */
    private String requestUri;

    /** 请求耗时（毫秒） */
    private Integer elapsedMs;

    /** 请求参数 JSON（敏感字段脱敏、超长截断） */
    private String requestParams;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;
}
