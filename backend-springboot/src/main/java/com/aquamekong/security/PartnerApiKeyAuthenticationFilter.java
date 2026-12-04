package com.aquamekong.security;

import com.aquamekong.security.PartnerApiKeyAuthenticator.AuthDecision;
import com.aquamekong.service.partner.PartnerRateLimiter.RateLimitResult;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Xác thực API key đối tác qua header {@code X-API-Key} chỉ trên tiền tố {@code /api/partner/v1/**}.
 * Cấp {@code ROLE_PARTNER} (tách biệt hoàn toàn với {@code ROLE_USER}/{@code ROLE_DEVICE} của app).
 */
@Component
@RequiredArgsConstructor
public class PartnerApiKeyAuthenticationFilter extends OncePerRequestFilter {

    public static final String HEADER = "X-API-Key";
    public static final String ROLE_PARTNER = "ROLE_PARTNER";
    public static final String PARTNER_PREFIX = "/api/partner/v1";

    private final ObjectProvider<PartnerApiKeyAuthenticator> authenticatorProvider;
    private final ObjectMapper objectMapper;

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        if (HttpMethod.OPTIONS.matches(request.getMethod())) {
            return true;
        }
        String uri = request.getRequestURI();
        return !(uri.equals(PARTNER_PREFIX) || uri.startsWith(PARTNER_PREFIX + "/"));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String provided = request.getHeader(HEADER);
        if (provided == null || provided.isBlank()) {
            chain.doFilter(request, response);
            return;
        }
        PartnerApiKeyAuthenticator authenticator = authenticatorProvider.getIfAvailable();
        if (authenticator == null) {
            chain.doFilter(request, response);
            return;
        }

        AuthDecision decision = authenticator.authenticate(provided.trim());
        if (decision instanceof AuthDecision.Invalid) {
            writeError(response, request, HttpStatus.UNAUTHORIZED, "API key không hợp lệ hoặc đã bị thu hồi");
            return;
        }
        if (decision instanceof AuthDecision.RateLimited limited) {
            applyRateHeaders(response, limited.rateLimit());
            response.setHeader(HttpHeaders.RETRY_AFTER, String.valueOf(limited.rateLimit().retryAfterSeconds()));
            String message = "DAILY".equals(limited.rateLimit().limitReason())
                    ? "Đã vượt hạn mức lượt gọi trong ngày của API key"
                    : "Đã vượt giới hạn số lượt gọi mỗi phút của API key";
            writeError(response, request, HttpStatus.TOO_MANY_REQUESTS, message);
            return;
        }
        if (decision instanceof AuthDecision.Valid valid) {
            applyRateHeaders(response, valid.rateLimit());
            var auth = new UsernamePasswordAuthenticationToken(
                    "partner:" + valid.keyPrefix(),
                    null,
                    List.of(new SimpleGrantedAuthority(ROLE_PARTNER)));
            var context = SecurityContextHolder.createEmptyContext();
            context.setAuthentication(auth);
            SecurityContextHolder.setContext(context);
        }
        chain.doFilter(request, response);
    }

    private static void applyRateHeaders(HttpServletResponse response, RateLimitResult rate) {
        response.setHeader("X-RateLimit-Limit", String.valueOf(rate.minuteLimit()));
        response.setHeader("X-RateLimit-Remaining", String.valueOf(rate.minuteRemaining()));
        response.setHeader("X-RateLimit-Reset", String.valueOf(rate.minuteResetEpoch()));
        response.setHeader("X-Quota-Daily-Limit", String.valueOf(rate.dailyLimit()));
        response.setHeader("X-Quota-Daily-Remaining", String.valueOf(rate.dailyRemaining()));
    }

    private void writeError(HttpServletResponse response, HttpServletRequest request, HttpStatus status, String message)
            throws IOException {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("timestamp", OffsetDateTime.now().toString());
        body.put("status", status.value());
        body.put("error", status.getReasonPhrase());
        body.put("message", message);
        body.put("path", request.getRequestURI());
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        objectMapper.writeValue(response.getOutputStream(), body);
    }
}
