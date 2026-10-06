package com.mousa.recleagueapp.security;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;

/**
 * The token a player gets back when they sign up, which lets them withdraw later without an
 * account. 256 random bits; only the SHA-256 hash is stored, so a database leak doesn't let
 * anyone pull other players out of matches.
 */
public final class SignupTokens {

    private static final SecureRandom RANDOM = new SecureRandom();

    private SignupTokens() {}

    public static String newToken() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    public static String hash(String token) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Constant-time comparison of a presented token against a stored hash. */
    public static boolean matches(String presentedToken, String storedHash) {
        if (presentedToken == null || presentedToken.isBlank() || storedHash == null) return false;
        return MessageDigest.isEqual(
                hash(presentedToken).getBytes(StandardCharsets.US_ASCII),
                storedHash.getBytes(StandardCharsets.US_ASCII));
    }
}
