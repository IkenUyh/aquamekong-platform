package com.aquamekong.service.partner;

import org.junit.jupiter.api.Test;

import java.net.InetAddress;
import java.net.URI;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class WebhookUrlValidatorTest {

    @Test
    void acceptsHttpsPublicAddress() {
        WebhookUrlValidator validator = new WebhookUrlValidator(
                host -> new InetAddress[]{InetAddress.getByAddress(host, new byte[]{93, (byte) 184, (byte) 216, 34})});

        URI uri = validator.validate("https://hooks.partner.vn/aquamekong");
        assertThat(uri.getHost()).isEqualTo("hooks.partner.vn");
    }

    @Test
    void rejectsNonHttpsAndLocalHostnames() {
        WebhookUrlValidator validator = new WebhookUrlValidator(
                host -> new InetAddress[]{InetAddress.getByAddress(host, new byte[]{93, (byte) 184, (byte) 216, 34})});

        assertThatThrownBy(() -> validator.validate("http://hooks.partner.vn/hook"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("https://");
        assertThatThrownBy(() -> validator.validate("https://localhost/hook"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> validator.validate("https://service.internal/hook"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> validator.validate("https://user:pass@hooks.partner.vn/hook"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rejectsLoopbackPrivateAndLinkLocalResolvedAddresses() {
        byte[][] blockedIps = {
                new byte[]{127, 0, 0, 1},
                new byte[]{10, 0, 0, 5},
                new byte[]{(byte) 172, 16, 0, 1},
                new byte[]{(byte) 192, (byte) 168, 1, 10},
                new byte[]{(byte) 169, (byte) 254, (byte) 169, (byte) 254}, // EC2 metadata
                new byte[]{100, 64, 0, 1}, // CGNAT
                new byte[]{0, 0, 0, 0}
        };

        for (byte[] ip : blockedIps) {
            WebhookUrlValidator validator = new WebhookUrlValidator(
                    host -> new InetAddress[]{InetAddress.getByAddress(host, ip)});
            assertThatThrownBy(() -> validator.validate("https://evil.example.com/hook"))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("nội bộ");
        }
    }

    @Test
    void rejectsBlockedIpv6Addresses() {
        byte[][] blockedV6 = {
                new byte[]{0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 1},             // ::1
                new byte[]{(byte) 0xfe, (byte) 0x80, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 1}, // fe80::1
                new byte[]{(byte) 0xfc, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 1}    // fc00::1
        };

        for (byte[] ip : blockedV6) {
            WebhookUrlValidator validator = new WebhookUrlValidator(
                    host -> new InetAddress[]{InetAddress.getByAddress(host, ip)});
            assertThatThrownBy(() -> validator.validate("https://ipv6-internal.example.com/hook"))
                    .isInstanceOf(IllegalArgumentException.class);
        }
    }
}

