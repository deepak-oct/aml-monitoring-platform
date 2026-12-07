package com.deepak.aml.ai;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "aml.ai")
public record AiProperties(String provider, double temperature, int maxTokens, Ollama ollama, Anthropic anthropic) {

    public record Ollama(String baseUrl, String model, int timeoutSeconds) {
    }

    public record Anthropic(String baseUrl, String model, String apiKey, int timeoutSeconds) {
    }
}
