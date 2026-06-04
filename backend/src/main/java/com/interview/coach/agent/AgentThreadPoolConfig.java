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
            log.warn("Agent线程池已满，降级为调用者线程执行。活跃={}, 队列={}",
                    executor.getActiveCount(), executor.getQueue().size());
            if (!executor.isShutdown()) {
                r.run();
            }
        };
    }
}
