package com.aquamekong.controller.partner;

import com.aquamekong.controller.telemetry.MeasurementController;
import com.aquamekong.dto.partner.PartnerDtos.PartnerDailyMeasurementDto;
import com.aquamekong.dto.partner.PartnerDtos.PartnerStationDto;
import com.aquamekong.dto.telemetry.MeasurementDto;
import com.aquamekong.security.JsonAuthErrorHandler;
import com.aquamekong.security.JwtService;
import com.aquamekong.security.PartnerApiKeyAuthenticationFilter;
import com.aquamekong.security.PartnerApiKeyAuthenticator;
import com.aquamekong.security.PartnerApiKeyAuthenticator.AuthDecision;
import com.aquamekong.security.SecurityConfig;
import com.aquamekong.service.partner.PartnerCsvWriter;
import com.aquamekong.service.partner.PartnerDataService;
import com.aquamekong.service.partner.PartnerRateLimiter.RateLimitResult;
import com.aquamekong.service.telemetry.MeasurementService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.test.context.support.WithAnonymousUser;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest({PartnerApiController.class, MeasurementController.class})
@Import({SecurityConfig.class, JwtService.class, JsonAuthErrorHandler.class, PartnerApiKeyAuthenticationFilter.class})
@TestPropertySource(properties = {
        "app.security.ingest-api-key=iot-secret-key",
        "app.partner.raw-measurements-enabled=false"
})
@WithAnonymousUser
class PartnerApiControllerTest {

    @Autowired MockMvc mvc;
    @MockBean PartnerDataService dataService;
    @MockBean MeasurementService measurementService;
    @MockBean PartnerApiKeyAuthenticator authenticator;
    @MockBean UserDetailsService userDetailsService;

    private static final String VALID_KEY = "amk_0123456789ab_secretvalue";
    private static final String REVOKED_KEY = "amk_fedcba987654_revokedsecret";
    private static final String QUOTA_KEY = "amk_111122223333_limitedsecret";

    private static final RateLimitResult OK_RATE = new RateLimitResult(
            true, 30, 29, 1_800_000_060L, 1000, 999, 0, null);

    @Test
    void validPartnerKeyReadsStationsDailyAndCsvWithRateHeaders() throws Exception {
        when(authenticator.authenticate(VALID_KEY))
                .thenReturn(new AuthDecision.Valid(1L, "amk_0123456789ab", OK_RATE));
        when(dataService.listStations(null, null)).thenReturn(List.of(
                new PartnerStationDto(1L, "ST01", "Trạm Mỹ Tho", "Tiền Giang", "Sông Tiền",
                        106.36, 10.35, "ACTIVE", LocalDate.of(2026, 4, 1), 2.15, "MEDIUM")));

        mvc.perform(get("/api/partner/v1/stations").header("X-API-Key", VALID_KEY))
                .andExpect(status().isOk())
                .andExpect(header().string("X-RateLimit-Limit", "30"))
                .andExpect(header().string("X-RateLimit-Remaining", "29"))
                .andExpect(header().string("X-Quota-Daily-Limit", "1000"))
                .andExpect(jsonPath("$[0].name").value("Trạm Mỹ Tho"))
                .andExpect(jsonPath("$[0].latestDailySalinity").value(2.15));

        LocalDate from = LocalDate.of(2026, 4, 1);
        LocalDate to = LocalDate.of(2026, 4, 3);
        when(dataService.dailyMeasurements(1L, from, to, "salinity")).thenReturn(List.of(
                new PartnerDailyMeasurementDto(1L, "ST01", "Trạm Mỹ Tho", from, "salinity", "‰", 2.1, 1.9, 2.3, 24)));
        mvc.perform(get("/api/partner/v1/measurements/station/1/daily")
                        .param("from", "2026-04-01").param("to", "2026-04-03").param("metricType", "salinity")
                        .header("X-API-Key", VALID_KEY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].avgValue").value(2.1));

        byte[] csv = PartnerCsvWriter.write(List.of("station_name"), List.of(List.of("Trạm Mỹ Tho")));
        when(dataService.exportMeasurementsCsv(1L, from, to, null, "daily")).thenReturn(csv);
        mvc.perform(get("/api/partner/v1/exports/measurements.csv")
                        .param("stationId", "1").param("from", "2026-04-01").param("to", "2026-04-03")
                        .header("X-API-Key", VALID_KEY))
                .andExpect(status().isOk())
                .andExpect(content().contentType("text/csv;charset=UTF-8"))
                .andExpect(content().bytes(csv));
    }

    @Test
    void missingOrRevokedKeyReturns401() throws Exception {
        mvc.perform(get("/api/partner/v1/stations"))
                .andExpect(status().isUnauthorized());

        when(authenticator.authenticate(REVOKED_KEY)).thenReturn(new AuthDecision.Invalid());
        mvc.perform(get("/api/partner/v1/stations").header("X-API-Key", REVOKED_KEY))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("API key không hợp lệ hoặc đã bị thu hồi"));

        verifyNoInteractions(dataService);
    }

    @Test
    void rateLimitedKeyReturns429WithRetryAfter() throws Exception {
        RateLimitResult blocked = new RateLimitResult(
                false, 30, 0, 1_800_000_060L, 1000, 500, 42, "MINUTE");
        when(authenticator.authenticate(QUOTA_KEY)).thenReturn(new AuthDecision.RateLimited(blocked));

        mvc.perform(get("/api/partner/v1/stations").header("X-API-Key", QUOTA_KEY))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().string("Retry-After", "42"))
                .andExpect(header().string("X-RateLimit-Remaining", "0"));

        verifyNoInteractions(dataService);
    }

    @Test
    void rawMeasurementsBlockedByDefaultRynanFlag() throws Exception {
        when(authenticator.authenticate(VALID_KEY))
                .thenReturn(new AuthDecision.Valid(1L, "amk_0123456789ab", OK_RATE));
        when(dataService.rawMeasurements(1L, LocalDate.of(2026, 4, 1), LocalDate.of(2026, 4, 2), null))
                .thenThrow(new ResponseStatusException(HttpStatus.FORBIDDEN, "RYNAN raw disabled"));

        mvc.perform(get("/api/partner/v1/measurements/station/1/raw")
                        .param("from", "2026-04-01").param("to", "2026-04-02")
                        .header("X-API-Key", VALID_KEY))
                .andExpect(status().isForbidden());
    }

    @Test
    void partnerKeyIsIsolatedFromWriteAndAppRoutesAndIotIngestStillWorks() throws Exception {
        when(authenticator.authenticate(VALID_KEY))
                .thenReturn(new AuthDecision.Valid(1L, "amk_0123456789ab", OK_RATE));

        // Khoá đối tác không gọi được endpoint của app (/api/v1/measurements/ingest)
        mvc.perform(post("/api/v1/measurements/ingest")
                        .header("X-API-Key", VALID_KEY)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sensorCode\":\"S1\",\"value\":1.2}"))
                .andExpect(status().isUnauthorized());

        // Đường dẫn partner từ chối mọi method ghi
        mvc.perform(post("/api/partner/v1/stations").header("X-API-Key", VALID_KEY))
                .andExpect(status().isForbidden());

        // Luồng thiết bị IoT hiện có vẫn hoạt động bình thường với INGEST_API_KEY
        when(measurementService.ingestTelemetry(any())).thenReturn(MeasurementDto.builder().id(99L).value(1.2).build());
        mvc.perform(post("/api/v1/measurements/ingest")
                        .header("X-API-Key", "iot-secret-key")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sensorCode\":\"S1\",\"value\":1.2}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(99));

        // Khoá IoT không mở được Partner API
        when(authenticator.authenticate("iot-secret-key")).thenReturn(new AuthDecision.Invalid());
        mvc.perform(get("/api/partner/v1/stations").header("X-API-Key", "iot-secret-key"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void appUserJwtWithoutPartnerKeyCannotCallPartnerEndpoints() throws Exception {
        mvc.perform(get("/api/partner/v1/stations"))
                .andExpect(status().isForbidden());
    }
}
