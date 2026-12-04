package com.mousa.recleagueapp.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.mousa.recleagueapp.model.MatchSignup;
import com.mousa.recleagueapp.model.Player;
import com.mousa.recleagueapp.model.SignupStatus;

import java.time.LocalDateTime;

/**
 * A signup as the API shows it.
 *
 * @param waitlistPosition 1-based place in the queue for waitlisted players, null when confirmed
 * @param promotedAt       when the player came off the waitlist, null if confirmed straight away
 * @param cancelToken      only in the response to the signup itself: lets that player withdraw later
 */
public record SignupView(
        Long id,
        Player player,
        LocalDateTime signedUpAt,
        SignupStatus status,
        Integer waitlistPosition,
        LocalDateTime promotedAt,
        @JsonInclude(JsonInclude.Include.NON_NULL) String cancelToken) {

    public static SignupView of(MatchSignup s, Integer waitlistPosition) {
        return new SignupView(s.getId(), s.getPlayer(), s.getSignedUpAt(), s.getStatus(),
                waitlistPosition, s.getPromotedAt(), null);
    }

    public SignupView withCancelToken(String token) {
        return new SignupView(id, player, signedUpAt, status, waitlistPosition, promotedAt, token);
    }
}
