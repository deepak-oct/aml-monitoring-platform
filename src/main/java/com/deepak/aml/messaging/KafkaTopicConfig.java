package com.deepak.aml.messaging;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;

@Configuration
public class KafkaTopicConfig {

    /** 3 partitions so we can scale consumers later; 1 replica because dev has one broker. */
    @Bean
    NewTopic transactionsTopic() {
        return TopicBuilder.name(TransactionProducer.TOPIC)
                .partitions(3)
                .replicas(1)
                .build();
    }

    /** Dead-letter topic: same partition count, because failed records keep their partition number. */
    @Bean
    NewTopic transactionsDeadLetterTopic() {
        return TopicBuilder.name(TransactionProducer.TOPIC + ".DLT")
                .partitions(3)
                .replicas(1)
                .build();
    }
}
