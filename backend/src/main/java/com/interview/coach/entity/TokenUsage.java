package com.interview.coach.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("token_usage")
public class TokenUsage {
    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    private String model;

    private String purpose;

    private Integer promptTokens;

    private Integer completionTokens;

    private Integer totalTokens;

    private Long costMillis;

    private Boolean cacheHit;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;
}
