package com.aquamekong.service.partner;

import com.aquamekong.config.PartnerApiProperties;
import com.aquamekong.entity.partner.PartnerApiKey;
import com.aquamekong.entity.partner.PartnerWebhook;
import com.aquamekong.entity.station.Station;
import com.aquamekong.entity.telemetry.Measurement;
import com.aquamekong.repository.partner.PartnerWebhookRepository;
import com.aquamekong.service.watch.StationWatchService.StationSnapshot;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.io.IOException;
import java.net.InetAddress;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PartnerWebhookDispatcherTest {

    @Mock
    PartnerWebhookRepository webhookRepository;

    private final ObjectMapper objectMapper = new ObjectMapper().registerModule(new JavaTimeModule());

    private static WebhookUrlValidator publicValidator() {
        return new WebhookUrlValidator(
                host -> new InetAddress[]{InetAddress.getByAddress(host, new byte[]{93, (byte) 184, (byte) 216, 34})});
    }

    private static PartnerWebhook webhook(long id, double threshold, boolean exceeding, String url) {
        Station station = Station.builder().id(1L).code("ST01").name("Mỹ Tho").province("Tiền Giang").build();
        PartnerApiKey key = PartnerApiKey.builder().id(10L).keyPrefix("amk_123456789012").active(true).build();
        return PartnerWebhook.builder()
                .id(id)
                .apiKey(key)
                .station(station)
                .url(url)
                .secret("whsec_secret123")
                .threshold(threshold)
                .active(true)
                .forecastExceeding(exceeding)
                .build();
    }

    @Test
    void postsSignedPayloadOnlyWhenStateChangesAndHidesRawSalinityByDefault() {
        PartnerWebhook changed = webhook(1L, 2.0, false, "https://partner.vn/hook-1");
        PartnerWebhook unchanged = webhook(2L, 5.0, false, "https://partner.vn/hook-2");
        when(webhookRepository.findActiveForDispatch()).thenReturn(List.of(changed, unchanged));

        List<String> sentBodies = new ArrayList<>();
        List<Map<String, String>> sentHeaders = new ArrayList<>();
        PartnerApiProperties props = PartnerApiProperties.defaults();
        PartnerWebhookDispatcher dispatcher = new PartnerWebhookDispatcher(
                webhookRepository, publicValidator(), props, objectMapper,
                (uri, headers, body) -> {
                    sentHeaders.add(headers);
                    sentBodies.add(body);
                    return 200;
                },
                ms -> {});

        Instant now = Instant.now();
        StationSnapshot snapshot = new StationSnapshot(
                Measurement.builder().value(3.2).recordedAt(OffsetDateTime.now()).build(),
                List.of());

        dispatcher.check(id -> snapshot, now);

        assertThat(sentBodies).hasSize(1);
        assertThat(sentBodies.get(0)).contains("\"event\":\"salinity.threshold.exceeded\"");
        assertThat(sentBodies.get(0)).doesNotContain("latestSalinity");
        Map<String, String> headers = sentHeaders.get(0);
        assertThat(headers.get("X-AquaMekong-Event")).isEqualTo("salinity.threshold.exceeded");
        long ts = Long.parseLong(headers.get("X-AquaMekong-Timestamp"));
        assertThat(WebhookSigner.verify("whsec_secret123", ts, sentBodies.get(0), headers.get("X-AquaMekong-Signature"))).isTrue();
        assertThat(changed.isForecastExceeding()).isTrue();
        assertThat(changed.getLastStatusCode()).isEqualTo(200);
        verify(webhookRepository).saveAll(List.of(changed));
    }

    @Test
    void retriesTransientErrorsAndIsolatesBrokenWebhookFromNextOne() {
        PartnerWebhook broken = webhook(1L, 2.0, false, "https://broken.vn/hook");
        PartnerWebhook ok = webhook(2L, 2.0, false, "https://ok.vn/hook");
        when(webhookRepository.findActiveForDispatch()).thenReturn(List.of(broken, ok));

        PartnerApiProperties props = PartnerApiProperties.defaults();
        props.getWebhook().setMaxAttempts(3);
        props.getWebhook().setRetryBackoffMs(1);

        AtomicInteger brokenAttempts = new AtomicInteger();
        PartnerWebhookDispatcher dispatcher = new PartnerWebhookDispatcher(
                webhookRepository, publicValidator(), props, objectMapper,
                (uri, headers, body) -> {
                    if (uri.getHost().equals("broken.vn")) {
                        brokenAttempts.incrementAndGet();
                        throw new IOException("Connection timed out");
                    }
                    return 202;
                },
                ms -> {});

        StationSnapshot snapshot = new StationSnapshot(
                Measurement.builder().value(3.0).recordedAt(OffsetDateTime.now()).build(),
                List.of());

        dispatcher.check(id -> snapshot, Instant.now());

        assertThat(brokenAttempts.get()).isEqualTo(3);
        assertThat(broken.isForecastExceeding()).isFalse(); // Chưa gửi được -> giữ false để thử lại lượt sau
        assertThat(broken.getLastError()).contains("Connection timed out");
        assertThat(ok.isForecastExceeding()).isTrue();
        assertThat(ok.getLastStatusCode()).isEqualTo(202);
        verify(webhookRepository).saveAll(List.of(broken, ok));
    }
}

