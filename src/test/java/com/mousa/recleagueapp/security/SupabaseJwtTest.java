package com.mousa.recleagueapp.security;

import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.ECDSASigner;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jose.jwk.Curve;
import com.nimbusds.jose.jwk.ECKey;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.gen.ECKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Tokens shaped like Supabase's, checked by the real decoder against a JWKS served from a
 * local HTTP server standing in for {@code <project>/auth/v1/.well-known/jwks.json}.
 */
class SupabaseJwtTest {

    static HttpServer server;
    static String projectUrl;
    static String issuer;
    static ECKey signingKey;
    static JwtDecoder decoder;

    @BeforeAll
    static void startJwks() throws Exception {
        signingKey = new ECKeyGenerator(Curve.P_256).keyID("test-key").generate();
        byte[] jwks = new JWKSet(signingKey.toPublicJWK()).toString().getBytes(StandardCharsets.UTF_8);

        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/auth/v1/.well-known/jwks.json", ex -> {
            ex.getResponseHeaders().add("Content-Type", "application/json");
            ex.sendResponseHeaders(200, jwks.length);
            ex.getResponseBody().write(jwks);
            ex.close();
        });
        server.start();
        projectUrl = "http://127.0.0.1:" + server.getAddress().getPort();
        issuer = projectUrl + "/auth/v1";
        decoder = SupabaseJwt.decoder(projectUrl + "/", "");
    }

    @AfterAll
    static void stop() {
        server.stop(0);
    }

    @Test
    void organizerTokenIsAcceptedAndGetsTheRole() throws Exception {
        Jwt jwt = decoder.decode(es256(c -> c.claim("app_metadata", Map.of("role", "organizer"))));
        assertThat(roles(jwt)).containsExactly("ROLE_ORGANIZER");
        assertThat(jwt.getClaimAsString("email")).isEqualTo("captain@example.com");
    }

    @Test
    void rolesListAlsoWorks() throws Exception {
        Jwt jwt = decoder.decode(es256(c -> c.claim("app_metadata", Map.of("roles", List.of("treasurer", "Organizer")))));
        assertThat(roles(jwt)).containsExactly("ROLE_ORGANIZER");
    }

    @Test
    void ordinaryUserIsAuthenticatedButNotAnOrganizer() throws Exception {
        Jwt jwt = decoder.decode(es256(c -> c.claim("app_metadata", Map.of("provider", "email"))));
        assertThat(roles(jwt)).isEmpty();
    }

    @Test
    void userMetadataCannotGrantTheRole() throws Exception {
        // Users can write their own user_metadata, so it must never count.
        Jwt jwt = decoder.decode(es256(c -> c.claim("user_metadata", Map.of("role", "organizer"))));
        assertThat(roles(jwt)).isEmpty();
    }

    @Test
    void wrongAudienceIsRejected() {
        assertThatThrownBy(() -> decoder.decode(es256(c -> c.audience("anon"))))
                .isInstanceOf(JwtException.class);
    }

    @Test
    void anotherProjectsTokenIsRejected() {
        assertThatThrownBy(() -> decoder.decode(es256(c -> c.issuer("https://other.supabase.co/auth/v1"))))
                .isInstanceOf(JwtException.class);
    }

    @Test
    void expiredTokenIsRejected() {
        assertThatThrownBy(() -> decoder.decode(es256(c -> c.expirationTime(Date.from(Instant.now().minusSeconds(3600))))))
                .isInstanceOf(JwtException.class);
    }

    @Test
    void tokenSignedWithAnotherKeyIsRejected() throws Exception {
        ECKey attacker = new ECKeyGenerator(Curve.P_256).keyID("test-key").generate();
        SignedJWT jwt = new SignedJWT(header(), claims(c -> c.claim("app_metadata", Map.of("role", "organizer"))));
        jwt.sign(new ECDSASigner(attacker));
        assertThatThrownBy(() -> decoder.decode(jwt.serialize())).isInstanceOf(JwtException.class);
    }

    @Test
    void legacySharedSecretProjectsWork() throws Exception {
        String secret = "legacy-project-jwt-secret-at-least-32-bytes";
        JwtDecoder legacy = SupabaseJwt.decoder(projectUrl, secret);

        SignedJWT jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256),
                claims(c -> c.claim("app_metadata", Map.of("role", "organizer"))));
        jwt.sign(new MACSigner(secret.getBytes(StandardCharsets.UTF_8)));
        assertThat(roles(legacy.decode(jwt.serialize()))).containsExactly("ROLE_ORGANIZER");

        SignedJWT forged = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), claims(c -> {}));
        forged.sign(new MACSigner("a-different-secret-also-32-bytes-long!!".getBytes(StandardCharsets.UTF_8)));
        assertThatThrownBy(() -> legacy.decode(forged.serialize())).isInstanceOf(JwtException.class);
    }

    @Test
    void unreachableSigningKeysMeanRejectedNotServerError() throws Exception {
        JwtDecoder unreachable = SupabaseJwt.decoder("http://127.0.0.1:1", "");
        String token = es256(c -> c.claim("app_metadata", Map.of("role", "organizer")));
        assertThatThrownBy(() -> unreachable.decode(token))
                .isInstanceOf(org.springframework.security.oauth2.jwt.BadJwtException.class);
    }

    @Test
    void unconfiguredRejectsEveryToken() throws Exception {
        JwtDecoder off = SupabaseJwt.decoder("", "");
        String token = es256(c -> c.claim("app_metadata", Map.of("role", "organizer")));
        assertThatThrownBy(() -> off.decode(token)).isInstanceOf(JwtException.class);
    }

    // ── helpers ──────────────────────────────────────────────────────────────

    private static List<String> roles(Jwt jwt) {
        return SupabaseJwt.authorities(jwt).stream().map(GrantedAuthority::getAuthority).toList();
    }

    private static String es256(Consumer<JWTClaimsSet.Builder> customize) throws Exception {
        SignedJWT jwt = new SignedJWT(header(), claims(customize));
        jwt.sign(new ECDSASigner(signingKey));
        return jwt.serialize();
    }

    private static JWSHeader header() {
        return new JWSHeader.Builder(JWSAlgorithm.ES256).keyID("test-key").type(JOSEObjectType.JWT).build();
    }

    /** Claims as Supabase issues them; tests override what they're about. */
    private static JWTClaimsSet claims(Consumer<JWTClaimsSet.Builder> customize) {
        JWTClaimsSet.Builder b = new JWTClaimsSet.Builder()
                .issuer(issuer)
                .subject("8f6a0e8e-1111-4c4c-9a9a-123456789abc")
                .audience("authenticated")
                .issueTime(new Date())
                .expirationTime(Date.from(Instant.now().plusSeconds(3600)))
                .claim("email", "captain@example.com")
                .claim("role", "authenticated");
        customize.accept(b);
        return b.build();
    }
}
