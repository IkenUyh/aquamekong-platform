package com.aquamekong.security;

import com.aquamekong.service.partner.PartnerRateLimiter.RateLimitResult;

/**
 * Hợp đồng xác thực API key đối tác tách khỏi implementation để {@code @WebMvcTest}
 * không bắt buộc phải nạp toàn bộ JPA repository của partner API.
 */
public interface PartnerApiKeyAuthenticator {

    AuthDecision authenticate(String rawKey);

    sealed interface AuthDecision permits AuthDecision.Valid, AuthDecision.Invalid, AuthDecision.RateLimited {
        record Valid(long keyId, String keyPrefix, RateLimitResult rateLimit) implements AuthDecision {
        }

        record Invalid() implements AuthDecision {
        }

        record RateLimited(RateLimitResult rateLimit) implements AuthDecision {
        }
    }
}

