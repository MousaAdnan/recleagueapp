package com.mousa.recleagueapp.security;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;

import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.Map;

/**
 * Verifies access tokens issued by Supabase Auth, which handles organizer login.
 *
 * Supabase signs tokens with the project's asymmetric signing key (ES256/RS256), published
 * at {@code <project>/auth/v1/.well-known/jwks.json}. Older projects still on the shared
 * HS256 "JWT secret" can set SUPABASE_JWT_SECRET instead. Either way the token must be
 * issued by this project ({@code iss}), meant for signed-in users ({@code aud =
 * authenticated}) and unexpired.
 *
 * Roles are decided in {@link LeagueAuthenticationConverter} from our own league_members
 * table. The only role read from the token is the first-admin bootstrap,
 * {@code app_metadata.role}, which only the project's service role (dashboard / admin
 * API) can set. {@code user_metadata} is ignored on purpose: users can edit their own
 * user_metadata, so trusting it would let anyone make themselves an organizer. Email is
 * never used for roles either: with confirmation off, anyone can sign up as any address.
 */
public final class SupabaseJwt {

    private static final Logger log = LoggerFactory.getLogger(SupabaseJwt.class);

    public static final String AUDIENCE = "authenticated";
    public static final String ORGANIZER_ROLE = "organizer";

    private SupabaseJwt() {}

    public static JwtDecoder decoder(String projectUrl, String legacyJwtSecret) {
        if (projectUrl == null || projectUrl.isBlank()) {
            log.warn("SUPABASE_URL is not set: organizer login is disabled. Public pages and player signups still work.");
            return token -> {
                throw new BadJwtException("Organizer login is not configured");
            };
        }
        String issuer = projectUrl.replaceAll("/+$", "") + "/auth/v1";

        NimbusJwtDecoder decoder;
        if (legacyJwtSecret != null && !legacyJwtSecret.isBlank()) {
            var key = new SecretKeySpec(legacyJwtSecret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
            decoder = NimbusJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS256).build();
        } else {
            decoder = NimbusJwtDecoder.withJwkSetUri(issuer + "/.well-known/jwks.json")
                    .jwsAlgorithms(algs -> {
                        algs.add(SignatureAlgorithm.ES256);
                        algs.add(SignatureAlgorithm.RS256);
                    })
                    .build();
        }
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
                JwtValidators.createDefaultWithIssuer(issuer),
                audienceValidator()));

        // Any other failure (signing keys unreachable, Supabase down, a token crafted to
        // trip key lookup) is still "couldn't verify this token": answer 401, never 500.
        return token -> {
            try {
                return decoder.decode(token);
            } catch (BadJwtException e) {
                throw e;
            } catch (JwtException e) {
                log.warn("Could not verify a Supabase token: {}", e.getMessage());
                throw new BadJwtException("Could not verify the login token", e);
            }
        };
    }

    private static OAuth2TokenValidator<Jwt> audienceValidator() {
        OAuth2Error error = new OAuth2Error("invalid_token", "Token is not for signed-in users", null);
        return jwt -> jwt.getAudience() != null && jwt.getAudience().contains(AUDIENCE)
                ? OAuth2TokenValidatorResult.success()
                : OAuth2TokenValidatorResult.failure(error);
    }

    /**
     * True when {@code app_metadata.role} (or one of {@code app_metadata.roles}) is
     * "organizer": the first-admin bootstrap, settable only from the Supabase dashboard.
     */
    public static boolean isBootstrapOrganizer(Jwt jwt) {
        Map<String, Object> appMetadata = jwt.getClaimAsMap("app_metadata");
        if (appMetadata == null) return false;

        boolean organizer = ORGANIZER_ROLE.equalsIgnoreCase(String.valueOf(appMetadata.get("role")));
        if (!organizer && appMetadata.get("roles") instanceof Collection<?> roles) {
            organizer = roles.stream().anyMatch(r -> ORGANIZER_ROLE.equalsIgnoreCase(String.valueOf(r)));
        }
        return organizer;
    }
}
