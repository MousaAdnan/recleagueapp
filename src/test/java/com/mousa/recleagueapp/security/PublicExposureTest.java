package com.mousa.recleagueapp.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.mousa.recleagueapp.model.*;
import com.mousa.recleagueapp.repository.*;
import com.mousa.recleagueapp.service.LeagueService;
import com.mousa.recleagueapp.service.MatchSignupService;
import com.mousa.recleagueapp.service.MatchTeamService;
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
import java.util.List;

import static com.mousa.recleagueapp.support.Auth.organizer;
import static com.mousa.recleagueapp.support.Auth.user;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Fills every table with something secret-looking, then reads every public endpoint as an
 * anonymous visitor and as a plain member, and checks none of it comes back.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(PostgresTestcontainer.class)
@Testcontainers(disabledWithoutDocker = true)
class PublicExposureTest {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired LeagueAuthenticationConverter roles;
    @Autowired LeagueService league;
    @Autowired LeagueMemberRepository members;
    @Autowired MatchPostRepository posts;
    @Autowired MatchTeamAssignmentRepository sheets;
    @Autowired MatchRepository matches;
    @Autowired PlayerRepository players;
    @Autowired MatchSignupRepository signups;
    @Autowired MatchPlayerStatsRepository stats;
    @Autowired MatchSignupService signupService;
    @Autowired MatchTeamService teams;

    Match match;
    String signupHash;
    String postHash;

    @BeforeEach
    void setUp() throws Exception {
        posts.deleteAll();
        sheets.deleteAll();
        signups.deleteAll();
        stats.deleteAll();
        matches.deleteAll();
        players.deleteAll();
        members.deleteAll();

        Match m = new Match();
        m.setStartTime(LocalDateTime.now().plusDays(1));
        match = matches.save(m);
        Player a = players.save(new Player("Ali"));
        Player b = players.save(new Player("Bob"));
        signupService.signUp(match.getId(), a.getId());
        signupService.signUp(match.getId(), b.getId());
        teams.publish(match.getId(), List.of(a.getId()), List.of(b.getId()));
        signupHash = signups.findAll().get(0).getCancelTokenHash();

        members.save(new LeagueMember(league.leagueId(), "secret-user-sub", "private@example.test", "Sam",
                LeagueRole.MEMBER, LocalDateTime.now()));
        mvc.perform(post("/matches/{id}/comments", match.getId()).with(user(roles, "secret-user-sub", "private@example.test"))
                .contentType(MediaType.APPLICATION_JSON).content("{\"body\":\"member post\"}"));
        mvc.perform(post("/matches/{id}/moments", match.getId())
                .contentType(MediaType.APPLICATION_JSON).content("{\"body\":\"guest moment\",\"authorName\":\"Raj\"}"));
        postHash = posts.findAll().stream().filter(MatchPost::isGuest).findFirst().orElseThrow().getEditTokenHash();
    }

    @Test
    void publicReadsCarryNoSecrets() throws Exception {
        String code = league.inviteCode();
        List<String> paths = List.of(
                "/league", "/players", "/matches", "/match_player_stats",
                "/matches/" + match.getId() + "/signups",
                "/matches/" + match.getId() + "/teams",
                "/matches/" + match.getId() + "/comments",
                "/matches/" + match.getId() + "/moments");
        var member = user(roles, "secret-user-sub", "private@example.test");
        for (String path : paths) {
            for (boolean asMember : new boolean[] {false, true}) {
                var req = get(path);
                String body = mvc.perform(asMember ? req.with(member) : req)
                        .andExpect(status().isOk())
                        .andReturn().getResponse().getContentAsString();
                assertThat(body)
                        .as(path + (asMember ? " as member" : " anonymously"))
                        .doesNotContain(code, signupHash, postHash, "secret-user-sub", "private@example.test",
                                "Hash", "hash", "userId", "user_id", "editToken", "cancelToken", "inviteCode");
            }
        }
    }

    @Test
    void membersCannotPublishOrClearTeams() throws Exception {
        var member = user(roles, "secret-user-sub", "private@example.test");
        mvc.perform(put("/matches/{id}/teams", match.getId()).with(member)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"teamA\":[1],\"teamB\":[2]}"))
                .andExpect(status().isForbidden());
        mvc.perform(delete("/matches/{id}/teams", match.getId()).with(member)).andExpect(status().isForbidden());
        mvc.perform(post("/matches/{id}/fair-teams", match.getId()).with(member)).andExpect(status().isForbidden());
    }

    @Test
    void matchCreationValidatesInsteadOfFailing() throws Exception {
        mvc.perform(post("/matches").with(organizer()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"location\":\"Insportz\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/matches").with(organizer()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"startTime\":\"2026-12-01T10:00:00\",\"location\":\"" + "x".repeat(201) + "\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/matches").with(organizer()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"startTime\":\"2026-12-01T10:00:00\",\"momId\":999999}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/matches").with(organizer()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"id\":" + match.getId() + ",\"startTime\":\"2026-12-01T10:00:00\",\"capacity\":12}"))
                .andExpect(status().isOk());
        assertThat(matches.findById(match.getId()).orElseThrow().getCapacity()).isEqualTo(Match.DEFAULT_CAPACITY);
    }

    @Test
    void fairTeamRequestsAreBounded() throws Exception {
        String many = "{\"playerIds\":[" + "1,".repeat(60) + "1]}";
        mvc.perform(post("/fair-teams/generate").with(organizer()).contentType(MediaType.APPLICATION_JSON).content(many))
                .andExpect(status().isBadRequest());
    }
}
