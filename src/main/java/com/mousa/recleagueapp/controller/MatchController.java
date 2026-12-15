package com.mousa.recleagueapp.controller;

import com.mousa.recleagueapp.dto.MatchCreateRequest;
import com.mousa.recleagueapp.dto.MatchUpdateRequest;
import com.mousa.recleagueapp.exception.ApiException;
import com.mousa.recleagueapp.repository.PlayerRepository;
import com.mousa.recleagueapp.model.AuditEventType;
import com.mousa.recleagueapp.model.Match;
import com.mousa.recleagueapp.repository.MatchPlayerStatsRepository;
import com.mousa.recleagueapp.repository.MatchRepository;
import com.mousa.recleagueapp.repository.MatchSignupRepository;
import com.mousa.recleagueapp.repository.MatchTeamAssignmentRepository;
import com.mousa.recleagueapp.repository.MatchPostRepository;
import com.mousa.recleagueapp.service.AuditService;
import com.mousa.recleagueapp.service.MatchSignupService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
public class MatchController {
    private final MatchRepository matchRepository;
    private final MatchPlayerStatsRepository statsRepository;
    private final MatchSignupRepository signupRepository;
    private final MatchSignupService signupService;
    private final MatchTeamAssignmentRepository teamRepository;
    private final MatchPostRepository postRepository;
    private final PlayerRepository playerRepository;
    private final AuditService audit;

    public MatchController(MatchRepository matchRepository,
                           MatchPlayerStatsRepository statsRepository,
                           MatchSignupRepository signupRepository,
                           MatchSignupService signupService,
                           MatchTeamAssignmentRepository teamRepository,
                           MatchPostRepository postRepository,
                           PlayerRepository playerRepository,
                           AuditService audit) {
        this.playerRepository = playerRepository;
        this.postRepository = postRepository;
        this.teamRepository = teamRepository;
        this.audit = audit;
        this.matchRepository = matchRepository;
        this.statsRepository = statsRepository;
        this.signupRepository = signupRepository;
        this.signupService = signupService;
    }

    @GetMapping("/matches")
    public List<Match> getAllMatches() {
        return matchRepository.findAll();
    }

    @PostMapping("/matches")
    @Transactional
    public Match createMatch(@Valid @RequestBody MatchCreateRequest req) {
        requirePlayer(req.momId());
        Match match = new Match();
        match.setStartTime(req.startTime());
        if (req.location() != null && !req.location().isBlank()) match.setLocation(req.location().strip());
        match.setPitch(req.pitch());
        match.setTeamA(blankToNull(req.teamA()));
        match.setTeamB(blankToNull(req.teamB()));
        match.setResult(blankToNull(req.result()));
        match.setMomId(req.momId());
        match.setCapacity(req.capacity() != null ? req.capacity() : Match.DEFAULT_CAPACITY);
        Match saved = matchRepository.save(match);
        audit.record(AuditEventType.MATCH_CREATED, saved.getId(), null, AuditService.currentActor(), null);
        return saved;
    }

    @PatchMapping("/matches/{id}")
    @Transactional
    public ResponseEntity<Match> updateMatch(@PathVariable Long id, @Valid @RequestBody MatchUpdateRequest updates) {
        if (!matchRepository.existsById(id)) {
            return ResponseEntity.notFound().build();
        }
        requirePlayer(updates.momId());
        // Capacity goes through the signup service so a bigger match promotes from the waitlist.
        if (updates.capacity() != null) {
            signupService.updateCapacity(id, updates.capacity());
        }
        Match match = matchRepository.findById(id).orElseThrow();
        if (updates.teamA()     != null) match.setTeamA(updates.teamA());
        if (updates.teamB()     != null) match.setTeamB(updates.teamB());
        if (updates.result()    != null) match.setResult(updates.result());
        if (updates.momId()     != null) match.setMomId(updates.momId());
        if (updates.location()  != null) match.setLocation(updates.location());
        if (updates.pitch()     != null) match.setPitch(updates.pitch());
        if (updates.startTime() != null) match.setStartTime(updates.startTime());
        return ResponseEntity.ok(matchRepository.save(match));
    }

    @DeleteMapping("/matches/{id}")
    @Transactional
    public ResponseEntity<Void> deleteMatch(@PathVariable Long id) {
        if (!matchRepository.existsById(id)) {
            return ResponseEntity.notFound().build();
        }
        teamRepository.deleteByMatchId(id);
        postRepository.deleteByMatchId(id);
        signupRepository.deleteByMatchId(id);
        statsRepository.deleteAll(statsRepository.findByMatchId(id));
        matchRepository.deleteById(id);
        return ResponseEntity.noContent().build();
    }

    private void requirePlayer(Long momId) {
        if (momId != null && (momId > Integer.MAX_VALUE || !playerRepository.existsById(momId.intValue()))) {
            throw ApiException.badRequest("Man of the match must be a player on the roster");
        }
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.strip();
    }
}
