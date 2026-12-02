package com.mousa.recleagueapp.support;

import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;

public final class Auth {
    private Auth() {}

    /** A request made by a logged-in organizer. */
    public static RequestPostProcessor organizer() {
        return jwt().jwt(j -> j.subject("organizer"))
                .authorities(new SimpleGrantedAuthority("ROLE_ORGANIZER"));
    }
}
