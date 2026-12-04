package com.mousa.recleagueapp.security;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;

/**
 * The HMAC key that signs organizer login tokens.
 *
 * Comes from JWT_SECRET. Locally it may be left unset, in which case a random key is made
 * at startup (logins then last until the next restart). The prod profile requires it.
 */
final class JwtSecret {

    private static final Logger log = LoggerFactory.getLogger(JwtSecret.class);
    static final int MIN_BYTES = 32; // HS256 needs a 256-bit key

    private JwtSecret() {}

    static SecretKey from(String configured) {
        byte[] bytes;
        if (configured == null || configured.isBlank()) {
            log.warn("JWT_SECRET is not set; using a random key. Organizer logins will not survive a restart.");
            bytes = new byte[MIN_BYTES];
            new SecureRandom().nextBytes(bytes);
        } else {
            bytes = configured.getBytes(StandardCharsets.UTF_8);
            if (bytes.length < MIN_BYTES) {
                throw new IllegalStateException(
                        "JWT_SECRET must be at least " + MIN_BYTES + " bytes; generate one with: openssl rand -base64 48");
            }
        }
        return new SecretKeySpec(bytes, "HmacSHA256");
    }
}
