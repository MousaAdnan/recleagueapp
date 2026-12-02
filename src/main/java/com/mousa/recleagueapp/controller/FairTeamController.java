package com.mousa.recleagueapp.controller;

import com.mousa.recleagueapp.dto.FairTeamRequest;
import com.mousa.recleagueapp.dto.FairTeamResult;
import com.mousa.recleagueapp.service.FairTeamService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
public class FairTeamController {

    private final FairTeamService fairTeamService;

    public FairTeamController(FairTeamService fairTeamService) {
        this.fairTeamService = fairTeamService;
    }

    @PostMapping("/fair-teams/generate")
    public ResponseEntity<FairTeamResult> generate(@RequestBody FairTeamRequest req) {
        if (req.getPlayerIds() == null || req.getPlayerIds().size() < 2) {
            return ResponseEntity.badRequest().build();
        }
        return ResponseEntity.ok(fairTeamService.generateFairTeamsFromPlayerIds(req.getPlayerIds()));
    }
}
