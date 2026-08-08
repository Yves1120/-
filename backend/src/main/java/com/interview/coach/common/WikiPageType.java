package com.interview.coach.common;

/**
 * Wiki 页类型。先支持 CONCEPT(知识点页) / QUESTION(题目页) / SUMMARY(来源摘要页) / INDEX(目录页)。
 */
public enum WikiPageType {
    CONCEPT,
    QUESTION,
    SUMMARY,
    INDEX;

    public String getValue() {
        return name();
    }
}