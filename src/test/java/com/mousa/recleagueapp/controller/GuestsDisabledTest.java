package com.mousa.recleagueapp.controller;

import com.mousa.recleagueapp.model.LeagueMember;
import com.mousa.recleagueapp.model.LeagueRole;
import com.mousa.recleagueapp.model.Match;
import com.mousa.recleagueapp.repository.*;
import com.mousa.recleagueapp.security.LeagueAuthenticationConverter;
import com.mousa.recleagueapp.service.LeagueService;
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

import java.time.LocalDateTime;

import static com.mousa.recleagueapp.support.Auth.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The "full auth" setting: GUESTS_ENABLED=false means only league members can post. */
@SpringBootTest(properties = "app.guests.enabled=false")
@AutoConfigureMockMvc
@Import(PostgresTestcontainer.class)
@Testcontainers(disabledWithoutDocker = true)
class GuestsDisabledTest {

    @Autowired MockMvc mvc;
    @Autowired LeagueAuthenticationConverter roles;
    @Autowired LeagueService league;
    @Autowired LeagueMemberRepository members;
    @Autowired MatchPostRepository posts;
    @Autowired MatchRepository matches;
    @Autowired MatchSignupRepository signups;
    @Autowired MatchPlayerStatsRepository stats;

    Match match;

    @BeforeEach
    void setUp() {
        posts.deleteAll();
        signups.deleteAll();
        stats.deleteAll();
        matches.deleteAll();
        members.deleteAll();
        Match m = new Match();
        m.setStartTime(LocalDateTime.now());
        match = matches.save(m);
        members.save(new LeagueMember(league.leagueId(), "sam-sub", "sam@example.test", "Sam", LeagueRole.MEMBER, LocalDateTime.now()));
    }

    @Test
    void guestsAreRefusedAndMembersStillPost() throws Exception {
        mvc.perform(get("/league")).andExpect(jsonPath("$.guestsEnabled").value(false));
        String guest = "{\"body\":\"hi\",\"authorName\":\"Raj\"}";
        mvc.perform(post("/matches/{id}/comments", match.getId()).contentType(MediaType.APPLICATION_JSON).content(guest))
                .andExpect(status().isForbidden());
        mvc.perform(post("/matches/{id}/moments", match.getId())
                        .with(user(roles, "jo-sub", "jo@example.test"))
                        .contentType(MediaType.APPLICATION_JSON).content(guest))
                .andExpect(status().isForbidden());
        mvc.perform(post("/matches/{id}/comments", match.getId())
                        .with(user(roles, "sam-sub", "sam@example.test"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"body\":\"hi\"}"))
                .andExpect(status().isCreated());
    }
}
