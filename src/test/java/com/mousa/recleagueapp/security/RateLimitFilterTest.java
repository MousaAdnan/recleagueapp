package com.mousa.recleagueapp.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;

class RateLimitFilterTest {

    static class MutableClock extends Clock {
        Instant now = Instant.parse("2026-10-01T10:00:00Z");
        @Override public ZoneOffset getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(java.time.ZoneId zone) { return this; }
        @Override public Instant instant() { return now; }
    }

    final MutableClock clock = new MutableClock();
    final RateLimitFilter filter = new RateLimitFilter(true, 5, 2, 1, 2, 3, clock, new ObjectMapper());

    @Test
    void capsAllRequestsPerAddressThenResetsAfterTheWindow() throws Exception {
        for (int i = 0; i < 5; i++) assertThat(call("GET", "/matches", "1.1.1.1")).isEqualTo(200);
        assertThat(call("GET", "/players", "1.1.1.1")).isEqualTo(429);

        // A different address has its own budget.
        assertThat(call("GET", "/matches", "2.2.2.2")).isEqualTo(200);

        clock.now = clock.now.plus(Duration.ofMinutes(1));
        assertThat(call("GET", "/matches", "1.1.1.1")).isEqualTo(200);
    }

    @Test
    void limitsPublicSignupsMoreTightly() throws Exception {
        assertThat(call("POST", "/matches/1/signups", "1.1.1.1")).isEqualTo(200);
        assertThat(call("POST", "/matches/2/signups", "1.1.1.1")).isEqualTo(200);
        assertThat(call("POST", "/matches/3/signups", "1.1.1.1")).isEqualTo(429);
        assertThat(call("GET", "/matches", "1.1.1.1")).isEqualTo(200);
    }

    @Test
    void limitsScorecardScansBecauseEachCostsAVisionCall() throws Exception {
        assertThat(call("POST", "/scorecards/parse", "1.1.1.1")).isEqualTo(200);
        assertThat(call("POST", "/scorecards/parse", "1.1.1.1")).isEqualTo(429);
        clock.now = clock.now.plus(Duration.ofHours(1));
        assertThat(call("POST", "/scorecards/parse", "1.1.1.1")).isEqualTo(200);
    }

    @Test
    void limitsLeagueJoinsToSlowInviteCodeGuessing() throws Exception {
        assertThat(call("POST", "/league/join", "4.4.4.4")).isEqualTo(200);
        assertThat(call("POST", "/league/join", "4.4.4.4")).isEqualTo(200);
        assertThat(call("POST", "/league/join", "4.4.4.4")).isEqualTo(429);
        assertThat(call("GET", "/league", "4.4.4.4")).isEqualTo(200);
        clock.now = clock.now.plus(Duration.ofMinutes(10));
        assertThat(call("POST", "/league/join", "4.4.4.4")).isEqualTo(200);
    }

    @Test
    void commentsAndMomentsShareOnePostingBudget() throws Exception {
        assertThat(call("POST", "/matches/1/comments", "5.5.5.5")).isEqualTo(200);
        assertThat(call("POST", "/matches/2/moments", "5.5.5.5")).isEqualTo(200);
        assertThat(call("POST", "/matches/1/comments", "5.5.5.5")).isEqualTo(200);
        assertThat(call("POST", "/matches/1/moments", "5.5.5.5")).isEqualTo(429);
        assertThat(call("GET", "/matches/1/comments", "5.5.5.5")).isEqualTo(200);
    }

    @Test
    void rejectedRequestsSayWhenToRetry() throws Exception {
        call("POST", "/scorecards/parse", "3.3.3.3");
        MockHttpServletRequest req = new MockHttpServletRequest("POST", "/scorecards/parse");
        req.setServletPath("/scorecards/parse");
        req.setRemoteAddr("3.3.3.3");
        MockHttpServletResponse res = new MockHttpServletResponse();
        filter.doFilter(req, res, new MockFilterChain());
        assertThat(res.getStatus()).isEqualTo(429);
        assertThat(res.getHeader("Retry-After")).isEqualTo("3600");
        assertThat(res.getContentAsString()).contains("message");
    }

    private int call(String method, String path, String ip) throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest(method, path);
        req.setServletPath(path);
        req.setRemoteAddr(ip);
        MockHttpServletResponse res = new MockHttpServletResponse();
        filter.doFilter(req, res, new MockFilterChain());
        return res.getStatus();
    }
}
