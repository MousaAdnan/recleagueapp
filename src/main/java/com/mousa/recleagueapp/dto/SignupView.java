package com.mousa.recleagueapp.dto;

import com.mousa.recleagueapp.model.MatchSignup;
import com.mousa.recleagueapp.model.Player;
import com.mousa.recleagueapp.model.SignupStatus;

import java.time.LocalDateTime;

/**
 * A signup as the API shows it.
 *
 * @param waitlistPosition 1-based place in the queue for waitlisted players, null when confirmed
 * @param promotedAt       when the player came off the waitlist, null if confirmed straight away
 */
public record SignupView(
        Long id,
        Player player,
        LocalDateTime signedUpAt,
        SignupStatus status,
        Integer waitlistPosition,
        LocalDateTime promotedAt) {

    public static SignupView of(MatchSignup s, Integer waitlistPosition) {
        return new SignupView(s.getId(), s.getPlayer(), s.getSignedUpAt(), s.getStatus(),
                waitlistPosition, s.getPromotedAt());
    }
}
