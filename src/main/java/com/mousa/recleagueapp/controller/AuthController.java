package com.mousa.recleagueapp.controller;

import com.mousa.recleagueapp.model.LeagueMember;
import com.mousa.recleagueapp.security.LeagueAuthenticationConverter;
import com.mousa.recleagueapp.service.LeagueService;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Optional;

/**
 * Login itself happens in Supabase; this reports what the backend makes of the token.
 * The frontend takes roles from here, never from the token's own claims.
 */
@RestController
public class AuthController {

    private final LeagueService league;

    public AuthController(LeagueService league) {
        this.league = league;
    }

    /** {@code role} is MEMBER, ADMIN or null when not a member. */
    public record Me(String email, String displayName, boolean member, String role, boolean organizer) {}

    @GetMapping("/auth/me")
    public Me me(@AuthenticationPrincipal Jwt jwt, Authentication auth) {
        boolean organizer = has(auth, LeagueAuthenticationConverter.ROLE_ORGANIZER);
        boolean member = has(auth, LeagueAuthenticationConverter.ROLE_MEMBER);
        Optional<LeagueMember> m = league.membership(jwt.getSubject());
        return new Me(
                jwt.getClaimAsString("email"),
                m.map(LeagueMember::getDisplayName).orElse(null),
                member,
                m.map(x -> x.getRole().name()).orElse(organizer ? "ADMIN" : null),
                organizer);
    }

    private static boolean has(Authentication auth, String role) {
        return auth != null && auth.getAuthorities().stream().map(GrantedAuthority::getAuthority).anyMatch(role::equals);
    }
}
