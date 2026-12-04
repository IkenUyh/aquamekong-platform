package com.aquamekong.service.partner;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class PartnerApiKeysTest {

    @Test
    void generatedKeyHasExpectedPrefixAndMatchesSha256Hash() {
        PartnerApiKeys.GeneratedKey generated = PartnerApiKeys.generateKey();

        assertThat(generated.rawKey()).startsWith("amk_");
        assertThat(generated.keyPrefix()).hasSize(PartnerApiKeys.LOOKUP_PREFIX_LENGTH);
        assertThat(generated.rawKey()).startsWith(generated.keyPrefix() + "_");
        assertThat(generated.keyHash()).hasSize(64);
        assertThat(PartnerApiKeys.extractPrefix(generated.rawKey())).contains(generated.keyPrefix());
        assertThat(PartnerApiKeys.matchesHash(generated.rawKey(), generated.keyHash())).isTrue();
        assertThat(PartnerApiKeys.matchesHash(generated.rawKey() + "x", generated.keyHash())).isFalse();
    }

    @Test
    void rejectsMalformedKeysWhenExtractingPrefix() {
        assertThat(PartnerApiKeys.extractPrefix(null)).isEmpty();
        assertThat(PartnerApiKeys.extractPrefix("other_123456789012_secret")).isEmpty();
        assertThat(PartnerApiKeys.extractPrefix("amk_short")).isEmpty();
        assertThat(PartnerApiKeys.extractPrefix("amk_zzzzzzzzzzzz_secret")).isEmpty();
    }

    @Test
    void webhookSecretUsesExpectedPrefixAndEntropy() {
        String secret1 = PartnerApiKeys.generateWebhookSecret();
        String secret2 = PartnerApiKeys.generateWebhookSecret();

        assertThat(secret1).startsWith("whsec_").hasSize(70);
        assertThat(secret2).startsWith("whsec_").hasSize(70).isNotEqualTo(secret1);
    }
}

