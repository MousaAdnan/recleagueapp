package com.mousa.recleagueapp.service;

import com.mousa.recleagueapp.dto.TeamSheet;
import com.mousa.recleagueapp.exception.ApiException;
import com.mousa.recleagueapp.model.AuditEventType;
import com.mousa.recleagueapp.model.MatchTeamAssignment;
import com.mousa.recleagueapp.model.Player;
import com.mousa.recleagueapp.repository.MatchRepository;
import com.mousa.recleagueapp.repository.MatchTeamAssignmentRepository;
import com.mousa.recleagueapp.repository.PlayerRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Published team sheets: who is on which side for a match, visible to everyone. */
@Service
public class MatchTeamService {

    private final MatchTeamAssignmentRepository assignments;
    private final MatchRepository matches;
    private final PlayerRepository players;
    private final MatchSignupService signups;
    private final AuditService audit;

    public MatchTeamService(MatchTeamAssignmentRepository assignments, MatchRepository matches,
                            PlayerRepository players, MatchSignupService signups, AuditService audit) {
        this.assignments = assignments;
        this.matches = matches;
        this.players = players;
        this.signups = signups;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public TeamSheet get(Long matchId) {
        requireMatch(matchId);
        List<Player> a = new ArrayList<>();
        List<Player> b = new ArrayList<>();
        for (MatchTeamAssignment row : assignments.findByMatchIdOrderByIdAsc(matchId)) {
            (MatchTeamAssignment.TEAM_A.equals(row.getTeam()) ? a : b).add(row.getPlayer());
        }
        return new TeamSheet(a, b);
    }

    /**
     * Replaces the match's published teams in one go. Every player must be a confirmed
     * signup for the match and appear only once across both sides.
     */
    @Transactional
    public TeamSheet publish(Long matchId, List<Integer> teamA, List<Integer> teamB) {
        requireMatch(matchId);
        Set<Integer> seen = new HashSet<>();
        for (Integer id : concat(teamA, teamB)) {
            if (!seen.add(id)) {
                throw ApiException.badRequest("A player can only be on one team, once");
            }
        }
        Map<Integer, Player> found = players.findAllById(seen).stream()
                .collect(Collectors.toMap(Player::getId, Function.identity()));
        if (found.size() != seen.size()) {
            throw ApiException.badRequest("Unknown player in the teams");
        }
        Set<Integer> confirmed = new HashSet<>(signups.confirmedPlayerIds(matchId));
        if (!confirmed.containsAll(seen)) {
            throw ApiException.badRequest("Only confirmed players for this match can be put in a team");
        }

        assignments.deleteByMatchId(matchId);
        List<MatchTeamAssignment> rows = new ArrayList<>();
        teamA.forEach(id -> rows.add(new MatchTeamAssignment(matchId, found.get(id), MatchTeamAssignment.TEAM_A)));
        teamB.forEach(id -> rows.add(new MatchTeamAssignment(matchId, found.get(id), MatchTeamAssignment.TEAM_B)));
        assignments.saveAll(rows);

        audit.record(AuditEventType.TEAMS_PUBLISHED, matchId, null, AuditService.currentActor(),
                "teamA=" + teamA.size() + ",teamB=" + teamB.size());
        return new TeamSheet(teamA.stream().map(found::get).toList(), teamB.stream().map(found::get).toList());
    }

    @Transactional
    public void clear(Long matchId) {
        requireMatch(matchId);
        assignments.deleteByMatchId(matchId);
    }

    private void requireMatch(Long matchId) {
        if (!matches.existsById(matchId)) {
            throw ApiException.notFound("Match not found");
        }
    }

    private static List<Integer> concat(List<Integer> a, List<Integer> b) {
        List<Integer> all = new ArrayList<>(a);
        all.addAll(b);
        return all;
    }
}
