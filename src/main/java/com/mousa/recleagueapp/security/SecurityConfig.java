package com.mousa.recleagueapp.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

import java.io.IOException;
import java.util.Map;

/**
 * Who can do what.
 *
 * Reading is public: anyone in the league can see matches, signups and stats. Players can
 * sign themselves up without an account, and withdraw with the token their signup returned
 * (checked in MatchSignupService). Anyone signed in can join the league with its invite
 * code. Everything else — creating and editing matches, players and stats, scanning
 * scorecards, making teams, changing spots, managing members — needs an organizer
 * (a league ADMIN, see {@link LeagueAuthenticationConverter}).
 *
 * Users log in with Supabase Auth and send its access token as a bearer token
 * (verified in {@link SupabaseJwt}). Stateless: no cookies or sessions, so there's nothing
 * for a cross-site request to ride on and CSRF protection isn't needed.
 */
@Configuration
public class SecurityConfig {

    public static final String ORGANIZER = "ORGANIZER";
    public static final String MEMBER = "MEMBER";

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http,
                                            RateLimitFilter rateLimitFilter,
                                            LeagueAuthenticationConverter leagueRoles,
                                            ObjectMapper objectMapper) throws Exception {
        http
            .csrf(AbstractHttpConfigurer::disable)
            .httpBasic(AbstractHttpConfigurer::disable)
            .formLogin(AbstractHttpConfigurer::disable)
            .logout(AbstractHttpConfigurer::disable)
            .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(auth -> auth
                .requestMatchers("/error").permitAll()
                .requestMatchers(HttpMethod.GET, "/actuator/health", "/actuator/health/**", "/actuator/info").permitAll()
                .requestMatchers(HttpMethod.GET,
                        "/players/**", "/matches/**", "/match_player_stats/**", "/scorecards/status").permitAll()
                .requestMatchers(HttpMethod.POST, "/matches/*/signups").permitAll()
                .requestMatchers(HttpMethod.DELETE, "/matches/*/signups/*").permitAll()
                // Member vs guest, and who may delete what, is decided in MatchPostService.
                .requestMatchers(HttpMethod.POST, "/matches/*/comments", "/matches/*/moments").permitAll()
                .requestMatchers(HttpMethod.DELETE, "/matches/*/comments/*", "/matches/*/moments/*").permitAll()
                .requestMatchers(HttpMethod.GET, "/auth/me").authenticated()
                .requestMatchers(HttpMethod.GET, "/league").permitAll()
                .requestMatchers(HttpMethod.POST, "/league/join").authenticated()
                .anyRequest().hasRole(ORGANIZER))
            .oauth2ResourceServer(o -> o
                .jwt(jwt -> jwt.jwtAuthenticationConverter(leagueRoles))
                .authenticationEntryPoint((req, res, e) ->
                        writeError(res, objectMapper, HttpServletResponse.SC_UNAUTHORIZED,
                                "Log in as an organiser to do that.")))
            .exceptionHandling(e -> e
                .authenticationEntryPoint((req, res, ex) ->
                        writeError(res, objectMapper, HttpServletResponse.SC_UNAUTHORIZED,
                                "Log in as an organiser to do that."))
                .accessDeniedHandler((req, res, ex) ->
                        writeError(res, objectMapper, HttpServletResponse.SC_FORBIDDEN,
                                "Only organisers can do that.")))
            .addFilterBefore(rateLimitFilter, UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }

    /** The rate limiter runs inside the security chain only, not a second time as a plain servlet filter. */
    @Bean
    FilterRegistrationBean<RateLimitFilter> rateLimitFilterRegistration(RateLimitFilter filter) {
        FilterRegistrationBean<RateLimitFilter> registration = new FilterRegistrationBean<>(filter);
        registration.setEnabled(false);
        return registration;
    }

    @Bean
    JwtDecoder jwtDecoder(@Value("${app.supabase.url:}") String supabaseUrl,
                          @Value("${app.supabase.jwt-secret:}") String legacyJwtSecret) {
        return SupabaseJwt.decoder(supabaseUrl, legacyJwtSecret);
    }

    static void writeError(HttpServletResponse res, ObjectMapper mapper, int status, String message) throws IOException {
        res.setStatus(status);
        res.setContentType(MediaType.APPLICATION_JSON_VALUE);
        mapper.writeValue(res.getOutputStream(), Map.of("message", message));
    }
}
