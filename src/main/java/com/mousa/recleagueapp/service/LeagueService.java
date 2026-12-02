package com.mousa.recleagueapp.service;

import com.mousa.recleagueapp.exception.ApiException;
import com.mousa.recleagueapp.model.AuditEventType;
import com.mousa.recleagueapp.model.League;
import com.mousa.recleagueapp.model.LeagueMember;
import com.mousa.recleagueapp.model.LeagueRole;
import com.mousa.recleagueapp.repository.LeagueMemberRepository;
import com.mousa.recleagueapp.repository.LeagueRepository;
import com.mousa.recleagueapp.security.SignupTokens;
import com.mousa.recleagueapp.util.PlainText;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;

/**
 * The league and its members. There is one league (by slug, {@code app.league.slug});
 * matches, players and stats are not scoped per league.
 */
@Service
public class LeagueService {

    public static final int DISPLAY_NAME_MAX = 60;
    private static final SecureRandom RANDOM = new SecureRandom();

    private final LeagueRepository leagues;
    private final LeagueMemberRepository members;
    private final AuditService audit;
    private final Clock clock;
    private final String slug;
    private volatile Long leagueId;

    public LeagueService(LeagueRepository leagues, LeagueMemberRepository members, AuditService audit,
                         Clock clock, @Value("${app.league.slug:dads-v-lads}") String slug) {
        this.leagues = leagues;
        this.members = members;
        this.audit = audit;
        this.clock = clock;
        this.slug = slug;
    }

    @Transactional(readOnly = true)
    public League league() {
        return leagues.findById(leagueId()).orElseThrow();
    }

    public Long leagueId() {
        Long id = leagueId;
        if (id == null) {
            id = leagues.findBySlug(slug)
                    .orElseThrow(() -> new IllegalStateException("No league with slug '" + slug + "'"))
                    .getId();
            leagueId = id;
        }
        return id;
    }

    @Transactional(readOnly = true)
    public Optional<LeagueMember> membership(String userId) {
        if (userId == null || userId.isBlank()) return Optional.empty();
        return members.findByLeagueIdAndUserId(leagueId(), userId);
    }

    /**
     * Makes sure a user whose Supabase {@code app_metadata.role} is "organizer" has an ADMIN
     * row, so the first admin (set from the Supabase dashboard) shows up in the register.
     */
    @Transactional
    public LeagueMember ensureBootstrapAdmin(String userId, String email) {
        Optional<LeagueMember> existing = members.findByLeagueIdAndUserId(leagueId(), userId);
        if (existing.isPresent()) {
            LeagueMember m = existing.get();
            if (m.getRole() != LeagueRole.ADMIN) m.setRole(LeagueRole.ADMIN);
            return m;
        }
        LeagueMember m = members.save(new LeagueMember(leagueId(), userId, email,
                defaultDisplayName(email), LeagueRole.ADMIN, LocalDateTime.now(clock)));
        audit.record(AuditEventType.MEMBER_JOINED, null, null, AuditService.actorFor(email, userId), "bootstrap admin");
        return m;
    }

    /** Joins the league with its invite code. */
    @Transactional
    public LeagueMember join(String userId, String email, String code, String displayName) {
        if (userId == null || userId.isBlank()) {
            throw ApiException.forbidden("Log in to join the league");
        }
        String name = PlainText.line(displayName, DISPLAY_NAME_MAX, "Display name");
        League league = leagues.lockById(leagueId()).orElseThrow();
        if (!codeMatches(code, league.getInviteCode())) {
            throw ApiException.forbidden("That invite code isn't right. Ask an admin for the current link.");
        }
        if (members.findByLeagueIdAndUserId(league.getId(), userId).isPresent()) {
            throw ApiException.conflict("You're already a member");
        }
        LeagueMember m = members.save(new LeagueMember(league.getId(), userId, email, name,
                LeagueRole.MEMBER, LocalDateTime.now(clock)));
        audit.record(AuditEventType.MEMBER_JOINED, null, null, AuditService.actorFor(email, userId), null);
        return m;
    }

    @Transactional(readOnly = true)
    public List<LeagueMember> members() {
        return members.findByLeagueIdOrderByJoinedAtAscIdAsc(leagueId());
    }

    @Transactional
    public LeagueMember changeRole(Long memberId, LeagueRole role) {
        if (role == null) throw ApiException.badRequest("Role must be MEMBER or ADMIN");
        leagues.lockById(leagueId()).orElseThrow();
        LeagueMember m = members.findByIdAndLeagueId(memberId, leagueId())
                .orElseThrow(() -> ApiException.notFound("Member not found"));
        if (m.getRole() == role) return m;
        if (m.getRole() == LeagueRole.ADMIN) requireAnotherAdmin();
        m.setRole(role);
        audit.record(AuditEventType.MEMBER_ROLE_CHANGED, null, null, AuditService.currentActor(),
                "member=" + m.getId() + ",role=" + role);
        return m;
    }

    @Transactional
    public void remove(Long memberId) {
        leagues.lockById(leagueId()).orElseThrow();
        LeagueMember m = members.findByIdAndLeagueId(memberId, leagueId())
                .orElseThrow(() -> ApiException.notFound("Member not found"));
        if (m.getRole() == LeagueRole.ADMIN) requireAnotherAdmin();
        members.delete(m);
        audit.record(AuditEventType.MEMBER_REMOVED, null, null, AuditService.currentActor(), "member=" + m.getId());
    }

    @Transactional(readOnly = true)
    public String inviteCode() {
        return league().getInviteCode();
    }

    /** A new invite code; links with the old one stop working. */
    @Transactional
    public String rotateInviteCode() {
        League league = leagues.lockById(leagueId()).orElseThrow();
        byte[] bytes = new byte[16];
        RANDOM.nextBytes(bytes);
        league.setInviteCode(HexFormat.of().formatHex(bytes));
        audit.record(AuditEventType.INVITE_ROTATED, null, null, AuditService.currentActor(), null);
        return league.getInviteCode();
    }

    private void requireAnotherAdmin() {
        if (members.countByLeagueIdAndRole(leagueId(), LeagueRole.ADMIN) <= 1) {
            throw ApiException.conflict("The league needs at least one admin. Promote someone else first.");
        }
    }

    /** Constant-time, so response timing doesn't leak how much of a guessed code was right. */
    static boolean codeMatches(String given, String actual) {
        if (given == null || actual == null) return false;
        byte[] a = SignupTokens.hash(given.strip()).getBytes(StandardCharsets.UTF_8);
        byte[] b = SignupTokens.hash(actual).getBytes(StandardCharsets.UTF_8);
        return MessageDigest.isEqual(a, b);
    }

    private static String defaultDisplayName(String email) {
        if (email == null || email.isBlank()) return "Organiser";
        String local = email.substring(0, Math.max(0, email.indexOf('@') > 0 ? email.indexOf('@') : email.length()));
        String cleaned = local.replaceAll("[^\\p{L}\\p{N} ._-]", "").strip();
        if (cleaned.isEmpty()) return "Organiser";
        return cleaned.length() > DISPLAY_NAME_MAX ? cleaned.substring(0, DISPLAY_NAME_MAX) : cleaned;
    }
}
