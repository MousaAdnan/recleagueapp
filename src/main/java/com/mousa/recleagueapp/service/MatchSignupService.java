package com.mousa.recleagueapp.service;

import com.mousa.recleagueapp.dto.SignupView;
import com.mousa.recleagueapp.dto.WithdrawalResult;
import com.mousa.recleagueapp.exception.ApiException;
import com.mousa.recleagueapp.model.AuditEvent;
import com.mousa.recleagueapp.model.AuditEventType;
import com.mousa.recleagueapp.model.Match;
import com.mousa.recleagueapp.model.MatchSignup;
import com.mousa.recleagueapp.model.Player;
import com.mousa.recleagueapp.model.SignupStatus;
import com.mousa.recleagueapp.repository.MatchRepository;
import com.mousa.recleagueapp.repository.MatchSignupRepository;
import com.mousa.recleagueapp.repository.MatchTeamAssignmentRepository;
import com.mousa.recleagueapp.repository.PlayerRepository;
import com.mousa.recleagueapp.security.SignupTokens;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Match signups with an automatic waitlist.
 *
 * The first {@code capacity} players are confirmed; anyone after that is waitlisted in
 * signup order. When a confirmed player drops out (or the organizer adds spots), the
 * earliest waitlisted players are promoted in the same transaction, so there is never a
 * moment where a spot is free while someone is still queued.
 *
 * Every write locks the match row first (see {@link MatchRepository#findByIdForUpdate}),
 * which serialises concurrent signups for the same match.
 */
@Service
public class MatchSignupService {

    private final MatchSignupRepository signupRepo;
    private final MatchRepository matchRepo;
    private final PlayerRepository playerRepo;
    private final MatchTeamAssignmentRepository teamRepo;
    private final AuditService audit;
    private final Clock clock;

    public MatchSignupService(MatchSignupRepository signupRepo,
                              MatchRepository matchRepo,
                              PlayerRepository playerRepo,
                              MatchTeamAssignmentRepository teamRepo,
                              AuditService audit,
                              Clock clock) {
        this.signupRepo = signupRepo;
        this.matchRepo = matchRepo;
        this.playerRepo = playerRepo;
        this.teamRepo = teamRepo;
        this.audit = audit;
        this.clock = clock;
    }

    /** Confirmed players first, then the waitlist, each in signup order. */
    @Transactional(readOnly = true)
    public List<SignupView> list(Long matchId) {
        requireMatch(matchId);
        List<SignupView> out = new ArrayList<>();
        for (MatchSignup s : queue(matchId, SignupStatus.CONFIRMED)) {
            out.add(SignupView.of(s, null));
        }
        List<MatchSignup> waitlist = queue(matchId, SignupStatus.WAITLISTED);
        for (int i = 0; i < waitlist.size(); i++) {
            out.add(SignupView.of(waitlist.get(i), i + 1));
        }
        return out;
    }

    @Transactional(readOnly = true)
    public List<Integer> confirmedPlayerIds(Long matchId) {
        requireMatch(matchId);
        return queue(matchId, SignupStatus.CONFIRMED).stream()
                .map(s -> s.getPlayer().getId())
                .toList();
    }

    @Transactional
    public SignupView signUp(Long matchId, Integer playerId) {
        if (playerId == null) {
            throw ApiException.badRequest("playerId is required");
        }
        Match match = lockMatch(matchId);
        Player player = playerRepo.findById(playerId)
                .orElseThrow(() -> ApiException.notFound("Player not found"));

        if (signupRepo.findByMatchIdAndPlayerId(matchId, playerId).isPresent()) {
            throw ApiException.conflict(player.getName() + " is already signed up for this match");
        }

        long confirmed = signupRepo.countByMatchIdAndStatus(matchId, SignupStatus.CONFIRMED);
        boolean hasSpot = confirmed < match.getCapacity();

        MatchSignup signup = new MatchSignup();
        signup.setMatch(match);
        signup.setPlayer(player);
        signup.setSignedUpAt(LocalDateTime.now(clock));
        signup.setStatus(hasSpot ? SignupStatus.CONFIRMED : SignupStatus.WAITLISTED);
        String cancelToken = SignupTokens.newToken();
        signup.setCancelTokenHash(SignupTokens.hash(cancelToken));
        signupRepo.saveAndFlush(signup);
        audit.record(hasSpot ? AuditEventType.SIGNUP_CONFIRMED : AuditEventType.SIGNUP_WAITLISTED,
                matchId, playerId, AuditService.currentActor(), null);

        Integer position = hasSpot
                ? null
                : (int) signupRepo.countByMatchIdAndStatus(matchId, SignupStatus.WAITLISTED);
        return SignupView.of(signup, position).withCancelToken(cancelToken);
    }

    /** Organizer removal: no token needed. */
    @Transactional
    public WithdrawalResult withdraw(Long matchId, Integer playerId) {
        return withdraw(matchId, playerId, null, true);
    }

    /**
     * Removes a signup. Organizers can remove anyone; a player has to present the cancel
     * token their signup returned.
     */
    @Transactional
    public WithdrawalResult withdraw(Long matchId, Integer playerId, String cancelToken, boolean organizer) {
        Match match = lockMatch(matchId);
        MatchSignup signup = signupRepo.findByMatchIdAndPlayerId(matchId, playerId)
                .orElseThrow(() -> ApiException.notFound("That player isn't signed up for this match"));
        if (!organizer && !SignupTokens.matches(cancelToken, signup.getCancelTokenHash())) {
            throw ApiException.forbidden("Only the player who signed up, or an organiser, can remove this signup");
        }

        SignupView removed = SignupView.of(signup, null);
        signupRepo.delete(signup);
        signupRepo.flush();
        // A player who drops out comes off the published team sheet too.
        teamRepo.deleteByMatchIdAndPlayerId(matchId, playerId);
        audit.record(AuditEventType.SIGNUP_WITHDRAWN, matchId, playerId,
                organizer ? AuditService.currentActor() : AuditEvent.PLAYER, signup.getStatus().name());

        List<MatchSignup> promoted = signup.getStatus() == SignupStatus.CONFIRMED
                ? fillOpenSpots(match)
                : List.of();
        return new WithdrawalResult(removed, promoted.stream().map(s -> SignupView.of(s, null)).toList());
    }

    /**
     * Changes how many confirmed spots a match has. Raising it promotes from the waitlist.
     * Lowering it below the number already confirmed is refused rather than bumping
     * people who were told they had a spot.
     */
    @Transactional
    public List<SignupView> updateCapacity(Long matchId, int capacity) {
        Match match = lockMatch(matchId);
        long confirmed = signupRepo.countByMatchIdAndStatus(matchId, SignupStatus.CONFIRMED);
        if (capacity < confirmed) {
            throw ApiException.badRequest(
                    confirmed + " players are already confirmed; remove some before lowering the limit to " + capacity);
        }
        int previous = match.getCapacity();
        match.setCapacity(capacity);
        matchRepo.save(match);
        audit.record(AuditEventType.CAPACITY_CHANGED, matchId, null, AuditService.currentActor(),
                previous + " -> " + capacity);
        return fillOpenSpots(match).stream().map(s -> SignupView.of(s, null)).toList();
    }

    private List<MatchSignup> fillOpenSpots(Match match) {
        long confirmed = signupRepo.countByMatchIdAndStatus(match.getId(), SignupStatus.CONFIRMED);
        long open = match.getCapacity() - confirmed;
        if (open <= 0) return List.of();

        List<MatchSignup> waitlist = queue(match.getId(), SignupStatus.WAITLISTED);
        List<MatchSignup> promoted = new ArrayList<>(waitlist.subList(0, (int) Math.min(open, waitlist.size())));
        LocalDateTime now = LocalDateTime.now(clock);
        for (MatchSignup s : promoted) {
            s.setStatus(SignupStatus.CONFIRMED);
            s.setPromotedAt(now);
            audit.record(AuditEventType.SIGNUP_PROMOTED, match.getId(), s.getPlayer().getId(), AuditEvent.SYSTEM, null);
        }
        return signupRepo.saveAll(promoted);
    }

    private List<MatchSignup> queue(Long matchId, SignupStatus status) {
        return signupRepo.findByMatchIdAndStatusOrderBySignedUpAtAscIdAsc(matchId, status);
    }

    private Match lockMatch(Long matchId) {
        return matchRepo.findByIdForUpdate(matchId)
                .orElseThrow(() -> ApiException.notFound("Match not found"));
    }

    private void requireMatch(Long matchId) {
        if (!matchRepo.existsById(matchId)) {
            throw ApiException.notFound("Match not found");
        }
    }
}
