package com.mousa.recleagueapp.controller;

import com.mousa.recleagueapp.dto.UsageMetrics;
import com.mousa.recleagueapp.exception.ApiException;
import com.mousa.recleagueapp.service.UsageMetricsService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Clock;
import java.time.LocalDate;

/** Organizer-only (everything not listed as public in SecurityConfig is). */
@RestController
public class AdminMetricsController {

    private final UsageMetricsService metrics;
    private final Clock clock;

    public AdminMetricsController(UsageMetricsService metrics, Clock clock) {
        this.metrics = metrics;
        this.clock = clock;
    }

    /** Usage between two dates (inclusive). Defaults to the current calendar year. */
    @GetMapping("/admin/metrics")
    public UsageMetrics usage(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        int year = LocalDate.now(clock).getYear();
        LocalDate start = from != null ? from : LocalDate.of(year, 1, 1);
        LocalDate end = to != null ? to : LocalDate.of(year, 12, 31);
        if (end.isBefore(start)) {
            throw ApiException.badRequest("'to' must be on or after 'from'");
        }
        if (start.plusYears(5).isBefore(end)) {
            throw ApiException.badRequest("Pick a range of 5 years or less");
        }
        return metrics.compute(start, end);
    }
}
