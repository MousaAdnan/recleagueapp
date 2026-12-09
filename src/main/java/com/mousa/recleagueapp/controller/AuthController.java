package com.mousa.recleagueapp.controller;

import com.mousa.recleagueapp.security.SupabaseJwt;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** Login itself happens in Supabase; this just reports what the backend makes of the token. */
@RestController
public class AuthController {

    public record Me(String email, boolean organizer) {}

    @GetMapping("/auth/me")
    public Me me(@AuthenticationPrincipal Jwt jwt) {
        return new Me(jwt.getClaimAsString("email"), !SupabaseJwt.authorities(jwt).isEmpty());
    }
}
