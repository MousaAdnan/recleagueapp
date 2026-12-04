package com.mousa.recleagueapp.controller;

import com.mousa.recleagueapp.dto.FairTeamRequest;
import com.mousa.recleagueapp.dto.FairTeamResult;
import com.mousa.recleagueapp.exception.ApiException;
import com.mousa.recleagueapp.service.FairTeamService;
import com.mousa.recleagueapp.service.MatchSignupService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
public class FairTeamController {

    private final FairTeamService fairTeamService;
    private final MatchSignupService signupService;

    public FairTeamController(FairTeamService fairTeamService, MatchSignupService signupService) {
        this.fairTeamService = fairTeamService;
        this.signupService = signupService;
    }

    @PostMapping("/fair-teams/generate")
    public ResponseEntity<FairTeamResult> generate(@RequestBody FairTeamRequest req) {
        if (req.getPlayerIds() == null || req.getPlayerIds().size() < 2) {
            return ResponseEntity.badRequest().build();
        }
        return ResponseEntity.ok(fairTeamService.generateFairTeamsFromPlayerIds(req.getPlayerIds()));
    }

    /** Balanced teams from a match's confirmed players. Waitlisted players are left out. */
    @PostMapping("/matches/{matchId}/fair-teams")
    public FairTeamResult generateForMatch(@PathVariable Long matchId) {
        List<Integer> confirmed = signupService.confirmedPlayerIds(matchId);
        if (confirmed.size() < 2) {
            throw ApiException.badRequest("At least 2 confirmed players are needed to make teams");
        }
        return fairTeamService.generateFairTeamsFromPlayerIds(confirmed);
    }
}
