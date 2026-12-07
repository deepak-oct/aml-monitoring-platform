package com.deepak.aml.ai;

/** One language model behind a simple interface, so providers can be swapped by configuration. */
public interface LlmClient {

    record LlmResponse(String text, String model) {
    }

    String provider();

    String model();

    /** @throws LlmUnavailableException if the provider cannot be reached or returns an error */
    LlmResponse complete(String systemPrompt, String userPrompt);
}
