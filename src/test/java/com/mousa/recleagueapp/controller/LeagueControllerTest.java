package com.mousa.recleagueapp.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.mousa.recleagueapp.model.AuditEventType;
import com.mousa.recleagueapp.model.LeagueRole;
import com.mousa.recleagueapp.repository.AuditEventRepository;
import com.mousa.recleagueapp.repository.LeagueMemberRepository;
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
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.util.Map;

import static com.mousa.recleagueapp.support.Auth.bootstrapAdmin;
import static com.mousa.recleagueapp.support.Auth.user;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Import(PostgresTestcontainer.class)
@Testcontainers(disabledWithoutDocker = true)
class LeagueControllerTest {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired LeagueAuthenticationConverter roles;
    @Autowired LeagueService league;
    @Autowired LeagueMemberRepository members;
    @Autowired AuditEventRepository events;

    RequestPostProcessor admin;
    RequestPostProcessor alice;
    RequestPostProcessor bob;

    @BeforeEach
    void setUp() {
        members.deleteAll();
        events.deleteAll();
        admin = bootstrapAdmin(roles, "admin-sub", "admin@example.test");
        alice = user(roles, "alice-sub", "alice@example.test");
        bob = user(roles, "bob-sub", "bob@example.test");
    }

    private String code() {
        return league.inviteCode();
    }

    private String joinBody(String code, String name) throws Exception {
        return json.writeValueAsString(Map.of("code", code, "displayName", name));
    }

    private void join(RequestPostProcessor who, String name) throws Exception {
        mvc.perform(post("/league/join").with(who).contentType(MediaType.APPLICATION_JSON).content(joinBody(code(), name)))
                .andExpect(status().isCreated());
    }

    private long idOf(String sub) {
        return members.findByLeagueIdAndUserId(league.leagueId(), sub).orElseThrow().getId();
    }

    @Test
    void publicInfoNeverIncludesTheInviteCode() throws Exception {
        String body = mvc.perform(get("/league"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Dads v Lads"))
                .andExpect(jsonPath("$.guestsEnabled").value(true))
                .andReturn().getResponse().getContentAsString();
        assertThat(body).doesNotContain(code());
    }

    @Test
    void joiningNeedsALoginAndTheRightCode() throws Exception {
        mvc.perform(post("/league/join").contentType(MediaType.APPLICATION_JSON).content(joinBody(code(), "Alice")))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/league/join").with(alice).contentType(MediaType.APPLICATION_JSON).content(joinBody("wrong", "Alice")))
                .andExpect(status().isForbidden());
        mvc.perform(post("/league/join").with(alice).contentType(MediaType.APPLICATION_JSON).content(joinBody(code(), "  Alice  ")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.displayName").value("Alice"))
                .andExpect(jsonPath("$.role").value("MEMBER"));

        mvc.perform(get("/auth/me").with(alice))
                .andExpect(jsonPath("$.member").value(true))
                .andExpect(jsonPath("$.organizer").value(false))
                .andExpect(jsonPath("$.role").value("MEMBER"))
                .andExpect(jsonPath("$.displayName").value("Alice"));
        assertThat(events.findAll()).anyMatch(e -> e.getType() == AuditEventType.MEMBER_JOINED);
    }

    @Test
    void joiningTwiceIsAConflict() throws Exception {
        join(alice, "Alice");
        mvc.perform(post("/league/join").with(alice).contentType(MediaType.APPLICATION_JSON).content(joinBody(code(), "Alice again")))
                .andExpect(status().isConflict());
    }

    @Test
    void displayNamesAreValidated() throws Exception {
        for (String bad : new String[] {"", "   ", "x".repeat(61), "Ali\u0000ce", "Al‮ice"}) {
            mvc.perform(post("/league/join").with(alice).contentType(MediaType.APPLICATION_JSON).content(joinBody(code(), bad)))
                    .andExpect(status().isBadRequest());
        }
        mvc.perform(post("/league/join").with(alice).contentType(MediaType.APPLICATION_JSON).content("{not json"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void aLeakedCodeNeverGrantsAdmin() throws Exception {
        join(alice, "Alice");
        mvc.perform(get("/league/members").with(alice)).andExpect(status().isForbidden());
        mvc.perform(get("/league/invite").with(alice)).andExpect(status().isForbidden());
        mvc.perform(post("/league/invite/rotate").with(alice)).andExpect(status().isForbidden());
        mvc.perform(patch("/league/members/{id}", idOf("alice-sub")).with(alice)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"ADMIN\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(delete("/league/members/{id}", idOf("alice-sub")).with(alice)).andExpect(status().isForbidden());
        assertThat(members.findById(idOf("alice-sub")).orElseThrow().getRole()).isEqualTo(LeagueRole.MEMBER);
    }

    @Test
    void bootstrapAdminShowsUpInTheRegisterAndManagesMembers() throws Exception {
        // The admin's row is created on their first request.
        mvc.perform(get("/auth/me").with(admin))
                .andExpect(jsonPath("$.organizer").value(true))
                .andExpect(jsonPath("$.role").value("ADMIN"))
                .andExpect(jsonPath("$.displayName").value("admin"));
        join(alice, "Alice");
        mvc.perform(get("/league/members").with(admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].role").value("ADMIN"))
                .andExpect(jsonPath("$[0].userId").doesNotExist())
                .andExpect(jsonPath("$[1].email").value("alice@example.test"));

        mvc.perform(patch("/league/members/{id}", idOf("alice-sub")).with(admin)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"ADMIN\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("ADMIN"));
        // Alice is now an organiser through her membership row alone.
        mvc.perform(get("/league/members").with(alice)).andExpect(status().isOk());
        mvc.perform(get("/auth/me").with(alice)).andExpect(jsonPath("$.organizer").value(true));

        mvc.perform(patch("/league/members/{id}", idOf("alice-sub")).with(admin)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"OWNER\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void theLastAdminCannotBeDemotedOrRemoved() throws Exception {
        join(alice, "Alice");
        mvc.perform(patch("/league/members/{id}", idOf("alice-sub")).with(admin)
                .contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"ADMIN\"}"));
        // Two admins: Alice can be demoted.
        mvc.perform(patch("/league/members/{id}", idOf("alice-sub")).with(alice)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"MEMBER\"}"))
                .andExpect(status().isOk());
        // One admin left (the bootstrap admin's row): refused.
        mvc.perform(patch("/league/members/{id}", idOf("admin-sub")).with(admin)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"MEMBER\"}"))
                .andExpect(status().isConflict());
        mvc.perform(delete("/league/members/{id}", idOf("admin-sub")).with(admin))
                .andExpect(status().isConflict());

        mvc.perform(delete("/league/members/{id}", idOf("alice-sub")).with(admin))
                .andExpect(status().isNoContent());
        mvc.perform(get("/auth/me").with(alice))
                .andExpect(jsonPath("$.member").value(false))
                .andExpect(jsonPath("$.role").doesNotExist());
    }

    @Test
    void rotatingTheInviteInvalidatesTheOldCode() throws Exception {
        String old = mvc.perform(get("/league/invite").with(admin))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String oldCode = json.readTree(old).get("code").asText();

        String fresh = mvc.perform(post("/league/invite/rotate").with(admin))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String newCode = json.readTree(fresh).get("code").asText();
        assertThat(newCode).hasSize(32).isNotEqualTo(oldCode);

        mvc.perform(post("/league/join").with(bob).contentType(MediaType.APPLICATION_JSON).content(joinBody(oldCode, "Bob")))
                .andExpect(status().isForbidden());
        mvc.perform(post("/league/join").with(bob).contentType(MediaType.APPLICATION_JSON).content(joinBody(newCode, "Bob")))
                .andExpect(status().isCreated());
        assertThat(events.findAll()).anyMatch(e -> e.getType() == AuditEventType.INVITE_ROTATED);
    }
}
