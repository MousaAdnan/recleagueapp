package com.mousa.recleagueapp.security;

import com.mousa.recleagueapp.model.LeagueMember;
import com.mousa.recleagueapp.model.LeagueRole;
import com.mousa.recleagueapp.service.LeagueService;
import org.springframework.core.convert.converter.Converter;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Turns a verified Supabase token into the user's roles in this league. The signature,
 * issuer, audience and expiry have already been checked by {@link SupabaseJwt#decoder}.
 *
 * Roles come from our own {@code league_members} table, looked up by the token's
 * {@code sub}:
 * <ul>
 *   <li>ADMIN membership: ROLE_ORGANIZER and ROLE_MEMBER</li>
 *   <li>MEMBER membership: ROLE_MEMBER</li>
 *   <li>no membership: signed in, no roles</li>
 * </ul>
 * The one exception is the bootstrap: {@code app_metadata.role = "organizer"}, which only
 * the Supabase dashboard / service role can set, still makes the user an organiser, and
 * their ADMIN row is created on first use so they appear in the members list.
 *
 * Never derive a role from {@code email} or {@code user_metadata}. Users can write their
 * own user_metadata, and with email confirmation off anyone can sign up with someone
 * else's address, so neither proves anything.
 */
@Component
public class LeagueAuthenticationConverter implements Converter<Jwt, AbstractAuthenticationToken> {

    public static final String ROLE_ORGANIZER = "ROLE_" + SecurityConfig.ORGANIZER;
    public static final String ROLE_MEMBER = "ROLE_" + SecurityConfig.MEMBER;

    private final LeagueService league;

    public LeagueAuthenticationConverter(LeagueService league) {
        this.league = league;
    }

    @Override
    public AbstractAuthenticationToken convert(Jwt jwt) {
        String email = jwt.getClaimAsString("email");
        String name = email != null && !email.isBlank() ? email : jwt.getSubject();
        return new JwtAuthenticationToken(jwt, authorities(jwt), name);
    }

    public List<GrantedAuthority> authorities(Jwt jwt) {
        String sub = jwt.getSubject();
        if (sub == null || sub.isBlank()) return List.of();

        boolean bootstrap = SupabaseJwt.isBootstrapOrganizer(jwt);
        Optional<LeagueMember> member = league.membership(sub);
        if (bootstrap && member.map(m -> m.getRole() != LeagueRole.ADMIN).orElse(true)) {
            try {
                member = Optional.of(league.ensureBootstrapAdmin(sub, jwt.getClaimAsString("email")));
            } catch (DataIntegrityViolationException raced) {
                // Two first requests at once: the other one created the row.
                member = league.membership(sub);
            }
        }

        List<GrantedAuthority> roles = new ArrayList<>();
        boolean admin = bootstrap || member.map(m -> m.getRole() == LeagueRole.ADMIN).orElse(false);
        if (admin) roles.add(new SimpleGrantedAuthority(ROLE_ORGANIZER));
        if (admin || member.isPresent()) roles.add(new SimpleGrantedAuthority(ROLE_MEMBER));
        return roles;
    }
}
