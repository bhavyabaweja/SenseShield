package com.senseshield.utils;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.security.spec.InvalidKeySpecException;
import java.util.Arrays;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

/**
 * PinHashUtils.java
 * Salted, slow, one-way hashing for the caregiver PIN. The raw PIN is never stored.
 *
 * Stored format (single TEXT column):
 *   pbkdf2sha1$<iterations>$<saltHex>$<hashHex>
 *
 * - A random 16-byte salt per PIN, so equal PINs produce different hashes and
 *   precomputed (rainbow) tables are useless.
 * - PBKDF2 with many iterations, so every guess costs real CPU time.
 * - PBKDF2WithHmacSHA1 is used because it exists on every supported API level
 *   (minSdk 21); the SHA-256 variant needs API 26.
 *
 * Legacy support: PINs saved by older versions are an unsalted SHA-256 hex string
 * (64 hex chars). {@link #verify} still accepts them, and {@link #needsUpgrade}
 * tells the caller to re-hash with {@link #hash} after a successful unlock.
 *
 * Note: a 4-digit PIN only has 10,000 possibilities, so no hash can fully protect
 * it against someone who copies the database. This makes that attack far slower and
 * removes precomputation; the in-app lockout is what limits guessing on the device.
 */
public final class PinHashUtils {

    private static final String PREFIX     = "pbkdf2sha1";
    private static final String ALGORITHM  = "PBKDF2WithHmacSHA1";
    static final int    ITERATIONS         = 120_000;
    private static final int SALT_BYTES    = 16;
    private static final int KEY_BITS      = 160;

    private static final SecureRandom RANDOM = new SecureRandom();

    private PinHashUtils() {}

    /** Returns a new salted PBKDF2 hash string for {@code pin}. */
    public static String hash(String pin) {
        if (pin == null) throw new IllegalArgumentException("pin must not be null");
        byte[] salt = new byte[SALT_BYTES];
        RANDOM.nextBytes(salt);
        byte[] derived = pbkdf2(pin, salt, ITERATIONS);
        return PREFIX + "$" + ITERATIONS + "$" + toHex(salt) + "$" + toHex(derived);
    }

    /** True if {@code pin} matches {@code stored} (new PBKDF2 format or legacy SHA-256). */
    public static boolean verify(String pin, String stored) {
        if (pin == null || stored == null || stored.isEmpty()) return false;
        try {
            if (stored.startsWith(PREFIX + "$")) {
                String[] parts = stored.split("\\$");
                if (parts.length != 4) return false;
                int iterations = Integer.parseInt(parts[1]);
                if (iterations < 1) return false;
                byte[] salt     = fromHex(parts[2]);
                byte[] expected = fromHex(parts[3]);
                byte[] actual   = pbkdf2(pin, salt, iterations);
                return MessageDigest.isEqual(expected, actual);   // constant-time compare
            }
            if (isLegacy(stored)) {
                return MessageDigest.isEqual(
                        stored.getBytes(StandardCharsets.UTF_8),
                        legacySha256Hex(pin).getBytes(StandardCharsets.UTF_8));
            }
        } catch (RuntimeException e) {
            // Malformed stored value (bad number / hex) — treat as a failed match.
        }
        return false;
    }

    /** True if {@code stored} is a legacy hash or uses fewer iterations than today's default. */
    public static boolean needsUpgrade(String stored) {
        if (stored == null || stored.isEmpty()) return false;
        if (isLegacy(stored)) return true;
        if (!stored.startsWith(PREFIX + "$")) return false;
        try {
            String[] parts = stored.split("\\$");
            return parts.length == 4 && Integer.parseInt(parts[1]) < ITERATIONS;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    // ─── Internals ───────────────────────────────────────────────────────────

    private static boolean isLegacy(String stored) {
        if (stored.length() != 64) return false;
        for (int i = 0; i < stored.length(); i++) {
            if (Character.digit(stored.charAt(i), 16) < 0) return false;
        }
        return true;
    }

    private static String legacySha256Hex(String pin) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return toHex(digest.digest(pin.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }

    private static byte[] pbkdf2(String pin, byte[] salt, int iterations) {
        char[] chars = pin.toCharArray();
        PBEKeySpec spec = new PBEKeySpec(chars, salt, iterations, KEY_BITS);
        try {
            return SecretKeyFactory.getInstance(ALGORITHM).generateSecret(spec).getEncoded();
        } catch (NoSuchAlgorithmException | InvalidKeySpecException e) {
            // Never fall back to storing or returning the raw PIN.
            throw new IllegalStateException("PBKDF2 unavailable", e);
        } finally {
            spec.clearPassword();
            Arrays.fill(chars, '\0');
        }
    }

    private static String toHex(byte[] bytes) {
        StringBuilder sb = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) sb.append(String.format("%02x", b));
        return sb.toString();
    }

    private static byte[] fromHex(String hex) {
        if (hex.length() % 2 != 0) throw new IllegalArgumentException("odd hex length");
        byte[] out = new byte[hex.length() / 2];
        for (int i = 0; i < out.length; i++) {
            int hi = Character.digit(hex.charAt(2 * i), 16);
            int lo = Character.digit(hex.charAt(2 * i + 1), 16);
            if (hi < 0 || lo < 0) throw new IllegalArgumentException("bad hex");
            out[i] = (byte) ((hi << 4) | lo);
        }
        return out;
    }
}
