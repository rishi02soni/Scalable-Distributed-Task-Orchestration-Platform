package com.jobprocessing.config;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.*;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.FixedBackOff;

@Configuration
public class KafkaConfig {
    @Bean(destroyMethod = "close")
    org.apache.kafka.clients.admin.Admin brokerAdmin(org.springframework.kafka.core.KafkaAdmin config) {
        return org.apache.kafka.clients.admin.Admin.create(config.getConfigurationProperties());
    }

    @Bean
    NewTopic jobs(@Value("${app.queue.stream-name}") String topic,
                  @Value("${app.queue.replicas:1}") int replicas) {
        return TopicBuilder.name(topic).partitions(60).replicas(replicas).build();
    }

    @Bean
    NewTopic failedJobs(@Value("${app.queue.dlq-stream-name}") String topic,
                        @Value("${app.queue.replicas:1}") int replicas) {
        return TopicBuilder.name(topic).partitions(6).replicas(replicas).build();
    }

    @Bean
    DefaultErrorHandler infrastructureErrors() {
        return new DefaultErrorHandler(new FixedBackOff(2000, FixedBackOff.UNLIMITED_ATTEMPTS));
    }
}
