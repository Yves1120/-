package com.interview.coach.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * Wiki 页：LLM 从原始 knowledge_article 编译出的结构化、互链知识条目。
 * embedding 字段存 text-embedding-v3 的向量(float 逗号分隔)，便于检索时算余弦相似度。
 */
@Data
@TableName("wiki_page")
public class WikiPage {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 页类型：CONCEPT/QUESTION/SUMMARY/INDEX */
    private String pageType;

    private String title;

    /** LLM 生成的结构化正文 */
    private String content;

    private String position;

    private String difficulty;

    private String tags;

    /** 引用的原始 article id，逗号分隔，对应 frontmatter sources[] */
    private String sources;

    /** 源内容(title+content)的 SHA256，用于增量缓存，未变化则跳过 ingest */
    private String sourceHash;

    /** 向量，float 逗号分隔字符串，存 LONGTEXT */
    private String embedding;

    private Integer version;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;

    @TableLogic
    private Integer deleted;
}