package com.mousa.recleagueapp.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.util.AntPathMatcher;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Per-IP request limits, fixed windows kept in memory (enough for one instance; a second
 * instance would need a shared store such as Redis).
 *
 * - every request: a generous ceiling that only a script would hit
 * - public signups: anyone can sign up without an account, so cap spam
 * - scorecard scans: each one is a paid Cloud Vision call, so cap it even for organizers
 * - league joins: slows down anyone guessing invite codes
 * - comments and moments: open to guests, so cap spam (one budget shared by both)
 *
 * Login attempts are limited by Supabase Auth itself.
 */
@Component
public class RateLimitFilter extends OncePerRequestFilter {

    record Rule(String name, String method, String pattern, int limit, Duration window) {}

    private record Window(long startMillis, int count) {}

    private static final AntPathMatcher PATHS = new AntPathMatcher();
    private static final int MAX_TRACKED = 10_000;

    private final List<Rule> rules;
    private final boolean enabled;
    private final Clock clock;
    private final ObjectMapper objectMapper;
    private final Map<String, Window> windows = new ConcurrentHashMap<>();

    public RateLimitFilter(@Value("${app.rate-limit.enabled:true}") boolean enabled,
                           @Value("${app.rate-limit.requests-per-minute:300}") int requestLimit,
                           @Value("${app.rate-limit.signups-per-10min:30}") int signupLimit,
                           @Value("${app.rate-limit.scans-per-hour:30}") int scanLimit,
                           @Value("${app.rate-limit.joins-per-10min:10}") int joinLimit,
                           @Value("${app.rate-limit.posts-per-10min:10}") int postLimit,
                           Clock clock,
                           ObjectMapper objectMapper) {
        this.enabled = enabled;
        this.clock = clock;
        this.objectMapper = objectMapper;
        this.rules = List.of(
                new Rule("all", null, "/**", requestLimit, Duration.ofMinutes(1)),
                new Rule("signup", "POST", "/matches/*/signups", signupLimit, Duration.ofMinutes(10)),
                new Rule("scan", "POST", "/scorecards/parse", scanLimit, Duration.ofHours(1)),
                new Rule("join", "POST", "/league/join", joinLimit, Duration.ofMinutes(10)),
                // Same name, so comments and moments share one bucket.
                new Rule("post", "POST", "/matches/*/comments", postLimit, Duration.ofMinutes(10)),
                new Rule("post", "POST", "/matches/*/moments", postLimit, Duration.ofMinutes(10)));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
            throws ServletException, IOException {
        if (enabled) {
            // Every matching rule counts the request; the first one over its limit rejects it.
            for (Rule rule : rules) {
                boolean methodMatches = rule.method() == null || rule.method().equals(req.getMethod());
                if (methodMatches && PATHS.match(rule.pattern(), req.getServletPath())
                        && !allow(rule, req.getRemoteAddr())) {
                    res.setHeader("Retry-After", String.valueOf(rule.window().toSeconds()));
                    SecurityConfig.writeError(res, objectMapper, 429,
                            "Too many requests — wait a few minutes and try again.");
                    return;
                }
            }
        }
        chain.doFilter(req, res);
    }

    private boolean allow(Rule rule, String ip) {
        long now = clock.millis();
        long windowMillis = rule.window().toMillis();
        if (windows.size() > MAX_TRACKED) {
            windows.values().removeIf(w -> now - w.startMillis() >= windowMillis);
        }
        Window updated = windows.compute(rule.name() + "|" + ip, (k, w) ->
                (w == null || now - w.startMillis() >= windowMillis)
                        ? new Window(now, 1)
                        : new Window(w.startMillis(), w.count() + 1));
        return updated.count() <= rule.limit();
    }
}
