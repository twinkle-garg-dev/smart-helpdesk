package com.smarthelpdesk.testsupport;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.test.context.DynamicPropertyRegistrar;

/**
 * A throwaway Kafka broker for tests (the same image as docker-compose.yml) and the property that points the
 * application at it. Lives outside com.smarthelpdesk.ticket on purpose, so a second application started inside a
 * test (the restart test) does not component-scan it by accident.
 */
@TestConfiguration(proxyBeanMethods = false)
public class KafkaTestConfig {

    @Bean
    ApacheKafkaContainer kafka() {
        return new ApacheKafkaContainer("apache/kafka:3.9.0");
    }

    @Bean
    DynamicPropertyRegistrar kafkaBootstrapServers(ApacheKafkaContainer kafka) {
        return registry -> registry.add("spring.kafka.bootstrap-servers", kafka::getBootstrapServers);
    }
}
