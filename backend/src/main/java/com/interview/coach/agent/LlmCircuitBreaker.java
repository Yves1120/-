package com.interview.coach.agent;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

/**
 * LLM调用熔断器
 * 三种状态：CLOSED(正常) → OPEN(熔断) → HALF_OPEN(半开探测)
 * 当连续失败次数超过阈值时熔断，直接拒绝请求，避免线程积压
 */
@Slf4j
@Component
public class LlmCircuitBreaker {

    public enum State { CLOSED, OPEN, HALF_OPEN }

    private final AtomicReference<State> state = new AtomicReference<>(State.CLOSED);
    private final AtomicInteger failureCount = new AtomicInteger(0);
    private final AtomicInteger successCount = new AtomicInteger(0);
    private final AtomicLong lastFailureTime = new AtomicLong(0);
    private final AtomicLong circuitOpenTime = new AtomicLong(0);
    private final AtomicInteger halfOpenProbes = new AtomicInteger(0);

    // 连续失败5次触发熔断
    private static final int FAILURE_THRESHOLD = 5;
    // 熔断持续30秒后进入半开状态
    private static final long OPEN_DURATION_MS = 30_000L;
    // 半开状态下连续2次成功则恢复
    private static final int HALF_OPEN_SUCCESS_THRESHOLD = 2;
    // 半开状态最大并发探针数。设为 2 是因为一次对话会嵌套调用两次 allowRequest
    // （callWithTools 循环级守卫 + 重试级守卫），单个线程最多同时持有 2 个探针名额
    private static final int MAX_HALF_OPEN_PROBES = 2;

    /**
     * 检查是否允许请求通过
     * CLOSED: 允许
     * OPEN: 拒绝，检查是否超过冷却时间可转HALF_OPEN
     * HALF_OPEN: 允许（探测），但限制并发探针数，避免恢复期流量冲垮下游
     */
    public boolean allowRequest() {
        State current = state.get();

        switch (current) {
            case CLOSED:
                return true;
            case OPEN:
                // 检查是否超过冷却时间
                if (System.currentTimeMillis() - circuitOpenTime.get() >= OPEN_DURATION_MS) {
                    if (state.compareAndSet(State.OPEN, State.HALF_OPEN)) {
                        successCount.set(0);
                        // 竞争到状态切换的线程自身成为一个探针，占用唯一名额
                        halfOpenProbes.set(1);
                        log.info("[熔断器] 熔断冷却结束，进入半开状态，允许探测请求");
                        return true;
                    }
                    // 其他线程已完成切换，按半开逻辑处理
                    return tryAcquireProbe();
                }
                return false;
            case HALF_OPEN:
                return tryAcquireProbe();
            default:
                return false;
        }
    }

    private boolean tryAcquireProbe() {
        if (halfOpenProbes.incrementAndGet() > MAX_HALF_OPEN_PROBES) {
            halfOpenProbes.decrementAndGet();
            return false;
        }
        return true;
    }

    private void releaseProbe() {
        halfOpenProbes.updateAndGet(v -> Math.max(0, v - 1));
    }

    /**
     * 记录成功调用
     */
    public synchronized void recordSuccess() {
        releaseProbe();
        State current = state.get();
        if (current == State.HALF_OPEN) {
            int successes = successCount.incrementAndGet();
            if (successes >= HALF_OPEN_SUCCESS_THRESHOLD) {
                if (state.compareAndSet(State.HALF_OPEN, State.CLOSED)) {
                    failureCount.set(0);
                    log.info("[熔断器] 探测成功，恢复为CLOSED状态");
                }
            }
        } else if (current == State.CLOSED) {
            failureCount.set(0);
        }
    }

    /**
     * 记录失败调用
     */
    public synchronized void recordFailure() {
        releaseProbe();
        lastFailureTime.set(System.currentTimeMillis());
        State current = state.get();

        if (current == State.HALF_OPEN) {
            if (state.compareAndSet(State.HALF_OPEN, State.OPEN)) {
                circuitOpenTime.set(System.currentTimeMillis());
                log.warn("[熔断器] 半开探测失败，重新进入OPEN状态");
            }
        } else if (current == State.CLOSED) {
            int failures = failureCount.incrementAndGet();
            if (failures >= FAILURE_THRESHOLD) {
                if (state.compareAndSet(State.CLOSED, State.OPEN)) {
                    circuitOpenTime.set(System.currentTimeMillis());
                    log.warn("[熔断器] 连续失败{}次，触发熔断！进入OPEN状态", failures);
                }
            }
        }
    }

    /**
     * 获取熔断降级回复
     */
    public String getFallbackResponse() {
        State current = state.get();
        long openDuration = (System.currentTimeMillis() - circuitOpenTime.get()) / 1000;
        if (current == State.OPEN) {
            return "AI服务当前负载较高，暂时无法响应，请等待约" + Math.max(1, (OPEN_DURATION_MS / 1000 - openDuration)) + "秒后重试。";
        }
        return "AI服务暂时不可用，请稍后重试。";
    }

    public State getState() {
        return state.get();
    }

    public int getFailureCount() {
        return failureCount.get();
    }

    /**
     * 重置熔断器（用于测试或手动恢复）
     */
    public void reset() {
        state.set(State.CLOSED);
        failureCount.set(0);
        successCount.set(0);
        halfOpenProbes.set(0);
        log.info("[熔断器] 已重置为CLOSED状态");
    }
}
