package com.mousa.recleagueapp;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * V2 adds the waitlist to databases that already have signups. Before it, a match could
 * only hold 16 (the API refused the 17th), but rows inserted by hand could exceed that,
 * so the migration has to rank existing signups and waitlist the overflow.
 */
@Testcontainers(disabledWithoutDocker = true)
class WaitlistMigrationTest {

    @Container
    static final PostgreSQLContainer<?> db = new PostgreSQLContainer<>("postgres:17-alpine");

    @Test
    void existingSignupsAreConfirmedInOrderAndOverflowIsWaitlisted() throws Exception {
        flyway("1").migrate();

        try (Connection c = connect(); Statement st = c.createStatement()) {
            st.execute("INSERT INTO matches (id, match_date) VALUES (1, now())");
            for (int i = 1; i <= 18; i++) {
                st.execute("INSERT INTO players (id, name) VALUES (" + i + ", 'P" + i + "')");
                // Signed up one minute apart; player 18 has no timestamp at all.
                String at = i == 18 ? "NULL" : "now() - interval '" + (100 - i) + " minutes'";
                st.execute("INSERT INTO match_signups (match_id, player_id, signed_up_at) VALUES (1, " + i + ", " + at + ")");
            }
        }

        flyway(null).migrate();

        try (Connection c = connect(); Statement st = c.createStatement()) {
            ResultSet rs = st.executeQuery(
                    "SELECT player_id, status FROM match_signups ORDER BY signed_up_at, id");
            List<String> rows = new ArrayList<>();
            while (rs.next()) rows.add(rs.getInt(1) + ":" + rs.getString(2));

            assertThat(rows).hasSize(18);
            assertThat(rows.subList(0, 16)).allMatch(r -> r.endsWith(":CONFIRMED"));
            assertThat(rows.subList(16, 18)).containsExactly("17:WAITLISTED", "18:WAITLISTED");

            ResultSet cap = st.executeQuery("SELECT capacity FROM matches WHERE id = 1");
            cap.next();
            assertThat(cap.getInt(1)).isEqualTo(16);
        }
    }

    private Flyway flyway(String target) {
        var config = Flyway.configure().dataSource(db.getJdbcUrl(), db.getUsername(), db.getPassword());
        if (target != null) config.target(target);
        return config.load();
    }

    private Connection connect() throws Exception {
        return DriverManager.getConnection(db.getJdbcUrl(), db.getUsername(), db.getPassword());
    }
}
