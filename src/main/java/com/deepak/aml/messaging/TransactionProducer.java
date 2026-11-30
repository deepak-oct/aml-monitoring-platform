package com.deepak.aml.messaging;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;

import com.deepak.aml.domain.TransactionEvent;

@Service
public class TransactionProducer {

    public static final String TOPIC = "transactions";

    private static final Logger log = LoggerFactory.getLogger(TransactionProducer.class);

    private final KafkaTemplate<String, TransactionEvent> kafkaTemplate;

    public TransactionProducer(KafkaTemplate<String, TransactionEvent> kafkaTemplate) {
        this.kafkaTemplate = kafkaTemplate;
    }

    /**
     * The key is the account IBAN. Kafka sends the same key to the same partition,
     * so all events of one account stay in order. Rules that look at an account's
     * recent history depend on that.
     */
    public void send(TransactionEvent event) {
        kafkaTemplate.send(TOPIC, event.accountIban(), event).whenComplete((result, ex) -> {
            if (ex != null) {
                log.error("Failed to publish transaction {}", event.id(), ex);
            }
        });
    }

    public void flush() {
        kafkaTemplate.flush();
    }
}
