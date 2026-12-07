package com.deepak.aml.ai;

import java.time.Duration;
import java.util.List;
import java.util.Map;

import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import com.fasterxml.jackson.databind.JsonNode;

/** Talks to the Anthropic Messages API. Needs an API key in the ANTHROPIC_API_KEY environment variable. */
public class AnthropicClient implements LlmClient {

    private final RestClient http;
    private final String model;
    private final double temperature;
    private final int maxTokens;

    public AnthropicClient(String baseUrl, String model, String apiKey, double temperature, int maxTokens,
            Duration timeout) {
        if (apiKey == null || apiKey.isBlank()) {
            throw new IllegalStateException(
                    "aml.ai.provider=anthropic needs an API key. Set the ANTHROPIC_API_KEY environment variable.");
        }
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(5_000);
        factory.setReadTimeout((int) timeout.toMillis());
        this.http = RestClient.builder().baseUrl(baseUrl).requestFactory(factory)
                .defaultHeader("x-api-key", apiKey)
                .defaultHeader("anthropic-version", "2023-06-01")
                .build();
        this.model = model;
        this.temperature = temperature;
        this.maxTokens = maxTokens;
    }

    @Override
    public String provider() {
        return "anthropic";
    }

    @Override
    public String model() {
        return model;
    }

    @Override
    public LlmResponse complete(String systemPrompt, String userPrompt) {
        Map<String, Object> body = Map.of(
                "model", model,
                "max_tokens", maxTokens,
                "temperature", temperature,
                "system", systemPrompt,
                "messages", List.of(Map.of("role", "user", "content", userPrompt)));
        try {
            JsonNode node = http.post().uri("/v1/messages").contentType(MediaType.APPLICATION_JSON).body(body)
                    .retrieve().body(JsonNode.class);
            StringBuilder text = new StringBuilder();
            if (node != null) {
                for (JsonNode block : node.path("content")) {
                    if ("text".equals(block.path("type").asText())) {
                        text.append(block.path("text").asText(""));
                    }
                }
            }
            return new LlmResponse(text.toString(), model);
        } catch (RestClientException e) {
            // The message never contains the API key (it is only sent as a header).
            throw new LlmUnavailableException("Anthropic request failed: " + e.getMessage(), e);
        }
    }
}
