package com.mousa.recleagueapp;

import com.mousa.recleagueapp.support.PostgresTestcontainer;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.testcontainers.junit.jupiter.Testcontainers;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Boots the whole app against a fresh Postgres. Flyway builds the schema and Hibernate
 * runs with ddl-auto=validate, so this fails if an entity drifts from the migrations.
 */
@SpringBootTest
@Import(PostgresTestcontainer.class)
@Testcontainers(disabledWithoutDocker = true)
class FlywaySchemaTest {

    @Autowired
    Flyway flyway;

    @Test
    void migrationsApplyAndMatchTheEntities() {
        assertThat(flyway.info().pending()).isEmpty();
        assertThat(flyway.info().applied()).isNotEmpty();
    }
}
