package com.deepak.aml.ai;

import java.time.Duration;
import java.util.List;
import java.util.Map;

import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import com.fasterxml.jackson.databind.JsonNode;

/** Talks to a local Ollama server (https://ollama.com). No API key, nothing leaves the machine. */
public class OllamaClient implements LlmClient {

    private final RestClient http;
    private final String model;
    private final double temperature;
    private final int maxTokens;

    public OllamaClient(String baseUrl, String model, double temperature, int maxTokens, Duration timeout) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(5_000);
        factory.setReadTimeout((int) timeout.toMillis());
        this.http = RestClient.builder().baseUrl(baseUrl).requestFactory(factory).build();
        this.model = model;
        this.temperature = temperature;
        this.maxTokens = maxTokens;
    }

    @Override
    public String provider() {
        return "ollama";
    }

    @Override
    public String model() {
        return model;
    }

    @Override
    public LlmResponse complete(String systemPrompt, String userPrompt) {
        Map<String, Object> body = Map.of(
                "model", model,
                "stream", false,
                "messages", List.of(
                        Map.of("role", "system", "content", systemPrompt),
                        Map.of("role", "user", "content", userPrompt)),
                "options", Map.of("temperature", temperature, "num_predict", maxTokens));
        try {
            JsonNode node = http.post().uri("/api/chat").contentType(MediaType.APPLICATION_JSON).body(body)
                    .retrieve().body(JsonNode.class);
            String text = node == null ? "" : node.path("message").path("content").asText("");
            return new LlmResponse(text, model);
        } catch (RestClientException e) {
            throw new LlmUnavailableException("Ollama request failed (is Ollama running and is model '" + model
                    + "' pulled?): " + e.getMessage(), e);
        }
    }
}
