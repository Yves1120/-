package com.interview.coach.agent;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.RejectedExecutionHandler;
import java.util.concurrent.ThreadPoolExecutor;

@Slf4j
@Configuration
@ConditionalOnProperty(prefix = "agent", name = "enabled", havingValue = "true")
public class AgentThreadPoolConfig {

    @Value("${agent.thread-pool.core-size:10}")
    private int coreSize;

    @Value("${agent.thread-pool.max-size:50}")
    private int maxSize;

    @Value("${agent.thread-pool.queue-capacity:100}")
    private int queueCapacity;

    @Value("${agent.thread-pool.keep-alive-seconds:60}")
    private int keepAliveSeconds;

    @Bean("agentExecutor")
    public ThreadPoolTaskExecutor agentExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(coreSize);
        executor.setMaxPoolSize(maxSize);
        executor.setQueueCapacity(queueCapacity);
        executor.setKeepAliveSeconds(keepAliveSeconds);
        executor.setThreadNamePrefix("agent-");
        executor.setRejectedExecutionHandler(rejectedExecutionHandler());
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(30);
        executor.initialize();
        log.info("Agent线程池初始化完成: core={}, max={}, queue={}", coreSize, maxSize, queueCapacity);
        return executor;
    }

    private RejectedExecutionHandler rejectedExecutionHandler() {
        return (Runnable r, ThreadPoolExecutor executor) -> {
            log.warn("Agent线程池已满，拒绝新任务。活跃={}, 队列={}, 拒绝策略=AbortPolicy",
                    executor.getActiveCount(), executor.getQueue().size());
            // 不再使用CallerRunsPolicy，避免阻塞Tomcat线程
            // 直接抛出RejectedExecutionException，由Controller层的exceptionally处理
            throw new java.util.concurrent.RejectedExecutionException(
                    "AI面试服务当前繁忙，请稍后重试。活跃线程=" + executor.getActiveCount() +
                    "，队列任务=" + executor.getQueue().size());
        };
    }
}
