package com.aquamekong.service.partner;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class WebhookSignerTest {

    @Test
    void signsAndVerifiesHmacSha256WithTimestamp() {
        String secret = "whsec_0123456789abcdef0123456789abcdef";
        long timestamp = 1_760_000_000L;
        String body = "{\"event\":\"salinity.threshold.exceeded\",\"station\":{\"id\":1}}";

        String sig = WebhookSigner.sign(secret, timestamp, body);

        assertThat(sig).startsWith("sha256=").hasSize(71);
        assertThat(WebhookSigner.verify(secret, timestamp, body, sig)).isTrue();
        assertThat(WebhookSigner.verify(secret, timestamp + 1, body, sig)).isFalse();
        assertThat(WebhookSigner.verify(secret, timestamp, body + " ", sig)).isFalse();
        assertThat(WebhookSigner.verify("whsec_wrong", timestamp, body, sig)).isFalse();
    }
}

