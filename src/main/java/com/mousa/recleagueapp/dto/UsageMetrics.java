package com.mousa.recleagueapp.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * League usage over a date range, counted from the database. Figures under
 * {@code activity} come from the audit log, which only covers activity since
 * {@code trackingSince}; figures elsewhere come from the league's own tables.
 */
public record UsageMetrics(
        LocalDate from,
        LocalDate to,
        LocalDateTime trackingSince,
        Players players,
        Matches matches,
        Signups signups,
        Activity activity) {

    /** @param active players who signed up for, or have stats in, a match in the range */
    public record Players(long total, long active) {}

    public record Matches(long inRange, long withSignups, long withStats) {}

    /** Signups currently held for matches in the range (withdrawn ones are gone). */
    public record Signups(long total, long confirmed, long waitlisted, double averagePerMatch) {}

    /**
     * From the audit log, by when it happened.
     *
     * @param selfServiceSignups  signups players made themselves, without an organizer
     * @param autoPromotions      waitlisted players moved into a spot with no one doing it by hand
     * @param selfServiceWithdrawals withdrawals players made themselves
     */
    public record Activity(
            long signups,
            long selfServiceSignups,
            long organizerSignups,
            long waitlistJoins,
            long autoPromotions,
            long withdrawals,
            long selfServiceWithdrawals,
            long teamsGenerated,
            long scorecardsScanned,
            long statsSaves) {}
}
