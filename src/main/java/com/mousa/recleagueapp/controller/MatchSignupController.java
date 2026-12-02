package com.mousa.recleagueapp.controller;

import com.mousa.recleagueapp.dto.SignupView;
import com.mousa.recleagueapp.dto.WithdrawalResult;
import com.mousa.recleagueapp.service.MatchSignupService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
public class MatchSignupController {

    public record SignupRequest(Integer playerId) {}

    private final MatchSignupService signupService;

    public MatchSignupController(MatchSignupService signupService) {
        this.signupService = signupService;
    }

    /** Confirmed players then the waitlist; waitlisted entries carry their queue position. */
    @GetMapping("/matches/{matchId}/signups")
    public List<SignupView> getSignups(@PathVariable Long matchId) {
        return signupService.list(matchId);
    }

    /** Signs a player up. Once the match is full they go on the waitlist instead of being refused. */
    @PostMapping("/matches/{matchId}/signups")
    @ResponseStatus(HttpStatus.CREATED)
    public SignupView addSignup(@PathVariable Long matchId, @RequestBody SignupRequest body) {
        return signupService.signUp(matchId, body.playerId());
    }

    /** Removes a signup; if it held a spot, the next waitlisted player is promoted. */
    @DeleteMapping("/matches/{matchId}/signups/{playerId}")
    public WithdrawalResult removeSignup(@PathVariable Long matchId, @PathVariable Integer playerId) {
        return signupService.withdraw(matchId, playerId);
    }
}
