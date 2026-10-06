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
 * Per-IP limits on the two endpoints anyone can hit without logging in and that are worth
 * abusing: password guessing on login, and spamming signups. Fixed windows kept in memory,
 * which is enough for one instance; a second instance would need a shared store.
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
                           @Value("${app.rate-limit.login-per-5min:10}") int loginLimit,
                           @Value("${app.rate-limit.signups-per-10min:30}") int signupLimit,
                           Clock clock,
                           ObjectMapper objectMapper) {
        this.enabled = enabled;
        this.clock = clock;
        this.objectMapper = objectMapper;
        this.rules = List.of(
                new Rule("login", "POST", "/auth/login", loginLimit, Duration.ofMinutes(5)),
                new Rule("signup", "POST", "/matches/*/signups", signupLimit, Duration.ofMinutes(10)));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
            throws ServletException, IOException {
        if (enabled) {
            for (Rule rule : rules) {
                if (rule.method().equals(req.getMethod()) && PATHS.match(rule.pattern(), req.getServletPath())) {
                    if (!allow(rule, req.getRemoteAddr())) {
                        res.setHeader("Retry-After", String.valueOf(rule.window().toSeconds()));
                        SecurityConfig.writeError(res, objectMapper, 429,
                                "Too many attempts — wait a few minutes and try again.");
                        return;
                    }
                    break;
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
