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

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;
}
