package com.mousa.recleagueapp.support;

import com.mousa.recleagueapp.security.LeagueAuthenticationConverter;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.util.Map;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;

public final class Auth {
    private Auth() {}

    /** A request made by a logged-in organizer. */
    public static RequestPostProcessor organizer() {
        return jwt().jwt(j -> j.subject("organizer"))
                .authorities(new SimpleGrantedAuthority("ROLE_ORGANIZER"));
    }

    /**
     * A signed-in Supabase user whose roles are worked out by the real converter, i.e. from
     * the league_members table (and app_metadata for the bootstrap admin).
     */
    public static RequestPostProcessor user(LeagueAuthenticationConverter roles, String sub, String email) {
        return user(roles, sub, email, Map.of());
    }

    public static RequestPostProcessor user(LeagueAuthenticationConverter roles, String sub, String email,
                                            Map<String, Object> appMetadata) {
        return jwt().jwt(j -> j.subject(sub).claim("email", email).claim("app_metadata", appMetadata))
                .authorities(roles::authorities);
    }

    public static RequestPostProcessor bootstrapAdmin(LeagueAuthenticationConverter roles, String sub, String email) {
        return user(roles, sub, email, Map.of("role", "organizer"));
    }
}
