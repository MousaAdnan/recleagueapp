package com.mousa.recleagueapp.controller;

import com.mousa.recleagueapp.dto.TeamSheet;
import com.mousa.recleagueapp.dto.TeamSheetRequest;
import com.mousa.recleagueapp.service.MatchTeamService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/** Published teams. Anyone can read them; only organisers publish or clear (SecurityConfig). */
@RestController
@RequestMapping("/matches/{matchId}/teams")
public class MatchTeamController {

    private final MatchTeamService teams;

    public MatchTeamController(MatchTeamService teams) {
        this.teams = teams;
    }

    @GetMapping
    public TeamSheet get(@PathVariable Long matchId) {
        return teams.get(matchId);
    }

    @PutMapping
    public TeamSheet publish(@PathVariable Long matchId, @Valid @RequestBody TeamSheetRequest body) {
        return teams.publish(matchId, body.teamA(), body.teamB());
    }

    @DeleteMapping
    public ResponseEntity<Void> clear(@PathVariable Long matchId) {
        teams.clear(matchId);
        return ResponseEntity.noContent().build();
    }
}
