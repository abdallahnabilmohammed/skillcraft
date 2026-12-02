package com.skillcraft.security;

import java.nio.charset.StandardCharsets;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * Centralized BCrypt-12 password length and safe-matching policy (Batch 1 - A1).
 *
 * <p>Spring Security's BCryptPasswordEncoder enforces a 72 UTF-8 byte ceiling on encode()
 * while silently truncating inputs longer than 72 UTF-8 bytes during matches().
 * All verification paths must use {@link #matchesSafely(PasswordEncoder, String, String)}
 * so oversized inputs can never authenticate via silent truncation.</p>
 */
public final class PasswordPolicy {

    public static final int MIN_PASSWORD_LENGTH = 8;
    public static final int MAX_PASSWORD_UTF8_BYTES = 72;
    public static final int MAX_VERIFICATION_INPUT_CHARS = 128;

    private static final String DUMMY_RAW_PASSWORD = "skillcraft-dummy-timing-equalizer-input";

    /**
     * Valid precomputed BCrypt-12 hash of an unrelated non-secret constant used purely
     * to equalize response timing when rejecting ineligible accounts.
     */
    public static final String DUMMY_BCRYPT_HASH =
            "$2a$12$fomXL98KAC.W3bvTAiamvu2cA28pv0w2tJlgj0npXXclAeZNyDlOC";

    private PasswordPolicy() {
    }

    public static int utf8ByteLength(String value) {
        return value == null ? 0 : value.getBytes(StandardCharsets.UTF_8).length;
    }

    public static boolean isWithinUtf8ByteLimit(String value) {
        return value != null && utf8ByteLength(value) <= MAX_PASSWORD_UTF8_BYTES;
    }

    /**
     * Rejects null, empty, or >72 UTF-8 byte inputs without delegating to BCrypt.matches(),
     * preventing silent-truncation authentication bypasses.
     */
    public static boolean matchesSafely(PasswordEncoder encoder, String rawPassword, String encodedHash) {
        if (rawPassword == null || rawPassword.isEmpty() || encodedHash == null || encodedHash.isEmpty()) {
            return false;
        }
        if (!isWithinUtf8ByteLimit(rawPassword)) {
            return false;
        }
        return encoder.matches(rawPassword, encodedHash);
    }

    /**
     * Executes a full-cost BCrypt-12 comparison against a fixed non-secret hash using
     * a fixed short input, never passing untrusted oversized input to BCrypt.
     */
    public static void performDummyMatch(PasswordEncoder encoder) {
        encoder.matches(DUMMY_RAW_PASSWORD, DUMMY_BCRYPT_HASH);
    }
}
