package com.aquamekong.service.bulletin;

import com.aquamekong.dto.bulletin.BulletinDtos.BulletinDto;
import com.aquamekong.dto.bulletin.BulletinDtos.ShareCreatedDto;
import com.aquamekong.dto.bulletin.BulletinDtos.ShareRequest;
import com.aquamekong.dto.field.FieldDtos;
import com.aquamekong.dto.field.FieldDtos.FieldPlan;
import com.aquamekong.dto.field.FieldDtos.PlanAction;
import com.aquamekong.dto.field.FieldDtos.WaterDay;
import com.aquamekong.entity.bulletin.BulletinShare;
import com.aquamekong.entity.crop.Crop;
import com.aquamekong.entity.crop.CropStage;
import com.aquamekong.entity.field.FieldProfile;
import com.aquamekong.entity.forecast.SalinityForecast;
import com.aquamekong.entity.station.Station;
import com.aquamekong.entity.telemetry.Measurement;
import com.aquamekong.entity.user.StationWatch;
import com.aquamekong.entity.user.User;
import com.aquamekong.repository.bulletin.BulletinShareRepository;
import com.aquamekong.repository.user.StationWatchRepository;
import com.aquamekong.repository.user.UserRepository;
import com.aquamekong.service.field.ActionPlan;
import com.aquamekong.service.field.FieldPlanService;
import com.aquamekong.service.field.WaterPlan;
import com.aquamekong.service.watch.StationWatchService;
import com.aquamekong.service.watch.StationWatchService.StationSnapshot;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class BulletinServiceTest {

    private static final ZoneOffset VN = ZoneOffset.ofHours(7);
    private static final LocalDate TODAY = LocalDate.of(2026, 3, 10);
    private static final Instant NOW = OffsetDateTime.of(2026, 3, 10, 8, 0, 0, 0, VN).toInstant();

    @Mock BulletinShareRepository shareRepository;
    @Mock StationWatchRepository watchRepository;
    @Mock UserRepository userRepository;
    @Mock StationWatchService watchService;
    @Mock FieldPlanService fieldPlanService;
    @InjectMocks BulletinService service;

    private final User coopUser = User.builder().id(10L).username("htx_tan_my").email("htx@example.com").build();
    private final Station mytho = Station.builder().id(1L).name("Mỹ Tho").province("Tiền Giang").build();
    private final Station bendon = Station.builder().id(2L).name("Bến Đồn").province("Bến Tre").build();

    @Test
    void groupsByStationAndSplitsRowsPerCropWhileReusingWaterAndFertilizerRules() {
        Crop rice = Crop.builder().id(1L).code("lua").name("Lúa").category(Crop.Category.CROP).build();
        CropStage stage = CropStage.builder().id(11L).code("de_nhanh").name("Đẻ nhánh").stageOrder(2)
                .durationDays(25).maxSalinity(2.0).build();
        CropStage stageOther = CropStage.builder().id(12L).code("lam_dong").name("Làm đòng").stageOrder(3)
                .flexible(true).maxSalinity(1.5).build();
        rice.setStages(List.of(stage, stageOther));

        FieldProfile riceField = FieldProfile.builder().id(50L).user(coopUser).name("Ruộng Ô 3").station(mytho)
                .crop(rice).plantedOn(TODAY.minusDays(20)).varietyDays(95).hasPond(true).pondVolumeM3(300.0).build();

        StationWatch fieldWatch = StationWatch.builder().id(100L).user(coopUser).station(mytho)
                .fieldProfile(riceField).threshold(2.0).crop("Lúa").build();
        StationWatch manualDurian = StationWatch.builder().id(101L).user(coopUser).station(mytho)
                .threshold(1.0).crop("Sầu riêng").build();
        StationWatch silentShrimp = StationWatch.builder().id(102L).user(coopUser).station(bendon)
                .threshold(15.0).minThreshold(5.0).crop("Tôm sú").build();

        when(watchRepository.findDetailedByUserIdOrderByCreatedAtAsc(10L))
                .thenReturn(List.of(fieldWatch, manualDurian, silentShrimp));
        when(fieldPlanService.et0ByMonth()).thenReturn(Map.of());

        // Mỹ Tho: hôm nay và ngày mai SAFE (0.8‰), từ +2 tới +7 EXCEED (3.5‰)
        List<SalinityForecast> mythoForecasts = IntStream.rangeClosed(0, 7).mapToObj(i -> SalinityForecast.builder()
                .forecastDate(TODAY.plusDays(i)).predictedSalinity(i < 2 ? 0.8 : 3.5).build()).toList();
        StationSnapshot mythoSnapshot = new StationSnapshot(
                Measurement.builder().value(0.8).recordedAt(TODAY.atStartOfDay().atOffset(VN)).build(),
                mythoForecasts);
        when(watchService.snapshot(1L)).thenReturn(mythoSnapshot);

        // Bến Đồn: mất tín hiệu (cũ hơn 3 ngày) -> GREY
        when(watchService.snapshot(2L)).thenReturn(new StationSnapshot(
                Measurement.builder().value(8.0).recordedAt(TODAY.minusDays(5).atStartOfDay().atOffset(VN)).build(),
                mythoForecasts));

        List<WaterDay> riceDays = WaterPlan.days(mythoSnapshot, 2.0, null, false, NOW);
        FieldDtos.WaterPlan wp = new FieldDtos.WaterPlan(riceDays, null, 0.0);
        FieldPlan ricePlan = new FieldPlan(
                ActionPlan.YELLOW,
                "Có, tới hết ngày 11/03; từ 12/03 nước sông mặn.",
                List.of(
                        new PlanAction(ActionPlan.STORE, ActionPlan.HIGH, TODAY.plusDays(1), TODAY.plusDays(1),
                                null, "Trữ đầy ao trước hết ngày 11/03", ActionPlan.WATER),
                        new PlanAction("FERT_DELAY", ActionPlan.HIGH, TODAY.plusDays(2), TODAY.plusDays(4),
                                null, "Hoãn bón đạm ngày 12/03 tới sau ngày rửa mặn", "FERTILIZER"),
                        new PlanAction("FERT_SWAP", ActionPlan.MEDIUM, TODAY.plusDays(2), TODAY.plusDays(2),
                                null, "Đổi KCl sang K₂SO₄", "FERTILIZER"),
                        new PlanAction(ActionPlan.TAKE_WATER, ActionPlan.LOW, TODAY, TODAY.plusDays(1),
                                null, "Lấy nước được: 10/03–11/03", ActionPlan.WATER)),
                wp);
        when(fieldPlanService.plan(eq(riceField), any(), any(), eq(NOW))).thenReturn(Optional.of(ricePlan));

        BulletinDto hiddenFields = service.buildBulletin(10L, "Bản tin HTX Tân Mỹ", false, NOW);
        assertThat(hiddenFields.title()).isEqualTo("Bản tin HTX Tân Mỹ");
        assertThat(hiddenFields.showFieldNames()).isFalse();
        assertThat(hiddenFields.hasFertilizerAdvice()).isTrue();
        assertThat(hiddenFields.summary().stationCount()).isEqualTo(2);
        assertThat(hiddenFields.summary().rowCount()).isEqualTo(3);
        assertThat(hiddenFields.summary().attentionCount()).isEqualTo(2);
        assertThat(hiddenFields.summary().delayFertilizerCount()).isEqualTo(1);
        assertThat(hiddenFields.summary().attentionCrops()).containsExactlyInAnyOrder("Lúa", "Sầu riêng");
        assertThat(hiddenFields.summary().overallVerdict()).isEqualTo(ActionPlan.YELLOW);

        // Mỗi trạm chỉ đọc snapshot 1 lần dù có 2 theo dõi ở Mỹ Tho
        verify(watchService, times(1)).snapshot(1L);
        verify(watchService, times(1)).snapshot(2L);

        assertThat(hiddenFields.stations()).hasSize(2);
        var mythoDto = hiddenFields.stations().get(0);
        assertThat(mythoDto.stationName()).isEqualTo("Mỹ Tho");
        assertThat(mythoDto.reporting()).isTrue();
        assertThat(mythoDto.latestSalinity()).isEqualTo(0.8);
        assertThat(mythoDto.rows()).hasSize(2);
        assertThat(mythoDto.rows().get(0).fieldName()).isNull();
        assertThat(mythoDto.rows().get(0).cropLabel()).isEqualTo("Lúa");
        assertThat(mythoDto.rows().get(0).delayFertilizer()).isTrue();
        assertThat(mythoDto.rows().get(0).fertilizerNotes()).hasSize(2);
        assertThat(mythoDto.rows().get(0).safeDaysText()).isEqualTo("10/03–11/03");
        assertThat(mythoDto.rows().get(1).cropLabel()).isEqualTo("Sầu riêng");
        assertThat(mythoDto.rows().get(1).delayFertilizer()).isFalse();

        var bendonDto = hiddenFields.stations().get(1);
        assertThat(bendonDto.reporting()).isFalse();
        assertThat(bendonDto.latestSalinity()).isNull();
        assertThat(bendonDto.verdict()).isEqualTo(ActionPlan.GREY);
        assertThat(bendonDto.rows().get(0).aquaculture()).isTrue();

        // Khi bật showFieldNames, tên ruộng mới được trả ra
        BulletinDto shownFields = service.buildBulletin(10L, "Bản tin HTX Tân Mỹ", true, NOW);
        assertThat(shownFields.stations().get(0).rows().get(0).fieldName()).isEqualTo("Ruộng Ô 3");
    }

    @Test
    void manualWatchWithRiskAndMinThresholdEvaluatesSameRules() {
        StationWatch shrimp = StationWatch.builder().id(1L).user(coopUser).station(mytho)
                .threshold(12.0).minThreshold(4.0).crop("Tôm thẻ").build();
        when(watchRepository.findDetailedByUserIdOrderByCreatedAtAsc(10L)).thenReturn(List.of(shrimp));

        // Hôm nay 2‰ (dưới cận dưới 4‰ -> EXCEED quá ngọt)
        List<SalinityForecast> forecasts = IntStream.rangeClosed(0, 7).mapToObj(i -> SalinityForecast.builder()
                .forecastDate(TODAY.plusDays(i)).predictedSalinity(i == 0 ? 2.0 : 6.0).riskSalinity(8.0).build()).toList();
        when(watchService.snapshot(1L)).thenReturn(new StationSnapshot(
                Measurement.builder().value(2.0).recordedAt(TODAY.atStartOfDay().atOffset(VN)).build(),
                forecasts));

        BulletinDto dto = service.buildBulletin(10L, BulletinService.DEFAULT_TITLE, false, NOW);
        assertThat(dto.summary().overallVerdict()).isEqualTo(ActionPlan.RED);
        var row = dto.stations().get(0).rows().get(0);
        assertThat(row.headline()).contains("quá ngọt");
        assertThat(row.safeDaysText()).isEqualTo("11/03–17/03");
    }

    @Test
    void shareLifecycleHashesTokenRevokesOldAndBlocksRevokedAccess() {
        when(userRepository.findByUsername("htx_tan_my")).thenReturn(Optional.of(coopUser));
        BulletinShare oldActive = BulletinShare.builder().id(5L).user(coopUser).tokenHash("a".repeat(64)).build();
        when(shareRepository.findByUserIdAndRevokedAtIsNull(10L)).thenReturn(Optional.of(oldActive));
        when(shareRepository.save(any(BulletinShare.class))).thenAnswer(inv -> {
            BulletinShare s = inv.getArgument(0);
            if (s.getId() == null) s.setId(6L);
            return s;
        });

        ShareCreatedDto created = service.createShare("htx_tan_my", new ShareRequest("  Bản tin tuần 10  ", true));
        assertThat(oldActive.getRevokedAt()).isNotNull();
        verify(shareRepository).saveAndFlush(oldActive);
        assertThat(created.token()).hasSizeGreaterThanOrEqualTo(32);

        ArgumentCaptor<BulletinShare> captor = ArgumentCaptor.forClass(BulletinShare.class);
        verify(shareRepository).save(captor.capture());
        String savedHash = captor.getValue().getTokenHash();
        assertThat(savedHash).isEqualTo(BulletinTokens.sha256Hex(created.token()));
        assertThat(savedHash).isNotEqualTo(created.token());

        // Mở khi đang bật -> 200
        BulletinShare stored = captor.getValue();
        when(shareRepository.findByTokenHash(savedHash)).thenReturn(Optional.of(stored));
        when(watchRepository.findDetailedByUserIdOrderByCreatedAtAsc(10L)).thenReturn(List.of());
        BulletinDto publicDto = service.getPublicBulletin(created.token());
        assertThat(publicDto.title()).isEqualTo("Bản tin tuần 10");
        assertThat(publicDto.stations()).isEmpty();

        // Sau khi thu hồi -> 410 Gone
        stored.setRevokedAt(OffsetDateTime.now());
        assertThatThrownBy(() -> service.getPublicBulletin(created.token()))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(e -> assertThat(((ResponseStatusException) e).getStatusCode()).isEqualTo(HttpStatus.GONE));

        // Token sai hoặc ngắn -> 404 Not Found
        assertThatThrownBy(() -> service.getPublicBulletin("bad"))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(e -> assertThat(((ResponseStatusException) e).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND));
    }
}
