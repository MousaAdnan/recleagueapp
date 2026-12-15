package com.mousa.recleagueapp.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.mousa.recleagueapp.model.*;
import com.mousa.recleagueapp.repository.*;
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
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Import(PostgresTestcontainer.class)
@Testcontainers(disabledWithoutDocker = true)
class RosterControllerTest {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired PlayerRepository players;
    @Autowired MatchRepository matches;
    @Autowired MatchSignupRepository signups;
    @Autowired MatchPlayerStatsRepository stats;
    @Autowired MatchTeamAssignmentRepository sheets;
    @Autowired MatchPostRepository posts;
    @Autowired AuditEventRepository events;
    @Autowired MatchSignupService signupService;
    @Autowired MatchTeamService teams;

    Match match;

    @BeforeEach
    void setUp() {
        posts.deleteAll();
        sheets.deleteAll();
        signups.deleteAll();
        stats.deleteAll();
        matches.deleteAll();
        players.deleteAll();
        events.deleteAll();
        Match m = new Match();
        m.setStartTime(LocalDateTime.now().plusDays(1));
        m.setCapacity(2);
        match = matches.save(m);
    }

    private MatchPlayerStats statFor(Player p) {
        MatchPlayerStats s = new MatchPlayerStats();
        s.setPlayer(p);
        s.setMatch(match);
        s.setTeamName("Dads");
        s.setRuns(10);
        return stats.save(s);
    }

    @Test
    void creatingIgnoresAClientSuppliedId() throws Exception {
        Player existing = players.save(new Player("Ali"));
        mvc.perform(post("/players").with(organizer()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"id\":" + existing.getId() + ",\"name\":\"  Bob  \"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Bob"));
        assertThat(players.findById(existing.getId()).orElseThrow().getName()).isEqualTo("Ali");
    }

    @Test
    void renamingValidatesAndIsAudited() throws Exception {
        Player p = players.save(new Player("Ali"));
        mvc.perform(patch("/players/{id}", p.getId()).with(organizer()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Ali Khan\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Ali Khan"));
        mvc.perform(patch("/players/{id}", p.getId()).with(organizer()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"   \"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(patch("/players/{id}", p.getId()).with(organizer()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"" + "x".repeat(101) + "\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(patch("/players/{id}", 999_999).with(organizer()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Nobody\"}"))
                .andExpect(status().isNotFound());
        assertThat(events.findAll()).anyMatch(e -> e.getType() == AuditEventType.PLAYER_RENAMED);
    }

    @Test
    void aPlayerWithStatsCannotBeDeleted() throws Exception {
        Player p = players.save(new Player("Ali"));
        statFor(p);
        mvc.perform(delete("/players/{id}", p.getId()).with(organizer()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("has match stats")));
        assertThat(players.existsById(p.getId())).isTrue();
    }

    @Test
    void aManOfTheMatchCannotBeDeleted() throws Exception {
        Player p = players.save(new Player("Ali"));
        match.setMomId(p.getId().longValue());
        matches.save(match);
        mvc.perform(delete("/players/{id}", p.getId()).with(organizer())).andExpect(status().isConflict());
    }

    @Test
    void deletingWithdrawsSignupsPromotesTheWaitlistAndClearsSheets() throws Exception {
        Player ali = players.save(new Player("Ali"));
        Player bob = players.save(new Player("Bob"));
        Player cat = players.save(new Player("Cat"));
        match.setCapacity(2);
        matches.save(match);
        signupService.signUp(match.getId(), ali.getId());
        signupService.signUp(match.getId(), bob.getId());
        signupService.signUp(match.getId(), cat.getId()); // waitlisted
        teams.publish(match.getId(), List.of(ali.getId()), List.of(bob.getId()));
        posts.save(new MatchPost(match.getId(), PostKind.MOMENT, "Ali's catch", ali, null, "Sam", true, null, LocalDateTime.now()));

        mvc.perform(delete("/players/{id}", ali.getId()).with(organizer())).andExpect(status().isNoContent());

        assertThat(players.existsById(ali.getId())).isFalse();
        assertThat(signupService.confirmedPlayerIds(match.getId())).containsExactlyInAnyOrder(bob.getId(), cat.getId());
        assertThat(teams.get(match.getId()).teamA()).isEmpty();
        assertThat(posts.findAll()).singleElement().satisfies(m -> assertThat(m.getPlayer()).isNull());
        assertThat(events.findAll()).anyMatch(e -> e.getType() == AuditEventType.PLAYER_DELETED);
    }

    @Test
    void aStatRowCanBeCorrectedOrRemoved() throws Exception {
        Player p = players.save(new Player("Ali"));
        MatchPlayerStats row = statFor(p);

        mvc.perform(patch("/match_player_stats/{id}", row.getId()).with(organizer()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"teamName\":\"Lads\",\"runs\":42,\"wickets\":2,\"oversBowled\":2.0}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.runs").value(42))
                .andExpect(jsonPath("$.teamName").value("Lads"))
                .andExpect(jsonPath("$.player.name").value("Ali"));
        mvc.perform(patch("/match_player_stats/{id}", row.getId()).with(organizer()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"runs\":-1}"))
                .andExpect(status().isBadRequest());
        assertThat(stats.findById(row.getId()).orElseThrow().getRuns()).isEqualTo(42);

        mvc.perform(delete("/match_player_stats/{id}", row.getId()).with(organizer())).andExpect(status().isNoContent());
        mvc.perform(delete("/match_player_stats/{id}", row.getId()).with(organizer())).andExpect(status().isNotFound());
        assertThat(events.findAll()).filteredOn(e -> e.getType() == AuditEventType.STATS_EDITED).hasSize(2);
    }

    @Test
    void aSecondStatRowForTheSamePlayerAndMatchIsAConflict() throws Exception {
        Player p = players.save(new Player("Ali"));
        String body = "{\"playerId\":" + p.getId() + ",\"matchId\":" + match.getId() + ",\"runs\":5}";
        mvc.perform(post("/match_player_stats").with(organizer()).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk());
        mvc.perform(post("/match_player_stats").with(organizer()).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isConflict());

        String card = "{\"matchId\":" + match.getId() + ",\"rows\":[{\"playerId\":" + p.getId() + ",\"runs\":1}]}";
        mvc.perform(post("/match_player_stats/bulk").with(organizer()).contentType(MediaType.APPLICATION_JSON).content(card))
                .andExpect(status().isConflict());
        String replace = "{\"matchId\":" + match.getId() + ",\"replaceExisting\":true,\"rows\":[{\"playerId\":" + p.getId() + ",\"runs\":1}]}";
        mvc.perform(post("/match_player_stats/bulk").with(organizer()).contentType(MediaType.APPLICATION_JSON).content(replace))
                .andExpect(status().isOk());
        String twice = "{\"matchId\":" + match.getId() + ",\"replaceExisting\":true,\"rows\":[{\"playerId\":" + p.getId()
                + "},{\"playerId\":" + p.getId() + "}]}";
        mvc.perform(post("/match_player_stats/bulk").with(organizer()).contentType(MediaType.APPLICATION_JSON).content(twice))
                .andExpect(status().isBadRequest());
    }
}
