package com.mousa.recleagueapp.controller;

import com.mousa.recleagueapp.dto.SignupView;
import com.mousa.recleagueapp.dto.WithdrawalResult;
import com.mousa.recleagueapp.security.SecurityConfig;
import com.mousa.recleagueapp.service.MatchSignupService;
import org.springframework.security.core.Authentication;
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

    /**
     * Removes a signup; if it held a spot, the next waitlisted player is promoted.
     * Players send the cancel token from their signup in {@code X-Signup-Token};
     * organizers don't need one.
     */
    @DeleteMapping("/matches/{matchId}/signups/{playerId}")
    public WithdrawalResult removeSignup(@PathVariable Long matchId,
                                         @PathVariable Integer playerId,
                                         @RequestHeader(value = "X-Signup-Token", required = false) String cancelToken,
                                         Authentication auth) {
        return signupService.withdraw(matchId, playerId, cancelToken, isOrganizer(auth));
    }

    private static boolean isOrganizer(Authentication auth) {
        return auth != null && auth.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals("ROLE_" + SecurityConfig.ORGANIZER));
    }
}
