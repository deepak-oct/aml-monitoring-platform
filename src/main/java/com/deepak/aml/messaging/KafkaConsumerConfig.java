package com.deepak.aml.messaging;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.common.serialization.ByteArraySerializer;
import org.apache.kafka.common.serialization.StringSerializer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.core.DefaultKafkaProducerFactory;
import org.springframework.kafka.core.KafkaOperations;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.FixedBackOff;

import com.deepak.aml.domain.TransactionEvent;

@Configuration
public class KafkaConsumerConfig {

    /**
     * Failed messages are retried 3 times, one second apart, then published to
     * "transactions.DLT" so the main topic never gets stuck on one bad message.
     * Two templates are needed: unreadable messages (bad JSON) are republished as raw
     * bytes, readable ones that failed in our code are republished as JSON.
     * Spring Boot automatically uses this error handler for @KafkaListener methods.
     */
    @Bean
    DefaultErrorHandler kafkaErrorHandler(
            KafkaTemplate<String, TransactionEvent> jsonTemplate,
            @Value("${spring.kafka.bootstrap-servers}") String bootstrapServers) {

        Map<String, Object> props = new HashMap<>();
        props.put(ProducerConfig.BOOTSTRAP_SERVERS_CONFIG, bootstrapServers);
        KafkaTemplate<String, byte[]> bytesTemplate = new KafkaTemplate<>(
                new DefaultKafkaProducerFactory<>(props, new StringSerializer(), new ByteArraySerializer()));

        Map<Class<?>, KafkaOperations<?, ?>> templates = new LinkedHashMap<>();
        templates.put(byte[].class, bytesTemplate);
        templates.put(TransactionEvent.class, jsonTemplate);

        return new DefaultErrorHandler(new DeadLetterPublishingRecoverer(templates), new FixedBackOff(1000L, 3L));
    }
}
