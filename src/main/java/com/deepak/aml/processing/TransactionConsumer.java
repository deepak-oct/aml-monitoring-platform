package com.deepak.aml.processing;

import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

import com.deepak.aml.domain.TransactionEvent;
import com.deepak.aml.messaging.TransactionProducer;

@Component
public class TransactionConsumer {

    private final TransactionProcessor processor;

    public TransactionConsumer(TransactionProcessor processor) {
        this.processor = processor;
    }

    /** 3 threads for the 3 partitions. Events of one account always reach the same thread, in order. */
    @KafkaListener(topics = TransactionProducer.TOPIC, concurrency = "3")
    public void onMessage(TransactionEvent event) {
        processor.process(event);
    }
}
