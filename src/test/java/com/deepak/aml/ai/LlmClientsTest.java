package com.deepak.aml.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import com.sun.net.httpserver.HttpServer;

/** Checks both clients against a tiny fake HTTP server that answers in each provider's format. */
class LlmClientsTest {

    private HttpServer server;

    private String start(String path, int status, String json, AtomicReference<com.sun.net.httpserver.HttpExchange> seen)
            throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext(path, exchange -> {
            exchange.getRequestBody().readAllBytes();
            if (seen != null) {
                seen.set(exchange);
            }
            byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.start();
        return "http://127.0.0.1:" + server.getAddress().getPort();
    }

    @AfterEach
    void stop() {
        if (server != null) {
            server.stop(0);
        }
    }

    @Test
    void ollamaClientReadsMessageContent() throws Exception {
        String url = start("/api/chat", 200,
                "{\"model\":\"m\",\"message\":{\"role\":\"assistant\",\"content\":\"hello from ollama\"},\"done\":true}", null);
        OllamaClient client = new OllamaClient(url, "m", 0.2, 100, Duration.ofSeconds(5));
        assertEquals("hello from ollama", client.complete("sys", "user").text());
        assertEquals("ollama", client.provider());
    }

    @Test
    void ollamaClientTurnsErrorsIntoLlmUnavailable() throws Exception {
        String url = start("/api/chat", 404, "{\"error\":\"model not found\"}", null);
        OllamaClient client = new OllamaClient(url, "missing", 0.2, 100, Duration.ofSeconds(5));
        LlmUnavailableException e = assertThrows(LlmUnavailableException.class, () -> client.complete("s", "u"));
        assertTrue(e.getMessage().contains("missing"));
    }

    @Test
    void ollamaClientTurnsConnectionRefusedIntoLlmUnavailable() {
        OllamaClient client = new OllamaClient("http://127.0.0.1:1", "m", 0.2, 100, Duration.ofSeconds(2));
        assertThrows(LlmUnavailableException.class, () -> client.complete("s", "u"));
    }

    @Test
    void anthropicClientJoinsTextBlocksAndSendsHeaders() throws Exception {
        AtomicReference<com.sun.net.httpserver.HttpExchange> seen = new AtomicReference<>();
        String url = start("/v1/messages", 200,
                "{\"content\":[{\"type\":\"text\",\"text\":\"part one \"},{\"type\":\"text\",\"text\":\"part two\"}]}", seen);
        AnthropicClient client = new AnthropicClient(url, "m", "secret-key", 0.2, 100, Duration.ofSeconds(5));
        assertEquals("part one part two", client.complete("sys", "user").text());
        assertEquals("secret-key", seen.get().getRequestHeaders().getFirst("x-api-key"));
        assertEquals("2023-06-01", seen.get().getRequestHeaders().getFirst("anthropic-version"));
    }

    @Test
    void anthropicClientRefusesToStartWithoutApiKey() {
        assertThrows(IllegalStateException.class,
                () -> new AnthropicClient("http://localhost", "m", "", 0.2, 100, Duration.ofSeconds(5)));
    }
}
