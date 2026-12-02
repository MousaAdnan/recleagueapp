package com.mousa.recleagueapp.service;

import com.mousa.recleagueapp.dto.UsageMetrics;
import com.mousa.recleagueapp.model.AuditEvent;
import com.mousa.recleagueapp.model.AuditEventType;
import com.mousa.recleagueapp.model.SignupStatus;
import com.mousa.recleagueapp.repository.AuditEventRepository;
import com.mousa.recleagueapp.repository.PlayerRepository;
import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

/** Counts real league usage. Nothing here estimates or extrapolates. */
@Service
public class UsageMetricsService {

    private static final List<AuditEventType> JOINS =
            List.of(AuditEventType.SIGNUP_CONFIRMED, AuditEventType.SIGNUP_WAITLISTED);

    private final EntityManager em;
    private final PlayerRepository players;
    private final AuditEventRepository events;

    public UsageMetricsService(EntityManager em, PlayerRepository players, AuditEventRepository events) {
        this.em = em;
        this.players = players;
        this.events = events;
    }

    @Transactional(readOnly = true)
    public UsageMetrics compute(LocalDate fromDate, LocalDate toDate) {
        LocalDateTime from = fromDate.atStartOfDay();
        LocalDateTime to = toDate.atTime(LocalTime.MAX);

        long activePlayers = count("""
                select count(distinct p.id) from Player p
                where p.id in (select s.player.id from MatchSignup s where s.match.startTime between :from and :to)
                   or p.id in (select st.player.id from MatchPlayerStats st where st.match.startTime between :from and :to)
                """, from, to);

        long matchesInRange = count("select count(m) from Match m where m.startTime between :from and :to", from, to);
        long matchesWithSignups = count("""
                select count(distinct s.match.id) from MatchSignup s where s.match.startTime between :from and :to
                """, from, to);
        long matchesWithStats = count("""
                select count(distinct st.match.id) from MatchPlayerStats st where st.match.startTime between :from and :to
                """, from, to);

        long confirmed = signupCount(SignupStatus.CONFIRMED, from, to);
        long waitlisted = signupCount(SignupStatus.WAITLISTED, from, to);
        long totalSignups = confirmed + waitlisted;
        double avg = matchesWithSignups == 0 ? 0 : Math.round(10.0 * totalSignups / matchesWithSignups) / 10.0;

        long joins = events.countByTypeInAndOccurredAtBetween(JOINS, from, to);
        long selfJoins = events.countByTypeInAndActorAndOccurredAtBetween(JOINS, AuditEvent.PLAYER, from, to);
        long withdrawals = byType(AuditEventType.SIGNUP_WITHDRAWN, from, to);
        long selfWithdrawals = events.countByTypeInAndActorAndOccurredAtBetween(
                List.of(AuditEventType.SIGNUP_WITHDRAWN), AuditEvent.PLAYER, from, to);

        return new UsageMetrics(
                fromDate, toDate,
                events.firstEventAt().orElse(null),
                new UsageMetrics.Players(players.count(), activePlayers),
                new UsageMetrics.Matches(matchesInRange, matchesWithSignups, matchesWithStats),
                new UsageMetrics.Signups(totalSignups, confirmed, waitlisted, avg),
                new UsageMetrics.Activity(
                        joins, selfJoins, joins - selfJoins,
                        byType(AuditEventType.SIGNUP_WAITLISTED, from, to),
                        byType(AuditEventType.SIGNUP_PROMOTED, from, to),
                        withdrawals, selfWithdrawals,
                        byType(AuditEventType.TEAMS_GENERATED, from, to),
                        byType(AuditEventType.SCORECARD_SCANNED, from, to),
                        byType(AuditEventType.STATS_SAVED, from, to)));
    }

    private long byType(AuditEventType type, LocalDateTime from, LocalDateTime to) {
        return events.countByTypeAndOccurredAtBetween(type, from, to);
    }

    private long signupCount(SignupStatus status, LocalDateTime from, LocalDateTime to) {
        return em.createQuery("""
                        select count(s) from MatchSignup s
                        where s.status = :status and s.match.startTime between :from and :to
                        """, Long.class)
                .setParameter("status", status)
                .setParameter("from", from)
                .setParameter("to", to)
                .getSingleResult();
    }

    private long count(String jpql, LocalDateTime from, LocalDateTime to) {
        return em.createQuery(jpql, Long.class)
                .setParameter("from", from)
                .setParameter("to", to)
                .getSingleResult();
    }
}
