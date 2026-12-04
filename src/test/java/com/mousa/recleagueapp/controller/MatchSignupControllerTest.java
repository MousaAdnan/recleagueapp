package com.mousa.recleagueapp.controller;

import com.mousa.recleagueapp.model.Match;
import com.mousa.recleagueapp.model.Player;
import com.mousa.recleagueapp.repository.MatchPlayerStatsRepository;
import com.mousa.recleagueapp.repository.MatchRepository;
import com.mousa.recleagueapp.repository.MatchSignupRepository;
import com.mousa.recleagueapp.repository.PlayerRepository;
import com.mousa.recleagueapp.support.PostgresTestcontainer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.containsString;
import static com.mousa.recleagueapp.support.Auth.organizer;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Import(PostgresTestcontainer.class)
@Testcontainers(disabledWithoutDocker = true)
class MatchSignupControllerTest {

    @Autowired MockMvc mvc;
    @Autowired MatchRepository matches;
    @Autowired PlayerRepository players;
    @Autowired MatchSignupRepository signups;
    @Autowired MatchPlayerStatsRepository stats;

    Match match;
    List<Player> p;

    @BeforeEach
    void setUp() {
        signups.deleteAll();
        stats.deleteAll();
        matches.deleteAll();
        players.deleteAll();

        Match m = new Match();
        m.setStartTime(LocalDateTime.now().plusDays(2));
        m.setCapacity(2);
        match = matches.save(m);
        p = new ArrayList<>();
        for (int i = 1; i <= 3; i++) p.add(players.save(new Player("P" + i)));
    }

    @Test
    void fullMatchWaitlistsInsteadOfRejecting() throws Exception {
        signUp(p.get(0)).andExpect(status().isCreated()).andExpect(jsonPath("$.status").value("CONFIRMED"));
        signUp(p.get(1)).andExpect(status().isCreated());
        signUp(p.get(2)).andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("WAITLISTED"))
                .andExpect(jsonPath("$.waitlistPosition").value(1));

        mvc.perform(get("/matches/{id}/signups", match.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(3)))
                .andExpect(jsonPath("$[2].player.name").value("P3"))
                .andExpect(jsonPath("$[2].waitlistPosition").value(1));
    }

    @Test
    void duplicateSignupIs409WithAReadableMessage() throws Exception {
        signUp(p.get(0)).andExpect(status().isCreated());
        signUp(p.get(0)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.message", containsString("already signed up")));
    }

    @Test
    void withdrawingReturnsWhoWasPromoted() throws Exception {
        for (Player player : p) signUp(player);

        mvc.perform(delete("/matches/{m}/signups/{p}", match.getId(), p.get(1).getId()).with(organizer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.removed.player.name").value("P2"))
                .andExpect(jsonPath("$.promoted", hasSize(1)))
                .andExpect(jsonPath("$.promoted[0].player.name").value("P3"))
                .andExpect(jsonPath("$.promoted[0].status").value("CONFIRMED"));
    }

    @Test
    void fairTeamsUseOnlyConfirmedPlayers() throws Exception {
        for (Player player : p) signUp(player); // P3 waitlisted

        mvc.perform(post("/matches/{id}/fair-teams", match.getId()).with(organizer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.teamA", hasSize(1)))
                .andExpect(jsonPath("$.teamB", hasSize(1)))
                .andExpect(jsonPath("$.teamA[?(@.name == 'P3')]").isEmpty())
                .andExpect(jsonPath("$.teamB[?(@.name == 'P3')]").isEmpty());
    }

    @Test
    void fairTeamsNeedTwoConfirmedPlayers() throws Exception {
        signUp(p.get(0));
        mvc.perform(post("/matches/{id}/fair-teams", match.getId()).with(organizer()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").exists());
    }

    @Test
    void patchingCapacityPromotesAndValidates() throws Exception {
        for (Player player : p) signUp(player);

        mvc.perform(patch("/matches/{id}", match.getId()).with(organizer())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"capacity\": 3}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.capacity").value(3));
        mvc.perform(get("/matches/{id}/signups", match.getId()))
                .andExpect(jsonPath("$[2].status").value("CONFIRMED"));

        mvc.perform(patch("/matches/{id}", match.getId()).with(organizer())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"capacity\": 1}"))
                .andExpect(status().isBadRequest());
        mvc.perform(patch("/matches/{id}", match.getId()).with(organizer())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"capacity\": 500}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void patchWithoutCapacityLeavesItAlone() throws Exception {
        mvc.perform(patch("/matches/{id}", match.getId()).with(organizer())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"result\": \"Dads won\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.capacity").value(2))
                .andExpect(jsonPath("$.result").value("Dads won"));
    }

    private ResultActions signUp(Player player) throws Exception {
        return mvc.perform(post("/matches/{id}/signups", match.getId())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"playerId\": " + player.getId() + "}"));
    }
}
