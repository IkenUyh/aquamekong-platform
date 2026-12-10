package com.aquamekong.service.partner;

import com.aquamekong.entity.partner.PartnerApiKey;
import com.aquamekong.repository.partner.PartnerApiKeyRepository;
import com.aquamekong.security.PartnerApiKeyAuthenticator;
import com.aquamekong.service.partner.PartnerRateLimiter.RateLimitResult;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.Optional;

@Service
@RequiredArgsConstructor
public class PartnerApiKeyAuthService implements PartnerApiKeyAuthenticator {

    private final PartnerApiKeyRepository keyRepository;
    private final PartnerRateLimiter rateLimiter;

    @Override
    public AuthDecision authenticate(String rawKey) {
        Optional<String> prefix = PartnerApiKeys.extractPrefix(rawKey);
        if (prefix.isEmpty()) {
            return new AuthDecision.Invalid();
        }
        Optional<PartnerApiKey> found = keyRepository.findByKeyPrefix(prefix.get());
        if (found.isEmpty()) {
            return new AuthDecision.Invalid();
        }
        PartnerApiKey key = found.get();
        if (!key.isActive() || !PartnerApiKeys.matchesHash(rawKey, key.getKeyHash())) {
            return new AuthDecision.Invalid();
        }
        RateLimitResult rate = rateLimiter.checkAndConsume(key.getId(), key.getRateLimitPerMinute(), key.getDailyQuota());
        if (!rate.allowed()) {
            return new AuthDecision.RateLimited(rate);
        }
        return new AuthDecision.Valid(key.getId(), key.getKeyPrefix(), rate);
    }
}

