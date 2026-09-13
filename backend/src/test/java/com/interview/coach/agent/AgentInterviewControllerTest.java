package com.interview.coach.agent;

import com.interview.coach.common.Result;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.Map;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.Mockito.mock;

class AgentInterviewControllerTest {

    private final Executor rejectingExecutor = task -> {
        throw new RejectedExecutionException("full");
    };
    private final AgentInterviewController controller =
            new AgentInterviewController(mock(InterviewAgentService.class), rejectingExecutor);

    @AfterEach
    void clearAuthentication() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void finishReturnsBusyResponseWhenExecutorRejects() {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(1L, null));

        Result<Map<String, Object>> response = controller.finishInterview(Map.of("sessionId", 75L)).join();

        assertEquals(500, response.getCode());
        assertEquals("AI面试服务当前繁忙，请稍后重试", response.getMessage());
    }

    @Test
    void streamReturns503WhenExecutorRejects() {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(1L, null));

        ResponseEntity<SseEmitter> response = controller.chatStream(
                Map.of("sessionId", 75L, "message", "test"));

        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, response.getStatusCode());
    }

    @Test
    void historyRequiresAuthentication() {
        Result<Map<String, Object>> response = controller.getHistory(75L);

        assertNotNull(response);
        assertEquals(401, response.getCode());
    }
}
