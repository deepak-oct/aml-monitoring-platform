package com.deepak.aml.ai;

import java.time.Duration;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Picks the model provider from the property aml.ai.provider (ollama or anthropic). */
@Configuration
@EnableConfigurationProperties(AiProperties.class)
public class AiConfig {

    @Bean
    @ConditionalOnProperty(name = "aml.ai.provider", havingValue = "ollama", matchIfMissing = true)
    LlmClient ollamaClient(AiProperties p) {
        return new OllamaClient(p.ollama().baseUrl(), p.ollama().model(), p.temperature(), p.maxTokens(),
                Duration.ofSeconds(p.ollama().timeoutSeconds()));
    }

    @Bean
    @ConditionalOnProperty(name = "aml.ai.provider", havingValue = "anthropic")
    LlmClient anthropicClient(AiProperties p) {
        return new AnthropicClient(p.anthropic().baseUrl(), p.anthropic().model(), p.anthropic().apiKey(),
                p.temperature(), p.maxTokens(), Duration.ofSeconds(p.anthropic().timeoutSeconds()));
    }
}
