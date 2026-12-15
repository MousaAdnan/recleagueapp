package com.mousa.recleagueapp.controller;

import com.mousa.recleagueapp.dto.BulkStatsRequest;
import com.mousa.recleagueapp.exception.ApiException;
import com.mousa.recleagueapp.model.AuditEventType;
import com.mousa.recleagueapp.service.AuditService;
import com.mousa.recleagueapp.dto.MatchPlayerStatsRequest;
import com.mousa.recleagueapp.model.Match;
import com.mousa.recleagueapp.model.MatchPlayerStats;
import com.mousa.recleagueapp.model.Player;
import com.mousa.recleagueapp.repository.MatchPlayerStatsRepository;
import com.mousa.recleagueapp.repository.MatchRepository;
import com.mousa.recleagueapp.repository.PlayerRepository;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@RestController
public class MatchPlayerStatsController {

    private final MatchPlayerStatsRepository matchPlayerStatsRepository;
    private final PlayerRepository playerRepository;
    private final MatchRepository matchRepository;
    private final AuditService audit;

    public MatchPlayerStatsController(MatchPlayerStatsRepository matchPlayerStatsRepository,
                                      PlayerRepository playerRepository,
                                      MatchRepository matchRepository,
                                      AuditService audit) {
        this.audit = audit;
        this.matchPlayerStatsRepository = matchPlayerStatsRepository;
        this.playerRepository = playerRepository;
        this.matchRepository = matchRepository;
    }

    @GetMapping("/match_player_stats")
    public List<MatchPlayerStats> getAllMatchPlayerStats() {
        return matchPlayerStatsRepository.findAll();
    }

    @PostMapping("/match_player_stats")
    public ResponseEntity<MatchPlayerStats> createStats(@Valid @RequestBody MatchPlayerStatsRequest req) {
        if (req.getPlayerId() == null || req.getMatchId() == null) {
            return ResponseEntity.badRequest().build();
        }
        Optional<Player> player = playerRepository.findById(req.getPlayerId());
        Optional<Match> match = matchRepository.findById(req.getMatchId());

        if (player.isEmpty() || match.isEmpty()) {
            return ResponseEntity.badRequest().build();
        }
        if (matchPlayerStatsRepository.existsByPlayerIdAndMatchId(req.getPlayerId(), req.getMatchId())) {
            throw ApiException.conflict(player.get().getName() + " already has stats for this match. Edit that row instead.");
        }

        MatchPlayerStats stats = new MatchPlayerStats();
        stats.setPlayer(player.get());
        stats.setMatch(match.get());
        stats.setTeamName(req.getTeamName());
        stats.setRuns(req.getRuns());
        stats.setRunsConceded(req.getRunsConceded());
        stats.setWickets(req.getWickets());
        stats.setOversBowled(req.getOversBowled());
        stats.setContributions(req.getContributions());

        MatchPlayerStats saved = matchPlayerStatsRepository.save(stats);
        audit.recordStandalone(AuditEventType.STATS_SAVED, req.getMatchId(), req.getPlayerId(),
                AuditService.currentActor(), "single");
        return ResponseEntity.ok(saved);
    }

    /**
     * Saves a whole reviewed scorecard at once. Used by the scan flow, where partially
     * saving a card would leave the match with half its players recorded.
     */
    @PostMapping("/match_player_stats/bulk")
    @Transactional
    public ResponseEntity<List<MatchPlayerStats>> createBulk(@Valid @RequestBody BulkStatsRequest req) {
        if (req.getMatchId() == null || req.getRows() == null || req.getRows().isEmpty()) {
            return ResponseEntity.badRequest().build();
        }

        Optional<Match> match = matchRepository.findById(req.getMatchId());
        if (match.isEmpty()) {
            return ResponseEntity.badRequest().build();
        }

        List<MatchPlayerStats> toSave = new ArrayList<>();
        for (MatchPlayerStatsRequest row : req.getRows()) {
            if (row.getPlayerId() == null) {
                return ResponseEntity.badRequest().build();
            }
            Optional<Player> player = playerRepository.findById(row.getPlayerId());
            if (player.isEmpty()) {
                return ResponseEntity.badRequest().build();
            }

            MatchPlayerStats stats = new MatchPlayerStats();
            stats.setPlayer(player.get());
            stats.setMatch(match.get());
            stats.setTeamName(row.getTeamName());
            stats.setRuns(row.getRuns());
            stats.setRunsConceded(row.getRunsConceded());
            stats.setWickets(row.getWickets());
            stats.setOversBowled(row.getOversBowled());
            stats.setContributions(row.getContributions());
            toSave.add(stats);
        }

        long distinct = req.getRows().stream().map(MatchPlayerStatsRequest::getPlayerId).distinct().count();
        if (distinct != req.getRows().size()) {
            throw ApiException.badRequest("A player appears twice on this card");
        }
        if (!req.isReplaceExisting() && req.getRows().stream()
                .anyMatch(r -> matchPlayerStatsRepository.existsByPlayerIdAndMatchId(r.getPlayerId(), req.getMatchId()))) {
            throw ApiException.conflict("Some of these players already have stats for this match. Replace the card instead.");
        }

        if (req.isReplaceExisting()) {
            matchPlayerStatsRepository.deleteAll(
                    matchPlayerStatsRepository.findByMatchId(req.getMatchId()));
        }

        List<MatchPlayerStats> saved = matchPlayerStatsRepository.saveAll(toSave);
        audit.record(AuditEventType.STATS_SAVED, req.getMatchId(), null, AuditService.currentActor(),
                "bulk rows=" + saved.size() + (req.isReplaceExisting() ? " replace" : ""));
        return ResponseEntity.ok(saved);
    }

    /**
     * Corrects one stat row in place. The row's player and match don't change; every stat
     * value is replaced by what is sent (missing means blank).
     */
    @PatchMapping("/match_player_stats/{id}")
    @Transactional
    public MatchPlayerStats editStats(@PathVariable Long id, @Valid @RequestBody MatchPlayerStatsRequest req) {
        MatchPlayerStats stats = matchPlayerStatsRepository.findById(id)
                .orElseThrow(() -> ApiException.notFound("Stat row not found"));
        stats.setTeamName(req.getTeamName() == null ? null : req.getTeamName().strip());
        stats.setRuns(req.getRuns());
        stats.setRunsConceded(req.getRunsConceded());
        stats.setWickets(req.getWickets());
        stats.setOversBowled(req.getOversBowled());
        stats.setContributions(req.getContributions());
        audit.record(AuditEventType.STATS_EDITED, stats.getMatch().getId(), stats.getPlayer().getId(),
                AuditService.currentActor(), "edited row=" + id);
        return stats;
    }

    @DeleteMapping("/match_player_stats/{id}")
    @Transactional
    public ResponseEntity<Void> deleteStats(@PathVariable Long id) {
        MatchPlayerStats stats = matchPlayerStatsRepository.findById(id)
                .orElseThrow(() -> ApiException.notFound("Stat row not found"));
        matchPlayerStatsRepository.delete(stats);
        audit.record(AuditEventType.STATS_EDITED, stats.getMatch().getId(), stats.getPlayer().getId(),
                AuditService.currentActor(), "deleted row=" + id);
        return ResponseEntity.noContent().build();
    }
}
