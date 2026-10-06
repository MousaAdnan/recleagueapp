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
    final RateLimitFilter filter = new RateLimitFilter(true, 3, 2, clock, new ObjectMapper());

    @Test
    void blocksLoginAfterTheLimitThenResetsAfterTheWindow() throws Exception {
        for (int i = 0; i < 3; i++) assertThat(call("POST", "/auth/login", "1.1.1.1")).isEqualTo(200);
        assertThat(call("POST", "/auth/login", "1.1.1.1")).isEqualTo(429);

        // A different address has its own budget.
        assertThat(call("POST", "/auth/login", "2.2.2.2")).isEqualTo(200);

        clock.now = clock.now.plus(Duration.ofMinutes(5));
        assertThat(call("POST", "/auth/login", "1.1.1.1")).isEqualTo(200);
    }

    @Test
    void limitsPublicSignupsSeparately() throws Exception {
        assertThat(call("POST", "/matches/1/signups", "1.1.1.1")).isEqualTo(200);
        assertThat(call("POST", "/matches/2/signups", "1.1.1.1")).isEqualTo(200);
        assertThat(call("POST", "/matches/3/signups", "1.1.1.1")).isEqualTo(429);
        assertThat(call("POST", "/auth/login", "1.1.1.1")).isEqualTo(200);
    }

    @Test
    void leavesOtherRequestsAlone() throws Exception {
        for (int i = 0; i < 20; i++) assertThat(call("GET", "/matches/1/signups", "1.1.1.1")).isEqualTo(200);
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
