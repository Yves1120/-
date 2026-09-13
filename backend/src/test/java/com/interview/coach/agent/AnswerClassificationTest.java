package com.interview.coach.agent;

import com.interview.coach.agent.InterviewAgentService.AnswerCategory;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * 答题分类回归测试。起因：候选人回答"这题我不太会"被旧逻辑计入有效回答，
 * 触发"有效回答≤1 → 上限20分"规则，导致未作答的面试拿到20分。
 */
class AnswerClassificationTest {

    private AnswerCategory classify(String answer) {
        return InterviewAgentService.classifyUserAnswer(answer, false);
    }

    @Test
    void reluctantNonAnswersAreSkipped() {
        // 本次线上问题的原始 case 及其变体
        assertEquals(AnswerCategory.SKIPPED, classify("这题我不太会"));
        assertEquals(AnswerCategory.SKIPPED, classify("这个不太懂"));
        assertEquals(AnswerCategory.SKIPPED, classify("不太了解这块"));
        assertEquals(AnswerCategory.SKIPPED, classify("不会"));
        assertEquals(AnswerCategory.SKIPPED, classify("不知道"));
        assertEquals(AnswerCategory.SKIPPED, classify("没怎么用过，说不上来"));
        assertEquals(AnswerCategory.SKIPPED, classify("答不上来"));
        assertEquals(AnswerCategory.SKIPPED, classify("这块没准备"));
        assertEquals(AnswerCategory.SKIPPED, classify("记不清了"));
        assertEquals(AnswerCategory.SKIPPED, classify("跳过这题吧"));
    }

    @Test
    void fillerResponsesAreNotCountedAsAnswers() {
        assertEquals(AnswerCategory.SKIPPED, classify("好的"));
        assertEquals(AnswerCategory.SKIPPED, classify("嗯"));
        assertEquals(AnswerCategory.SKIPPED, classify("OK"));
        assertEquals(AnswerCategory.SKIPPED, classify("下一题"));
        assertEquals(AnswerCategory.SKIPPED, classify("明白了，继续"));
        assertEquals(AnswerCategory.SKIPPED, classify("。。。"));
        assertEquals(AnswerCategory.SKIPPED, classify("666"));
    }

    @Test
    void evadingAnswersAreDetected() {
        assertEquals(AnswerCategory.EVADING, classify("这题太简单了"));
        assertEquals(AnswerCategory.EVADING, classify("太基础了，换一道"));
        assertEquals(AnswerCategory.EVADING, classify("难度太低，来个难的"));
    }

    @Test
    void shortQuestionsAreNotAnswers() {
        assertEquals(AnswerCategory.QUESTION, classify("什么是JVM？"));
        assertEquals(AnswerCategory.QUESTION, classify("请问可以再说一遍题目吗"));
        assertEquals(AnswerCategory.QUESTION, classify("为什么？"));
    }

    @Test
    void substantiveAnswersCountAsAnswered() {
        assertEquals(AnswerCategory.ANSWERED, classify(
                "HashMap底层是数组加链表和红黑树，put时通过hash定位桶，冲突超过8个转红黑树，扩容是2倍容量"));
        assertEquals(AnswerCategory.ANSWERED, classify("归并排序")); // 短但具体的技术答案
        assertEquals(AnswerCategory.ANSWERED, classify("volatile保证可见性和禁止指令重排"));
    }

    @Test
    void longAnswersAreNotMisclassifiedByKeywords() {
        // 长回答即使包含"解释/为什么/不太"等词，也不应被误判为提问或跳过
        assertEquals(AnswerCategory.ANSWERED, classify(
                "我解释一下我的思路：先构建索引，然后用队列做层序遍历。之所以选择B+树是因为它的叶子节点形成有序链表，范围查询效率更高，具体原因可以结合磁盘IO分析。"));
        assertEquals(AnswerCategory.ANSWERED, classify(
                "这块我之前项目中用过，虽然对底层原理不太熟悉，但实际使用时我们通过注解@EnableAsync开启，然后自定义了线程池来隔离任务。"));
    }

    @Test
    void codeSubmissionsAreCountedSeparately() {
        assertEquals(AnswerCategory.CODE, InterviewAgentService.classifyUserAnswer(
                "public class Main { public static void main(String[] args) {} }", true));
    }
}
