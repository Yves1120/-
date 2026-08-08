package com.interview.coach.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * Wiki 操作日志：INGEST/QUERY/LINT 的可解析记录。
 */
@Data
@TableName("wiki_log")
public class WikiLog {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** INGEST/QUERY/LINT */
    private String operation;

    private String targetType;

    private Long targetId;

    private String detail;

    /** SUCCESS/SKIPPED/FAILED */
    private String status;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;
}