package com.mousa.recleagueapp.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mousa.recleagueapp.model.*;
import com.mousa.recleagueapp.repository.*;
import com.mousa.recleagueapp.security.LeagueAuthenticationConverter;
import com.mousa.recleagueapp.security.SignupTokens;
import com.mousa.recleagueapp.service.LeagueService;
import com.mousa.recleagueapp.service.MatchPostService;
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
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;

import static com.mousa.recleagueapp.support.Auth.organizer;
import static com.mousa.recleagueapp.support.Auth.user;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Import(PostgresTestcontainer.class)
@Testcontainers(disabledWithoutDocker = true)
class MatchPostControllerTest {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired LeagueAuthenticationConverter roles;
    @Autowired LeagueService league;
    @Autowired LeagueMemberRepository members;
    @Autowired MatchPostRepository posts;
    @Autowired MatchRepository matches;
    @Autowired PlayerRepository players;
    @Autowired MatchSignupRepository signups;
    @Autowired MatchPlayerStatsRepository stats;
    @Autowired AuditEventRepository events;

    Match match;
    Player ali;
    RequestPostProcessor sam;      // league member
    RequestPostProcessor jo;       // signed in, not a member
    RequestPostProcessor kim;      // another member

    @BeforeEach
    void setUp() {
        posts.deleteAll();
        signups.deleteAll();
        stats.deleteAll();
        matches.deleteAll();
        players.deleteAll();
        members.deleteAll();
        events.deleteAll();
        Match m = new Match();
        m.setStartTime(LocalDateTime.now().minusDays(1));
        match = matches.save(m);
        ali = players.save(new Player("Ali"));
        members.save(new LeagueMember(league.leagueId(), "sam-sub", "sam@example.test", "Sam", LeagueRole.MEMBER, LocalDateTime.now()));
        members.save(new LeagueMember(league.leagueId(), "kim-sub", "kim@example.test", "Kim", LeagueRole.MEMBER, LocalDateTime.now()));
        sam = user(roles, "sam-sub", "sam@example.test");
        kim = user(roles, "kim-sub", "kim@example.test");
        jo = user(roles, "jo-sub", "jo@example.test");
    }

    private ResultActions post(String kind, RequestPostProcessor who, Map<String, Object> body) throws Exception {
        var req = org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                .post("/matches/{id}/{kind}", match.getId(), kind)
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body));
        return mvc.perform(who == null ? req : req.with(who));
    }

    private static Map<String, Object> body(Object... kv) {
        Map<String, Object> m = new HashMap<>();
        for (int i = 0; i < kv.length; i += 2) m.put((String) kv[i], kv[i + 1]);
        return m;
    }

    @Test
    void guestsPostWithANameAndGetAOneTimeToken() throws Exception {
        String res = post("comments", null, body("body", "  Great game  ", "authorName", "Uncle Raj"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.post.authorName").value("Uncle Raj"))
                .andExpect(jsonPath("$.post.guest").value(true))
                .andExpect(jsonPath("$.post.body").value("Great game"))
                .andExpect(jsonPath("$.editToken").isString())
                .andReturn().getResponse().getContentAsString();
        JsonNode node = json.readTree(res);
        MatchPost stored = posts.findById(node.at("/post/id").asLong()).orElseThrow();
        assertThat(stored.getEditTokenHash()).isEqualTo(SignupTokens.hash(node.get("editToken").asText()));

        String listing = mvc.perform(get("/matches/{id}/comments", match.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].mine").value(false))
                .andReturn().getResponse().getContentAsString();
        assertThat(listing).doesNotContain("editToken", "edit_token", "authorUserId", "sam-sub", stored.getEditTokenHash());
    }

    @Test
    void membersPostUnderTheirDisplayNameWhateverTheySend() throws Exception {
        post("comments", sam, body("body", "Well bowled", "authorName", "Organiser"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.post.authorName").value("Sam"))
                .andExpect(jsonPath("$.post.guest").value(false))
                .andExpect(jsonPath("$.editToken").doesNotExist());
        mvc.perform(get("/matches/{id}/comments", match.getId()).with(sam))
                .andExpect(jsonPath("$[0].mine").value(true));
        mvc.perform(get("/matches/{id}/comments", match.getId()).with(kim))
                .andExpect(jsonPath("$[0].mine").value(false));
    }

    @Test
    void signedInNonMembersAreGuests() throws Exception {
        post("comments", jo, body("body", "Hi", "authorName", "Jo"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.post.guest").value(true))
                .andExpect(jsonPath("$.editToken").isString());
        post("comments", jo, body("body", "Hi"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void momentsCanTagAPlayerAndAreShorter() throws Exception {
        post("moments", sam, body("body", "One-handed catch in the 12th", "playerId", ali.getId()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.post.player.name").value("Ali"));
        post("moments", sam, body("body", "x".repeat(281))).andExpect(status().isBadRequest());
        post("moments", sam, body("body", "Ghost", "playerId", 999_999)).andExpect(status().isBadRequest());
        post("comments", sam, body("body", "Tagged comment", "playerId", ali.getId())).andExpect(status().isBadRequest());
        mvc.perform(get("/matches/{id}/moments", match.getId())).andExpect(jsonPath("$.length()").value(1));
        mvc.perform(get("/matches/{id}/comments", match.getId())).andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void textIsValidated() throws Exception {
        post("comments", sam, body("body", "   ")).andExpect(status().isBadRequest());
        post("comments", sam, body("body", "x".repeat(1001))).andExpect(status().isBadRequest());
        post("comments", sam, body("body", "bad\u0007bell")).andExpect(status().isBadRequest());
        post("comments", sam, body("body", "line one\nline two")).andExpect(status().isCreated());
        post("comments", null, body("body", "hi", "authorName", "x".repeat(61))).andExpect(status().isBadRequest());
        post("comments", null, body("body", "hi", "authorName", "‮evil")).andExpect(status().isBadRequest());
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .post("/matches/{id}/comments", match.getId())
                        .contentType(MediaType.APPLICATION_JSON).content("{nope"))
                .andExpect(status().isBadRequest());
        // HTML is stored and returned as plain text; the frontend never renders it as HTML.
        post("comments", sam, body("body", "<img src=x onerror=alert(1)>"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.post.body").value("<img src=x onerror=alert(1)>"));
    }

    @Test
    void unknownMatchIsNotFound() throws Exception {
        mvc.perform(get("/matches/{id}/comments", 987_654)).andExpect(status().isNotFound());
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .post("/matches/{id}/moments", 987_654).with(sam)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"body\":\"x\"}"))
                .andExpect(status().isNotFound());
    }

    @Test
    void guestsDeleteWithTheirTokenOnly() throws Exception {
        String res = post("moments", null, body("body", "Six over the bowler's head", "authorName", "Raj"))
                .andReturn().getResponse().getContentAsString();
        long id = json.readTree(res).at("/post/id").asLong();
        String token = json.readTree(res).get("editToken").asText();

        mvc.perform(delete("/matches/{m}/moments/{p}", match.getId(), id)).andExpect(status().isForbidden());
        mvc.perform(delete("/matches/{m}/moments/{p}", match.getId(), id).header("X-Post-Token", "wrong"))
                .andExpect(status().isForbidden());
        mvc.perform(delete("/matches/{m}/moments/{p}", match.getId(), id).with(sam)).andExpect(status().isForbidden());
        // The token only works on its own kind and match.
        mvc.perform(delete("/matches/{m}/comments/{p}", match.getId(), id).header("X-Post-Token", token))
                .andExpect(status().isNotFound());
        mvc.perform(delete("/matches/{m}/moments/{p}", match.getId(), id).header("X-Post-Token", token))
                .andExpect(status().isNoContent());
        assertThat(posts.count()).isZero();
        assertThat(events.findAll()).noneMatch(e -> e.getType() == AuditEventType.POST_DELETED);
    }

    @Test
    void membersDeleteTheirOwnButNotOthers() throws Exception {
        long id = json.readTree(post("comments", sam, body("body", "Mine")).andReturn().getResponse().getContentAsString())
                .at("/post/id").asLong();
        mvc.perform(delete("/matches/{m}/comments/{p}", match.getId(), id).with(kim)).andExpect(status().isForbidden());
        mvc.perform(delete("/matches/{m}/comments/{p}", match.getId(), id).with(jo)).andExpect(status().isForbidden());
        mvc.perform(delete("/matches/{m}/comments/{p}", match.getId(), id).with(sam)).andExpect(status().isNoContent());
    }

    @Test
    void organizersDeleteAnythingAndItIsAudited() throws Exception {
        long id = json.readTree(post("comments", null, body("body", "spam", "authorName", "Spammer"))
                .andReturn().getResponse().getContentAsString()).at("/post/id").asLong();
        mvc.perform(delete("/matches/{m}/comments/{p}", match.getId(), id).with(organizer())).andExpect(status().isNoContent());
        assertThat(events.findAll()).anyMatch(e -> e.getType() == AuditEventType.POST_DELETED);
    }

    @Test
    void aMatchStopsTakingPostsAtTheCap() throws Exception {
        for (int i = 0; i < MatchPostService.MAX_POSTS_PER_MATCH; i++) {
            posts.save(new MatchPost(match.getId(), PostKind.COMMENT, "c" + i, null, null, "Bot", true, null, LocalDateTime.now()));
        }
        post("comments", sam, body("body", "one more")).andExpect(status().isConflict());
    }

    @Test
    void deletingAMatchDeletesItsPosts() throws Exception {
        post("comments", sam, body("body", "gone soon")).andExpect(status().isCreated());
        mvc.perform(delete("/matches/{id}", match.getId()).with(organizer())).andExpect(status().isNoContent());
        assertThat(posts.count()).isZero();
    }
}
