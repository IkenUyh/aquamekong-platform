package com.aquamekong.service.partner;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.net.Inet4Address;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.UnknownHostException;
import java.util.Locale;

/**
 * Kiểm tra URL webhook để chặn SSRF:
 * chỉ chấp nhận {@code https://}, chặn tên miền cục bộ và mọi địa chỉ IP
 * loopback, mạng riêng, link-local (kể cả EC2 metadata {@code 169.254.169.254}),
 * CGNAT, ULA và dải reserved sau khi phân giải DNS.
 */
@Component
public class WebhookUrlValidator {

    @FunctionalInterface
    public interface DnsResolver {
        InetAddress[] resolveAll(String host) throws UnknownHostException;
    }

    private final DnsResolver dnsResolver;

    @Autowired
    public WebhookUrlValidator() {
        this(InetAddress::getAllByName);
    }

    public WebhookUrlValidator(DnsResolver dnsResolver) {
        this.dnsResolver = dnsResolver;
    }

    public URI validate(String rawUrl) {
        if (rawUrl == null || rawUrl.isBlank()) {
            throw new IllegalArgumentException("URL webhook không được để trống");
        }
        String trimmed = rawUrl.trim();
        if (trimmed.length() > 500) {
            throw new IllegalArgumentException("URL webhook tối đa 500 ký tự");
        }
        URI uri;
        try {
            uri = new URI(trimmed);
        } catch (URISyntaxException e) {
            throw new IllegalArgumentException("URL webhook không đúng định dạng");
        }
        if (!"https".equalsIgnoreCase(uri.getScheme())) {
            throw new IllegalArgumentException("URL webhook bắt buộc dùng giao thức https://");
        }
        if (uri.getRawUserInfo() != null) {
            throw new IllegalArgumentException("URL webhook không được chứa thông tin đăng nhập");
        }
        String host = uri.getHost();
        if (host == null || host.isBlank()) {
            throw new IllegalArgumentException("URL webhook thiếu tên miền đích");
        }
        int port = uri.getPort();
        if (port != -1 && (port < 1 || port > 65535)) {
            throw new IllegalArgumentException("Cổng URL webhook không hợp lệ");
        }
        String normalizedHost = stripIpv6Brackets(host).toLowerCase(Locale.ROOT);
        if (isBlockedHostname(normalizedHost)) {
            throw new IllegalArgumentException("Không được dùng địa chỉ nội bộ hoặc localhost cho webhook");
        }
        InetAddress[] addresses;
        try {
            addresses = dnsResolver.resolveAll(normalizedHost);
        } catch (UnknownHostException e) {
            throw new IllegalArgumentException("Không phân giải được tên miền webhook: " + normalizedHost);
        }
        if (addresses == null || addresses.length == 0) {
            throw new IllegalArgumentException("Tên miền webhook không có địa chỉ IP hợp lệ");
        }
        for (InetAddress address : addresses) {
            if (isBlockedAddress(address)) {
                throw new IllegalArgumentException("URL webhook trỏ vào địa chỉ mạng nội bộ hoặc không được phép");
            }
        }
        return uri;
    }

    private static String stripIpv6Brackets(String host) {
        if (host.startsWith("[") && host.endsWith("]") && host.length() > 2) {
            return host.substring(1, host.length() - 1);
        }
        return host;
    }

    private static boolean isBlockedHostname(String host) {
        return "localhost".equals(host)
                || "ip6-localhost".equals(host)
                || host.endsWith(".localhost")
                || host.endsWith(".local")
                || host.endsWith(".internal")
                || host.endsWith(".arpa");
    }

    static boolean isBlockedAddress(InetAddress address) {
        if (address.isAnyLocalAddress()
                || address.isLoopbackAddress()
                || address.isLinkLocalAddress()
                || address.isSiteLocalAddress()
                || address.isMulticastAddress()) {
            return true;
        }
        if (address instanceof Inet4Address) {
            return isBlockedIpv4(address.getAddress());
        }
        if (address instanceof Inet6Address) {
            byte[] b = address.getAddress();
            if (b.length == 16) {
                // fc00::/7 (Unique Local Address)
                if ((b[0] & 0xFE) == 0xFC) {
                    return true;
                }
                // fe80::/10 (Link-local)
                if ((b[0] & 0xFF) == 0xFE && (b[1] & 0xC0) == 0x80) {
                    return true;
                }
                // ::ffff:0:0/96 (IPv4-mapped IPv6)
                if (isIpv4MappedIpv6(b)) {
                    byte[] v4 = new byte[]{b[12], b[13], b[14], b[15]};
                    return isBlockedIpv4(v4);
                }
            }
        }
        return false;
    }

    private static boolean isIpv4MappedIpv6(byte[] b) {
        for (int i = 0; i < 10; i++) {
            if (b[i] != 0) return false;
        }
        return (b[10] & 0xFF) == 0xFF && (b[11] & 0xFF) == 0xFF;
    }

    private static boolean isBlockedIpv4(byte[] addr) {
        if (addr.length != 4) return true;
        int b0 = addr[0] & 0xFF;
        int b1 = addr[1] & 0xFF;
        int b2 = addr[2] & 0xFF;
        if (b0 == 0 || b0 == 10 || b0 == 127) return true;
        if (b0 == 100 && (b1 >= 64 && b1 <= 127)) return true;             // CGNAT 100.64.0.0/10
        if (b0 == 169 && b1 == 254) return true;                            // Link-local 169.254.0.0/16
        if (b0 == 172 && (b1 >= 16 && b1 <= 31)) return true;               // RFC1918 172.16.0.0/12
        if (b0 == 192 && b1 == 168) return true;                            // RFC1918 192.168.0.0/16
        if (b0 == 192 && b1 == 0 && b2 == 0) return true;                   // IETF protocol 192.0.0.0/24
        if (b0 == 192 && b1 == 0 && b2 == 2) return true;                   // TEST-NET-1
        if (b0 == 198 && (b1 == 18 || b1 == 19)) return true;               // Benchmark 198.18.0.0/15
        if (b0 == 198 && b1 == 51 && b2 == 100) return true;                // TEST-NET-2
        if (b0 == 203 && b1 == 0 && b2 == 113) return true;                 // TEST-NET-3
        return b0 >= 224;                                                   // Multicast & reserved 240.0.0.0/4
    }
}

