package com.aquamekong.service.partner;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.Optional;

/**
 * Sinh khoá API đối tác (tiền tố {@code amk_}), secret webhook ({@code whsec_}),
 * băm SHA-256 và so sánh constant-time để không lộ khoá qua thời gian phản hồi.
 */
public final class PartnerApiKeys {

    public static final String KEY_PREFIX = "amk_";
    public static final int LOOKUP_PREFIX_LENGTH = 16; // "amk_" (4) + 12 hex
    private static final int KEY_SECRET_BYTES = 24;     // 48 hex
    private static final int WEBHOOK_SECRET_BYTES = 32; // 64 hex
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final HexFormat HEX = HexFormat.of();

    private PartnerApiKeys() {
    }

    public record GeneratedKey(String rawKey, String keyPrefix, String keyHash) {
    }

    public static GeneratedKey generateKey() {
        byte[] prefixBytes = new byte[6];
        byte[] secretBytes = new byte[KEY_SECRET_BYTES];
        RANDOM.nextBytes(prefixBytes);
        RANDOM.nextBytes(secretBytes);
        String prefix = KEY_PREFIX + HEX.formatHex(prefixBytes);
        String raw = prefix + "_" + HEX.formatHex(secretBytes);
        return new GeneratedKey(raw, prefix, sha256Hex(raw));
    }

    public static String generateWebhookSecret() {
        byte[] bytes = new byte[WEBHOOK_SECRET_BYTES];
        RANDOM.nextBytes(bytes);
        return "whsec_" + HEX.formatHex(bytes);
    }

    public static Optional<String> extractPrefix(String rawKey) {
        if (rawKey == null || rawKey.length() < LOOKUP_PREFIX_LENGTH + 2 || !rawKey.startsWith(KEY_PREFIX)) {
            return Optional.empty();
        }
        String prefix = rawKey.substring(0, LOOKUP_PREFIX_LENGTH);
        for (int i = KEY_PREFIX.length(); i < prefix.length(); i++) {
            char c = prefix.charAt(i);
            boolean hex = (c >= '0' && c <= '9') || (c >= 'a' && c <= 'f');
            if (!hex) return Optional.empty();
        }
        return Optional.of(prefix);
    }

    public static String sha256Hex(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            return HEX.formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 không khả dụng", e);
        }
    }

    public static boolean matchesHash(String rawKey, String storedHexHash) {
        if (rawKey == null || storedHexHash == null || storedHexHash.length() != 64) {
            return false;
        }
        byte[] actual = sha256Hex(rawKey).getBytes(StandardCharsets.UTF_8);
        byte[] expected = storedHexHash.getBytes(StandardCharsets.UTF_8);
        return MessageDigest.isEqual(actual, expected);
    }
}

