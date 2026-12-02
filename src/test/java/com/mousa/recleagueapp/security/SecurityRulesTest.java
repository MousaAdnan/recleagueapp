package com.mousa.recleagueapp.security;

import com.fasterxml.jackson.databind.JsonNode;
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

import java.time.LocalDateTime;

import static com.mousa.recleagueapp.support.Auth.organizer;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Reads are public, players can sign up/withdraw themselves, everything else needs an organizer. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(PostgresTestcontainer.class)
@Testcontainers(disabledWithoutDocker = true)
class SecurityRulesTest {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired MatchRepository matches;
    @Autowired PlayerRepository players;
    @Autowired MatchSignupRepository signups;
    @Autowired MatchPlayerStatsRepository stats;
    @Autowired MatchTeamAssignmentRepository teamSheets;
    @Autowired MatchPostRepository matchPosts;

    Match match;
    Player player;

    @BeforeEach
    void setUp() {
        teamSheets.deleteAll();
        matchPosts.deleteAll();
        signups.deleteAll();
        stats.deleteAll();
        matches.deleteAll();
        players.deleteAll();
        Match m = new Match();
        m.setStartTime(LocalDateTime.now().plusDays(1));
        match = matches.save(m);
        player = players.save(new Player("Ali"));
    }

    @Test
    void readsArePublic() throws Exception {
        mvc.perform(get("/players")).andExpect(status().isOk());
        mvc.perform(get("/matches")).andExpect(status().isOk());
        mvc.perform(get("/match_player_stats")).andExpect(status().isOk());
        mvc.perform(get("/matches/{id}/signups", match.getId())).andExpect(status().isOk());
        mvc.perform(get("/scorecards/status")).andExpect(status().isOk());
    }

    @Test
    void writesNeedAnOrganizer() throws Exception {
        String newMatch = "{\"startTime\":\"2026-12-01T10:00:00\"}";
        mvc.perform(post("/matches").contentType(MediaType.APPLICATION_JSON).content(newMatch))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").exists());
        mvc.perform(post("/players").contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"X\"}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(patch("/matches/{id}", match.getId()).contentType(MediaType.APPLICATION_JSON).content("{\"capacity\":20}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(delete("/matches/{id}", match.getId())).andExpect(status().isUnauthorized());
        mvc.perform(post("/match_player_stats").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/match_player_stats/bulk").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/matches/{id}/fair-teams", match.getId())).andExpect(status().isUnauthorized());
        mvc.perform(post("/fair-teams/generate").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(multipart("/scorecards/parse")).andExpect(status().isUnauthorized());

        mvc.perform(post("/matches").with(organizer()).contentType(MediaType.APPLICATION_JSON).content(newMatch))
                .andExpect(status().isOk());
        mvc.perform(post("/players").with(organizer()).contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"X\"}"))
                .andExpect(status().isOk());
        mvc.perform(delete("/matches/{id}", match.getId()).with(organizer())).andExpect(status().isNoContent());
    }

    @Test
    void publishedTeamsAreReadByAnyoneAndWrittenByOrganizers() throws Exception {
        Player other = players.save(new Player("Bilal"));
        mvc.perform(post("/matches/{id}/signups", match.getId())
                .contentType(MediaType.APPLICATION_JSON).content("{\"playerId\":" + player.getId() + "}"));
        mvc.perform(post("/matches/{id}/signups", match.getId())
                .contentType(MediaType.APPLICATION_JSON).content("{\"playerId\":" + other.getId() + "}"));
        String sheet = "{\"teamA\":[" + player.getId() + "],\"teamB\":[" + other.getId() + "]}";

        mvc.perform(get("/matches/{id}/teams", match.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.teamA").isEmpty());

        mvc.perform(put("/matches/{id}/teams", match.getId()).contentType(MediaType.APPLICATION_JSON).content(sheet))
                .andExpect(status().isUnauthorized());
        mvc.perform(put("/matches/{id}/teams", match.getId())
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt())
                        .contentType(MediaType.APPLICATION_JSON).content(sheet))
                .andExpect(status().isForbidden());
        mvc.perform(delete("/matches/{id}/teams", match.getId())).andExpect(status().isUnauthorized());

        mvc.perform(put("/matches/{id}/teams", match.getId()).with(organizer())
                        .contentType(MediaType.APPLICATION_JSON).content(sheet))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.teamA[0].name").value("Ali"));
        mvc.perform(get("/matches/{id}/teams", match.getId()))
                .andExpect(jsonPath("$.teamB[0].name").value("Bilal"));
        mvc.perform(put("/matches/{id}/teams", match.getId()).with(organizer())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"teamA\":[],\"teamB\":null}"))
                .andExpect(status().isBadRequest());
        mvc.perform(delete("/matches/{id}/teams", match.getId()).with(organizer()))
                .andExpect(status().isNoContent());
    }

    @Test
    void forgedOrExpiredTokensAreRejected() throws Exception {
        mvc.perform(post("/players").header("Authorization", "Bearer not.a.jwt")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"X\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void signedInUsersCanAskWhoTheyAre() throws Exception {
        mvc.perform(get("/auth/me")).andExpect(status().isUnauthorized());
        mvc.perform(get("/auth/me").with(org.springframework.security.test.web.servlet.request
                        .SecurityMockMvcRequestPostProcessors.jwt().jwt(j -> j.claim("email", "a@b.c"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("a@b.c"))
                .andExpect(jsonPath("$.organizer").value(false));
    }

    @Test
    void leagueRulesForAnonymousMembersAndOrganizers() throws Exception {
        var member = org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt()
                .jwt(j -> j.subject("member-sub"))
                .authorities(new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_MEMBER"));

        // Public
        mvc.perform(get("/league")).andExpect(status().isOk());
        // Signed in (any account)
        mvc.perform(post("/league/join").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/league/join").with(member).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
        // Organisers only
        for (var req : java.util.List.of(
                get("/league/members"),
                get("/league/invite"),
                post("/league/invite/rotate"),
                patch("/league/members/1").contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"ADMIN\"}"),
                delete("/league/members/1"))) {
            mvc.perform(req).andExpect(status().isUnauthorized());
        }
        mvc.perform(get("/league/members").with(member)).andExpect(status().isForbidden());
        mvc.perform(get("/league/invite").with(member)).andExpect(status().isForbidden());
        mvc.perform(post("/league/invite/rotate").with(member)).andExpect(status().isForbidden());
        mvc.perform(patch("/league/members/1").with(member).contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"ADMIN\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(delete("/league/members/1").with(member)).andExpect(status().isForbidden());
        mvc.perform(get("/league/members").with(organizer())).andExpect(status().isOk());
        mvc.perform(get("/league/invite").with(organizer())).andExpect(status().isOk());
    }

    @Test
    void commentsAndMomentsAreOpenAtTheHttpLayer() throws Exception {
        // Reads are public; posting and deleting reach the service, which decides.
        mvc.perform(get("/matches/{id}/comments", match.getId())).andExpect(status().isOk());
        mvc.perform(get("/matches/{id}/moments", match.getId())).andExpect(status().isOk());
        mvc.perform(post("/matches/{id}/comments", match.getId()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"body\":\"hi\",\"authorName\":\"Guest\"}"))
                .andExpect(status().isCreated());
        mvc.perform(post("/matches/{id}/moments", match.getId()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"body\":\"hi\",\"authorName\":\"Guest\"}"))
                .andExpect(status().isCreated());
        mvc.perform(delete("/matches/{id}/comments/{p}", match.getId(), 999_999)).andExpect(status().isNotFound());
        mvc.perform(delete("/matches/{id}/moments/{p}", match.getId(), 999_999)).andExpect(status().isNotFound());
        // Other paths under a match are not opened up by these rules.
        mvc.perform(post("/matches/{id}/whatever", match.getId())).andExpect(status().isUnauthorized());
    }

    @Test
    void rosterAndStatCorrectionsNeedAnOrganizer() throws Exception {
        var member = org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt()
                .jwt(j -> j.subject("member-sub"))
                .authorities(new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_MEMBER"));
        for (var req : java.util.List.of(
                patch("/players/{id}", player.getId()).contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Y\"}"),
                delete("/players/{id}", player.getId()),
                patch("/match_player_stats/1").contentType(MediaType.APPLICATION_JSON).content("{}"),
                delete("/match_player_stats/1"))) {
            mvc.perform(req).andExpect(status().isUnauthorized());
        }
        mvc.perform(patch("/players/{id}", player.getId()).with(member)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Y\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(delete("/players/{id}", player.getId()).with(member)).andExpect(status().isForbidden());
        mvc.perform(delete("/match_player_stats/1").with(member)).andExpect(status().isForbidden());
        mvc.perform(patch("/players/{id}", player.getId()).with(organizer())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Y\"}"))
                .andExpect(status().isOk());
    }

    @Test
    void outOfRangeStatsAreRejected() throws Exception {
        mvc.perform(post("/match_player_stats").with(organizer()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"playerId\":" + player.getId() + ",\"matchId\":" + match.getId() + ",\"runs\":-5}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Runs can't be negative"));
    }

    @Test
    void aTokenWithoutTheOrganizerRoleIsForbidden() throws Exception {
        mvc.perform(post("/players")
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"X\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").exists());
    }

    @Test
    void playersSignUpWithoutAnAccountAndWithdrawWithTheirToken() throws Exception {
        String body = mvc.perform(post("/matches/{id}/signups", match.getId())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"playerId\":" + player.getId() + "}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.cancelToken").isString())
                .andReturn().getResponse().getContentAsString();
        String token = json.readTree(body).get("cancelToken").asText();

        // The token is only handed out once; listings never include it.
        mvc.perform(get("/matches/{id}/signups", match.getId()))
                .andExpect(jsonPath("$[0].cancelToken").doesNotExist())
                .andExpect(jsonPath("$[0].cancelTokenHash").doesNotExist());

        mvc.perform(delete("/matches/{m}/signups/{p}", match.getId(), player.getId()))
                .andExpect(status().isForbidden());
        mvc.perform(delete("/matches/{m}/signups/{p}", match.getId(), player.getId())
                        .header("X-Signup-Token", "wrong-token"))
                .andExpect(status().isForbidden());
        mvc.perform(delete("/matches/{m}/signups/{p}", match.getId(), player.getId())
                        .header("X-Signup-Token", token))
                .andExpect(status().isOk());
    }

    @Test
    void organizersCanRemoveAnySignup() throws Exception {
        mvc.perform(post("/matches/{id}/signups", match.getId())
                .contentType(MediaType.APPLICATION_JSON).content("{\"playerId\":" + player.getId() + "}"));
        mvc.perform(delete("/matches/{m}/signups/{p}", match.getId(), player.getId()).with(organizer()))
                .andExpect(status().isOk());
    }

    @Test
    void storedTokenIsAHashNotTheToken() throws Exception {
        String body = mvc.perform(post("/matches/{id}/signups", match.getId())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"playerId\":" + player.getId() + "}"))
                .andReturn().getResponse().getContentAsString();
        JsonNode node = json.readTree(body);
        String stored = signups.findById(node.get("id").asLong()).orElseThrow().getCancelTokenHash();
        org.assertj.core.api.Assertions.assertThat(stored)
                .isNotEqualTo(node.get("cancelToken").asText())
                .isEqualTo(SignupTokens.hash(node.get("cancelToken").asText()));
    }
}
