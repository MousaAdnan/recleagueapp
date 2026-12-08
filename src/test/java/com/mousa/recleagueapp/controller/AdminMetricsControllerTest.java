package com.mousa.recleagueapp.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.mousa.recleagueapp.model.Match;
import com.mousa.recleagueapp.model.Player;
import com.mousa.recleagueapp.repository.*;
import com.mousa.recleagueapp.support.PostgresTestcontainer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import static com.mousa.recleagueapp.support.Auth.organizer;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Drives real activity through the API, then checks the metrics count exactly that. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(PostgresTestcontainer.class)
@Testcontainers(disabledWithoutDocker = true)
class AdminMetricsControllerTest {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired MatchRepository matches;
    @Autowired PlayerRepository players;
    @Autowired MatchSignupRepository signups;
    @Autowired MatchPlayerStatsRepository stats;
    @Autowired AuditEventRepository events;

    @BeforeEach
    void clean() {
        signups.deleteAll();
        stats.deleteAll();
        matches.deleteAll();
        players.deleteAll();
        events.deleteAll();
    }

    @Test
    void organizersOnly() throws Exception {
        mvc.perform(get("/admin/metrics")).andExpect(status().isUnauthorized());
        mvc.perform(get("/admin/metrics").with(organizer())).andExpect(status().isOk());
    }

    @Test
    void countsWhatActuallyHappened() throws Exception {
        Match m = new Match();
        m.setStartTime(LocalDate.now().atTime(18, 0));
        m.setCapacity(2);
        long matchId = matches.save(m).getId();

        Match other = new Match(); // a match outside the queried range
        other.setStartTime(LocalDateTime.now().minusYears(3));
        matches.save(other);

        List<Player> p = new ArrayList<>();
        for (int i = 1; i <= 5; i++) p.add(players.save(new Player("P" + i)));

        // Three players sign themselves up (third is waitlisted), the organizer adds a fourth.
        String firstToken = null;
        for (int i = 0; i < 3; i++) {
            String body = mvc.perform(post("/matches/{id}/signups", matchId)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"playerId\":" + p.get(i).getId() + "}"))
                    .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
            if (i == 0) firstToken = json.readTree(body).get("cancelToken").asText();
        }
        mvc.perform(post("/matches/{id}/signups", matchId).with(organizer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"playerId\":" + p.get(3).getId() + "}"))
                .andExpect(status().isCreated());

        // P1 drops out themselves: P3 is promoted automatically.
        mvc.perform(delete("/matches/{m}/signups/{p}", matchId, p.get(0).getId())
                        .header("X-Signup-Token", firstToken))
                .andExpect(status().isOk());

        mvc.perform(post("/matches/{id}/fair-teams", matchId).with(organizer())).andExpect(status().isOk());

        int year = LocalDate.now().getYear();
        mvc.perform(get("/admin/metrics").with(organizer())
                        .param("from", year + "-01-01").param("to", year + "-12-31"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.players.total").value(5))
                .andExpect(jsonPath("$.players.active").value(3))
                .andExpect(jsonPath("$.matches.inRange").value(1))
                .andExpect(jsonPath("$.matches.withSignups").value(1))
                .andExpect(jsonPath("$.signups.total").value(3))
                .andExpect(jsonPath("$.signups.confirmed").value(2))
                .andExpect(jsonPath("$.signups.waitlisted").value(1))
                .andExpect(jsonPath("$.signups.averagePerMatch").value(3.0))
                .andExpect(jsonPath("$.activity.signups").value(4))
                .andExpect(jsonPath("$.activity.selfServiceSignups").value(3))
                .andExpect(jsonPath("$.activity.organizerSignups").value(1))
                .andExpect(jsonPath("$.activity.waitlistJoins").value(2))
                .andExpect(jsonPath("$.activity.autoPromotions").value(1))
                .andExpect(jsonPath("$.activity.withdrawals").value(1))
                .andExpect(jsonPath("$.activity.selfServiceWithdrawals").value(1))
                .andExpect(jsonPath("$.activity.teamsGenerated").value(1))
                .andExpect(jsonPath("$.trackingSince").isNotEmpty());
    }

    @Test
    void rejectsBackwardsRanges() throws Exception {
        mvc.perform(get("/admin/metrics").with(organizer()).param("from", "2026-05-01").param("to", "2026-01-01"))
                .andExpect(status().isBadRequest());
    }
}
