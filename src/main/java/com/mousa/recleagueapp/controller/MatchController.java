package com.mousa.recleagueapp.controller;

import com.mousa.recleagueapp.model.Match;
import com.mousa.recleagueapp.repository.MatchPlayerStatsRepository;
import com.mousa.recleagueapp.repository.MatchRepository;
import com.mousa.recleagueapp.repository.MatchSignupRepository;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
public class MatchController {
    private final MatchRepository matchRepository;
    private final MatchPlayerStatsRepository statsRepository;
    private final MatchSignupRepository signupRepository;

    public MatchController(MatchRepository matchRepository,
                           MatchPlayerStatsRepository statsRepository,
                           MatchSignupRepository signupRepository) {
        this.matchRepository = matchRepository;
        this.statsRepository = statsRepository;
        this.signupRepository = signupRepository;
    }

    @GetMapping("/matches")
    public List<Match> getAllMatches() {
        return matchRepository.findAll();
    }

    @PostMapping("/matches")
    public Match createMatch(@RequestBody Match match) {
        match.setId(null);
        return matchRepository.save(match);
    }

    @PatchMapping("/matches/{id}")
    public ResponseEntity<Match> updateMatch(@PathVariable Long id, @RequestBody Match updates) {
        return matchRepository.findById(id).map(match -> {
            if (updates.getTeamA()     != null) match.setTeamA(updates.getTeamA());
            if (updates.getTeamB()     != null) match.setTeamB(updates.getTeamB());
            if (updates.getResult()    != null) match.setResult(updates.getResult());
            if (updates.getMomId()     != null) match.setMomId(updates.getMomId());
            if (updates.getLocation()  != null) match.setLocation(updates.getLocation());
            if (updates.getPitch()     != null) match.setPitch(updates.getPitch());
            if (updates.getStartTime() != null) match.setStartTime(updates.getStartTime());
            return ResponseEntity.ok(matchRepository.save(match));
        }).orElse(ResponseEntity.notFound().build());
    }

    @DeleteMapping("/matches/{id}")
    @Transactional
    public ResponseEntity<Void> deleteMatch(@PathVariable Long id) {
        if (!matchRepository.existsById(id)) {
            return ResponseEntity.notFound().build();
        }
        signupRepository.deleteAll(signupRepository.findByMatchIdOrderBySignedUpAtAsc(id));
        statsRepository.deleteAll(statsRepository.findByMatchId(id));
        matchRepository.deleteById(id);
        return ResponseEntity.noContent().build();
    }
}
