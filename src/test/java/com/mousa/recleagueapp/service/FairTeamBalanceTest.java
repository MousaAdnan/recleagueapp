package com.mousa.recleagueapp.service;

import com.mousa.recleagueapp.dto.FairTeamResult;
import com.mousa.recleagueapp.model.MatchPlayerStats;
import com.mousa.recleagueapp.model.Player;
import com.mousa.recleagueapp.repository.MatchPlayerStatsRepository;
import com.mousa.recleagueapp.repository.PlayerRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Properties of the team generator that should hold for any roster. */
class FairTeamBalanceTest {

    final MatchPlayerStatsRepository statsRepo = mock(MatchPlayerStatsRepository.class);
    final PlayerRepository playerRepo = mock(PlayerRepository.class);
    final FairTeamService service = new FairTeamService(statsRepo, playerRepo);

    @ParameterizedTest
    @ValueSource(ints = {2, 3, 5, 7, 9, 15})
    void oddAndSmallRostersSplitWithinOneAndUseEveryoneOnce(int n) {
        List<Player> roster = roster(n);
        history(roster, new Random(n));

        FairTeamResult r = service.generateFairTeamsFromPlayerIds(ids(roster));

        assertThat(Math.abs(r.getTeamA().size() - r.getTeamB().size())).isLessThanOrEqualTo(1);
        assertThat(r.getTeamA().size() + r.getTeamB().size()).isEqualTo(n);
        Set<Integer> seen = new HashSet<>();
        Stream.concat(r.getTeamA().stream(), r.getTeamB().stream()).forEach(p -> assertThat(seen.add(p.getId())).isTrue());
        assertThat(seen).containsExactlyInAnyOrderElementsOf(ids(roster));
    }

    @Test
    void playersWithNoHistoryGetABaselineAndAreSpreadEvenly() {
        List<Player> roster = roster(8);
        when(playerRepo.findAllById(anyList())).thenReturn(roster);
        when(statsRepo.findByPlayerIdIn(anyList())).thenReturn(List.of());

        FairTeamResult r = service.generateFairTeamsFromPlayerIds(ids(roster));

        assertThat(r.getTeamA()).hasSize(4);
        assertThat(r.getTeamB()).hasSize(4);
        assertThat(r.getTeamAScore()).isEqualTo(r.getTeamBScore());
        assertThat(r.getTeamAScore()).isGreaterThan(0);
    }

    @Test
    void newPlayersDontAllEndUpTogether() {
        // 6 regulars with history and 4 newcomers: newcomers should be split 2-2.
        List<Player> roster = roster(10);
        List<Player> regulars = roster.subList(0, 6);
        List<MatchPlayerStats> rows = new ArrayList<>();
        for (Player p : regulars) rows.addAll(games(p, 6, 20, 1, 2.0, 14));
        when(playerRepo.findAllById(anyList())).thenReturn(roster);
        when(statsRepo.findByPlayerIdIn(anyList())).thenReturn(rows);

        FairTeamResult r = service.generateFairTeamsFromPlayerIds(ids(roster));

        long newcomersInA = r.getTeamA().stream().filter(p -> p.getId() > 6).count();
        assertThat(newcomersInA).isEqualTo(2);
    }

    @ParameterizedTest
    @ValueSource(longs = {1, 2, 3, 4, 5, 6, 7, 8})
    void beatsOrMatchesASnakeDraftOnOverallStrength(long seed) {
        // The usual by-hand method: rank by strength, pick A B B A A B B A ...
        List<Player> roster = roster(14);
        double[] strength = history(roster, new Random(seed));

        FairTeamResult r = service.generateFairTeamsFromPlayerIds(ids(roster));

        double generatedGap = Math.abs(r.getTeamAScore() - r.getTeamBScore());
        assertThat(generatedGap).isLessThanOrEqualTo(snakeDraftGap(strength) + 1e-9);
    }

    @Test
    void sameInputGivesTheSameTeams() {
        List<Player> roster = roster(12);
        history(roster, new Random(42));

        FairTeamResult first = service.generateFairTeamsFromPlayerIds(ids(roster));
        FairTeamResult second = service.generateFairTeamsFromPlayerIds(ids(roster));

        assertThat(ids(first.getTeamA())).isEqualTo(ids(second.getTeamA()));
    }

    @Test
    @Timeout(value = 5, unit = TimeUnit.SECONDS)
    void aFullSixteenPlayerMatchIsQuick() {
        List<Player> roster = roster(16);
        history(roster, new Random(16));
        FairTeamResult r = service.generateFairTeamsFromPlayerIds(ids(roster));
        assertThat(r.getTeamA()).hasSize(8);
    }

    // ── helpers ──────────────────────────────────────────────────────────────

    private static List<Player> roster(int n) {
        List<Player> out = new ArrayList<>();
        for (int i = 1; i <= n; i++) {
            Player p = new Player("P" + i);
            p.setId(i);
            out.add(p);
        }
        return out;
    }

    private static List<Integer> ids(List<Player> players) {
        return players.stream().map(Player::getId).toList();
    }

    /**
     * Gives each player a few identical games with random contributions, so their overall
     * strength (contributions per game) is known exactly. Returns those strengths.
     */
    private double[] history(List<Player> roster, Random rnd) {
        double[] strength = new double[roster.size()];
        List<MatchPlayerStats> rows = new ArrayList<>();
        for (int i = 0; i < roster.size(); i++) {
            int contributions = 1 + rnd.nextInt(15);
            strength[i] = contributions;
            rows.addAll(games(roster.get(i), contributions, rnd.nextInt(40), rnd.nextInt(4), 2.0, 10 + rnd.nextInt(15)));
        }
        when(playerRepo.findAllById(anyList())).thenReturn(roster);
        when(statsRepo.findByPlayerIdIn(anyList())).thenReturn(rows);
        return strength;
    }

    private static double snakeDraftGap(double[] strength) {
        double[] sorted = strength.clone();
        java.util.Arrays.sort(sorted);
        double a = 0, b = 0;
        for (int i = 0; i < sorted.length; i++) {
            double s = sorted[sorted.length - 1 - i];
            int round = i / 2;
            boolean pickA = (round % 2 == 0) == (i % 2 == 0);
            if (pickA) a += s; else b += s;
        }
        return Math.abs(a - b);
    }

    private static List<MatchPlayerStats> games(Player p, int contributions, int runs, int wickets,
                                                double overs, int conceded) {
        List<MatchPlayerStats> out = new ArrayList<>();
        for (int g = 0; g < 3; g++) {
            MatchPlayerStats s = new MatchPlayerStats();
            s.setPlayer(p);
            s.setContributions(contributions);
            s.setRuns(runs);
            s.setWickets(wickets);
            s.setOversBowled(overs);
            s.setRunsConceded(conceded);
            out.add(s);
        }
        return out;
    }
}
