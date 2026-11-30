package com.deepak.aml.api;

import java.time.Instant;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.stream.Collectors;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.deepak.aml.domain.Scenario;
import com.deepak.aml.domain.TransactionEvent;
import com.deepak.aml.generator.TransactionGenerator;
import com.deepak.aml.messaging.TransactionProducer;

@RestController
@RequestMapping("/api/generator")
public class GeneratorController {

    private static final int MAX_EVENTS = 10_000;

    private final TransactionGenerator generator;
    private final TransactionProducer producer;

    public GeneratorController(TransactionGenerator generator, TransactionProducer producer) {
        this.generator = generator;
        this.producer = producer;
    }

    public record RunResult(int sent, Map<Scenario, Long> byScenario) {
    }

    /** Example: POST /api/generator/run?events=200&seed=7 (same seed = same data). */
    @PostMapping("/run")
    public RunResult run(@RequestParam(defaultValue = "100") int events,
            @RequestParam(required = false) Long seed) {
        int count = Math.max(1, Math.min(events, MAX_EVENTS));
        Random rnd = seed == null ? new Random() : new Random(seed);

        List<TransactionEvent> batch = generator.generate(count, rnd, Instant.now());
        batch.forEach(producer::send);
        producer.flush();

        Map<Scenario, Long> byScenario = batch.stream().collect(Collectors.groupingBy(
                TransactionEvent::scenario, () -> new EnumMap<>(Scenario.class), Collectors.counting()));
        return new RunResult(batch.size(), byScenario);
    }
}
