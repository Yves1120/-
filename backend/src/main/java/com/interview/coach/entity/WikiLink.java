package com.interview.coach.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * Wiki 页之间的互链，支撑知识图谱与图扩展检索。
 */
@Data
@TableName("wiki_link")
public class WikiLink {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long sourcePageId;

    private Long targetPageId;

    /** DIRECT(直接引用) / SOURCE_OVERLAP(同源) / CONCEPT_AFFINITY(概念亲和) */
    private String linkType;

    private Float weight;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;
}