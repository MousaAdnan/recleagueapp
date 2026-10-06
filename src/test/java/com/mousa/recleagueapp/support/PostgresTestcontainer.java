package com.mousa.recleagueapp.support;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.containers.PostgreSQLContainer;

/**
 * A real Postgres for database tests, shared across the test run. Import it with
 * {@code @Import(PostgresTestcontainer.class)}; tests that use it should also carry
 * {@code @Testcontainers(disabledWithoutDocker = true)} so they skip cleanly on a
 * machine without Docker.
 */
@TestConfiguration(proxyBeanMethods = false)
public class PostgresTestcontainer {

    @Bean
    @ServiceConnection
    PostgreSQLContainer<?> postgres() {
        return new PostgreSQLContainer<>("postgres:17-alpine");
    }
}
