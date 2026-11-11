package com.mousa.recleagueapp.service;

import com.mousa.recleagueapp.model.AuditEvent;
import com.mousa.recleagueapp.model.AuditEventType;
import com.mousa.recleagueapp.repository.AuditEventRepository;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;

/**
 * Records league activity. Events join the caller's transaction, so a rolled-back signup
 * leaves no event behind.
 */
@Service
public class AuditService {

    private final AuditEventRepository events;
    private final Clock clock;

    public AuditService(AuditEventRepository events, Clock clock) {
        this.events = events;
        this.clock = clock;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void record(AuditEventType type, Long matchId, Integer playerId, String actor, String detail) {
        events.save(new AuditEvent(LocalDateTime.now(clock), type, matchId, playerId, actor, detail));
    }

    /** Same, in its own transaction, for callers that don't have one. */
    @Transactional
    public void recordStandalone(AuditEventType type, Long matchId, Integer playerId, String actor, String detail) {
        record(type, matchId, playerId, actor, detail);
    }

    /** How a signed-in user is named in the audit log: email when there is one, else the user id. */
    public static String actorFor(String email, String userId) {
        String actor = email != null && !email.isBlank() ? email : userId;
        return actor == null ? AuditEvent.PLAYER : (actor.length() > 255 ? actor.substring(0, 255) : actor);
    }

    /** The logged-in organizer's username, or {@link AuditEvent#PLAYER} for anonymous requests. */
    public static String currentActor() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || auth.getName() == null
                || "anonymousUser".equals(auth.getName())) {
            return AuditEvent.PLAYER;
        }
        return auth.getName();
    }
}
