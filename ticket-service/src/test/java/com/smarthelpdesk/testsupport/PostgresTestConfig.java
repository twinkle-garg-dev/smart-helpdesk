package com.smarthelpdesk.testsupport;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.containers.PostgreSQLContainer;

/**
 * Starts one PostgreSQL container for the tests. {@code @ServiceConnection} makes Spring Boot point
 * the datasource at it automatically, so no URL or password is configured for tests.
 * Version matches the local Supabase database (major_version = 17 in supabase/config.jsonc).
 */
@TestConfiguration(proxyBeanMethods = false)
public class PostgresTestConfig {

    @Bean
    @ServiceConnection
    PostgreSQLContainer<?> postgres() {
        return new PostgreSQLContainer<>("postgres:17-alpine");
    }
}
