package com.aquamekong.service.partner;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.HexFormat;

/**
 * Ký payload webhook bằng HMAC-SHA256 kèm timestamp ({@code t + "." + body}),
 * xuất định dạng {@code sha256=<hex>} giống chuẩn webhook phổ biến để đối tác dễ xác minh.
 */
public final class WebhookSigner {

    private static final String HMAC_ALGORITHM = "HmacSHA256";
    private static final HexFormat HEX = HexFormat.of();

    private WebhookSigner() {
    }

    public static String sign(String secret, long timestampEpochSeconds, String rawBody) {
        if (secret == null || secret.isEmpty()) {
            throw new IllegalArgumentException("Webhook secret trống");
        }
        try {
            Mac mac = Mac.getInstance(HMAC_ALGORITHM);
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), HMAC_ALGORITHM));
            byte[] payload = (timestampEpochSeconds + "." + rawBody).getBytes(StandardCharsets.UTF_8);
            return "sha256=" + HEX.formatHex(mac.doFinal(payload));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Không thể ký HMAC-SHA256 cho webhook", e);
        }
    }

    public static boolean verify(String secret, long timestampEpochSeconds, String rawBody, String signatureHeader) {
        if (signatureHeader == null || secret == null) {
            return false;
        }
        String expected = sign(secret, timestampEpochSeconds, rawBody);
        return MessageDigest.isEqual(
                expected.getBytes(StandardCharsets.UTF_8),
                signatureHeader.trim().getBytes(StandardCharsets.UTF_8));
    }
}

