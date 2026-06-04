package com.interview.coach.agent;

import dev.langchain4j.model.openai.OpenAiChatModel;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

@Configuration
@ConditionalOnProperty(prefix = "agent", name = "enabled", havingValue = "true")
public class AgentConfig {

    @Value("${agent.base-url}")
    private String baseUrl;

    @Value("${agent.api-key}")
    private String apiKey;

    @Value("${agent.model-name}")
    private String modelName;

    @Value("${agent.temperature}")
    private double temperature;

    @Value("${agent.timeout-seconds:60}")
    private int timeoutSeconds;

    @Bean
    public OpenAiChatModel openAiChatModel() {
        return OpenAiChatModel.builder()
                .baseUrl(baseUrl)
                .apiKey(apiKey)
                .modelName(modelName)
                .temperature(temperature)
                .timeout(Duration.ofSeconds(timeoutSeconds))
                .build();
    }
}
