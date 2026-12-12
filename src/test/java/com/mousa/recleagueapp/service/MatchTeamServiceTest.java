package com.mousa.recleagueapp.service;

import com.mousa.recleagueapp.dto.TeamSheet;
import com.mousa.recleagueapp.exception.ApiException;
import com.mousa.recleagueapp.model.AuditEventType;
import com.mousa.recleagueapp.model.Match;
import com.mousa.recleagueapp.model.Player;
import com.mousa.recleagueapp.repository.*;
import com.mousa.recleagueapp.support.PostgresTestcontainer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@Import(PostgresTestcontainer.class)
@Testcontainers(disabledWithoutDocker = true)
class MatchTeamServiceTest {

    @Autowired MatchTeamService teams;
    @Autowired MatchSignupService signupService;
    @Autowired MatchRepository matches;
    @Autowired PlayerRepository players;
    @Autowired MatchSignupRepository signups;
    @Autowired MatchPlayerStatsRepository stats;
    @Autowired MatchTeamAssignmentRepository assignments;
    @Autowired AuditEventRepository events;

    Match match;
    List<Player> p;

    @BeforeEach
    void setUp() {
        assignments.deleteAll();
        signups.deleteAll();
        stats.deleteAll();
        matches.deleteAll();
        players.deleteAll();
        events.deleteAll();

        Match m = new Match();
        m.setStartTime(LocalDateTime.now().plusDays(2));
        m.setCapacity(4);
        match = matches.save(m);
        p = new ArrayList<>();
        for (int i = 0; i < 6; i++) p.add(players.save(new Player("P" + i)));
        // P0-P3 confirmed, P4 waitlisted, P5 not signed up.
        for (int i = 0; i < 5; i++) signupService.signUp(match.getId(), p.get(i).getId());
    }

    private Integer id(int i) { return p.get(i).getId(); }

    @Test
    void noSheetMeansTwoEmptyTeams() {
        TeamSheet sheet = teams.get(match.getId());
        assertThat(sheet.teamA()).isEmpty();
        assertThat(sheet.teamB()).isEmpty();
    }

    @Test
    void publishedTeamsComeBackInListedOrder() {
        teams.publish(match.getId(), List.of(id(2), id(0)), List.of(id(3), id(1)));

        TeamSheet sheet = teams.get(match.getId());
        assertThat(sheet.teamA()).extracting(Player::getName).containsExactly("P2", "P0");
        assertThat(sheet.teamB()).extracting(Player::getName).containsExactly("P3", "P1");
        assertThat(events.findAll()).anyMatch(e -> e.getType() == AuditEventType.TEAMS_PUBLISHED);
    }

    @Test
    void publishingAgainReplacesTheSheet() {
        teams.publish(match.getId(), List.of(id(0), id(1)), List.of(id(2), id(3)));
        teams.publish(match.getId(), List.of(id(3)), List.of(id(0)));

        TeamSheet sheet = teams.get(match.getId());
        assertThat(sheet.teamA()).extracting(Player::getName).containsExactly("P3");
        assertThat(sheet.teamB()).extracting(Player::getName).containsExactly("P0");
        assertThat(assignments.count()).isEqualTo(2);
    }

    @Test
    void aPlayerOnBothTeamsIsRefused() {
        assertBadRequest(() -> teams.publish(match.getId(), List.of(id(0), id(1)), List.of(id(1))));
        assertBadRequest(() -> teams.publish(match.getId(), List.of(id(0), id(0)), List.of(id(1))));
    }

    @Test
    void unknownWaitlistedOrUnsignedPlayersAreRefused() {
        assertBadRequest(() -> teams.publish(match.getId(), List.of(id(0)), List.of(999_999)));
        assertBadRequest(() -> teams.publish(match.getId(), List.of(id(0)), List.of(id(4))));
        assertBadRequest(() -> teams.publish(match.getId(), List.of(id(0)), List.of(id(5))));
        assertThat(assignments.count()).isZero();
    }

    @Test
    void aRefusedPublishLeavesTheOldSheet() {
        teams.publish(match.getId(), List.of(id(0)), List.of(id(1)));
        assertBadRequest(() -> teams.publish(match.getId(), List.of(id(2)), List.of(id(4))));
        assertThat(teams.get(match.getId()).teamA()).extracting(Player::getName).containsExactly("P0");
    }

    @Test
    void unknownMatchIsNotFound() {
        assertThatThrownBy(() -> teams.get(123_456L))
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.getStatus()).isEqualTo(HttpStatus.NOT_FOUND));
    }

    @Test
    void clearingRemovesTheSheet() {
        teams.publish(match.getId(), List.of(id(0)), List.of(id(1)));
        teams.clear(match.getId());
        assertThat(teams.get(match.getId()).isEmpty()).isTrue();
    }

    @Test
    void aPlayerWhoWithdrawsComesOffTheSheet() {
        teams.publish(match.getId(), List.of(id(0), id(2)), List.of(id(1), id(3)));
        signupService.withdraw(match.getId(), id(2));

        TeamSheet sheet = teams.get(match.getId());
        assertThat(sheet.teamA()).extracting(Player::getName).containsExactly("P0");
        assertThat(sheet.teamB()).extracting(Player::getName).containsExactly("P1", "P3");
    }

    @Test
    void deletingTheMatchDeletesItsSheet() {
        teams.publish(match.getId(), List.of(id(0)), List.of(id(1)));
        signups.deleteAll();
        matches.deleteById(match.getId());
        assertThat(assignments.count()).isZero();
    }

    private static void assertBadRequest(Runnable r) {
        assertThatThrownBy(r::run)
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST));
    }
}
