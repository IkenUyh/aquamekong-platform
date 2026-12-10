package com.aquamekong.service.bulletin;

import com.aquamekong.dto.bulletin.BulletinDtos.*;
import com.aquamekong.dto.field.FieldDtos;
import com.aquamekong.dto.field.FieldDtos.FieldPlan;
import com.aquamekong.dto.field.FieldDtos.PlanAction;
import com.aquamekong.dto.field.FieldDtos.WaterDay;
import com.aquamekong.entity.bulletin.BulletinShare;
import com.aquamekong.entity.crop.Crop;
import com.aquamekong.entity.field.FieldProfile;
import com.aquamekong.entity.station.Station;
import com.aquamekong.entity.telemetry.Measurement;
import com.aquamekong.entity.user.StationWatch;
import com.aquamekong.entity.user.User;
import com.aquamekong.repository.bulletin.BulletinShareRepository;
import com.aquamekong.repository.user.StationWatchRepository;
import com.aquamekong.repository.user.UserRepository;
import com.aquamekong.service.crop.CropStages;
import com.aquamekong.service.crop.CropStages.CurrentStage;
import com.aquamekong.service.field.ActionPlan;
import com.aquamekong.service.field.FieldPlanService;
import com.aquamekong.service.field.WaterPlan;
import com.aquamekong.service.field.WaterPlan.Et0;
import com.aquamekong.service.watch.StationWatchService;
import com.aquamekong.service.watch.StationWatchService.StationSnapshot;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.function.Function;

/**
 * Bản tin HTX 7 ngày: tổng hợp từ chính các {@code station_watches} của tài khoản (cả theo dõi đặt tay và theo dõi
 * tạo từ hồ sơ ruộng), dùng lại quy tắc mặn của {@link WaterPlan}, {@link ActionPlan} và {@link FieldPlanService}.
 * Phần bón phân chỉ đọc lại các việc có {@code source = "FERTILIZER"} khi {@link FieldPlanService} trả về.
 */
@Service
@RequiredArgsConstructor
public class BulletinService {

    static final String DEFAULT_TITLE = "Bản tin độ mặn 7 ngày";
    static final String FERTILIZER_SOURCE = "FERTILIZER";
    static final String FERT_DELAY_KIND = "FERT_DELAY";

    private static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd/MM");

    private final BulletinShareRepository shareRepository;
    private final StationWatchRepository watchRepository;
    private final UserRepository userRepository;
    private final StationWatchService watchService;
    private final FieldPlanService fieldPlanService;

    @Transactional(readOnly = true)
    public BulletinDto getMyBulletin(String username, Boolean showFieldNamesOverride) {
        User user = findUser(username);
        BulletinShare activeShare = shareRepository.findByUserIdAndRevokedAtIsNull(user.getId()).orElse(null);
        String title = resolveTitle(activeShare == null ? null : activeShare.getTitle());
        boolean showFieldNames = showFieldNamesOverride != null
                ? showFieldNamesOverride
                : (activeShare != null && activeShare.isShowFieldNames());
        return buildBulletin(user.getId(), title, showFieldNames, Instant.now());
    }

    @Transactional(readOnly = true)
    public ShareStatusDto getShareStatus(String username) {
        User user = findUser(username);
        return shareRepository.findByUserIdAndRevokedAtIsNull(user.getId())
                .map(s -> new ShareStatusDto(true, s.getId(), s.getTitle(), s.isShowFieldNames(), s.getCreatedAt()))
                .orElseGet(() -> new ShareStatusDto(false, null, null, false, null));
    }

    /** Tạo link chia sẻ mới; nếu đã có link đang bật thì thu hồi link cũ trước để giữ đúng 1 link hoạt động */
    @Transactional
    public ShareCreatedDto createShare(String username, ShareRequest request) {
        User user = findUser(username);
        OffsetDateTime now = OffsetDateTime.now();
        BulletinShare existing = shareRepository.findByUserIdAndRevokedAtIsNull(user.getId()).orElse(null);
        if (existing != null) {
            existing.setRevokedAt(now);
            shareRepository.saveAndFlush(existing);
        }

        String rawToken = BulletinTokens.generate();
        String title = request == null ? null : cleanTitle(request.title());
        boolean showFieldNames = request != null && Boolean.TRUE.equals(request.showFieldNames());

        BulletinShare created = shareRepository.save(BulletinShare.builder()
                .user(user)
                .tokenHash(BulletinTokens.sha256Hex(rawToken))
                .title(title)
                .showFieldNames(showFieldNames)
                .build());
        return new ShareCreatedDto(created.getId(), rawToken, created.getTitle(), created.isShowFieldNames(),
                created.getCreatedAt());
    }

    @Transactional
    public ShareStatusDto updateShare(String username, ShareRequest request) {
        User user = findUser(username);
        BulletinShare active = shareRepository.findByUserIdAndRevokedAtIsNull(user.getId())
                .orElseThrow(() -> new EntityNotFoundException("Chưa có link chia sẻ nào đang hoạt động."));
        if (request != null) {
            if (request.title() != null) {
                active.setTitle(cleanTitle(request.title()));
            }
            if (request.showFieldNames() != null) {
                active.setShowFieldNames(request.showFieldNames());
            }
        }
        BulletinShare saved = shareRepository.save(active);
        return new ShareStatusDto(true, saved.getId(), saved.getTitle(), saved.isShowFieldNames(), saved.getCreatedAt());
    }

    @Transactional
    public void revokeShare(String username) {
        User user = findUser(username);
        shareRepository.findByUserIdAndRevokedAtIsNull(user.getId()).ifPresent(active -> {
            active.setRevokedAt(OffsetDateTime.now());
            shareRepository.save(active);
        });
    }

    /** Tính bản tin trực tiếp khi mở link công khai từ các theo dõi hiện tại của chủ tài khoản */
    @Transactional(readOnly = true)
    public BulletinDto getPublicBulletin(String rawToken) {
        if (!BulletinTokens.isPlausible(rawToken)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy bản tin.");
        }
        BulletinShare share = shareRepository.findByTokenHash(BulletinTokens.sha256Hex(rawToken))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy bản tin."));
        if (share.getRevokedAt() != null) {
            throw new ResponseStatusException(HttpStatus.GONE, "Link bản tin này đã bị thu hồi.");
        }
        return buildBulletin(share.getUser().getId(), resolveTitle(share.getTitle()), share.isShowFieldNames(),
                Instant.now());
    }

    BulletinDto buildBulletin(Long userId, String title, boolean showFieldNames, Instant now) {
        LocalDate today = now.atZone(ZONE).toLocalDate();
        LocalDate until = today.plusDays(StationWatchService.OUTLOOK_DAYS);
        OffsetDateTime generatedAt = OffsetDateTime.ofInstant(now, ZONE);

        List<StationWatch> watches = watchRepository.findDetailedByUserIdOrderByCreatedAtAsc(userId);
        if (watches.isEmpty()) {
            return new BulletinDto(
                    title,
                    generatedAt,
                    today,
                    until,
                    showFieldNames,
                    false,
                    new BulletinSummary(ActionPlan.GREY, 0, 0, 0, 0, List.of()),
                    List.of());
        }

        Map<Long, StationSnapshot> snapshotCache = new HashMap<>();
        Function<Long, StationSnapshot> snapshots = id -> snapshotCache.computeIfAbsent(id, watchService::snapshot);
        boolean hasFieldWatch = watches.stream().anyMatch(w -> w.getFieldProfile() != null);
        Map<Integer, Et0> et0 = hasFieldWatch ? fieldPlanService.et0ByMonth() : Map.of();

        Map<Long, Station> stationsById = new LinkedHashMap<>();
        Map<Long, List<BulletinRow>> rowsByStation = new LinkedHashMap<>();

        for (StationWatch watch : watches) {
            Station station = watch.getStation();
            stationsById.putIfAbsent(station.getId(), station);
            BulletinRow row = buildRow(watch, snapshots, et0, showFieldNames, today, now);
            rowsByStation.computeIfAbsent(station.getId(), ignored -> new ArrayList<>()).add(row);
        }

        List<BulletinStation> stationDtos = new ArrayList<>();
        for (Map.Entry<Long, List<BulletinRow>> entry : rowsByStation.entrySet()) {
            Long stationId = entry.getKey();
            Station station = stationsById.get(stationId);
            List<BulletinRow> rows = entry.getValue().stream()
                    .sorted(ROW_ORDER)
                    .toList();

            StationSnapshot snapshot = snapshots.apply(stationId);
            Measurement latest = snapshot.latest();
            boolean reporting = latest != null && latest.getValue() != null
                    && !latest.getRecordedAt().toInstant().isBefore(now.minus(StationWatchService.MAX_MEASUREMENT_AGE));
            Double latestSalinity = reporting ? round2(latest.getValue()) : null;
            OffsetDateTime latestMeasuredAt = latest == null ? null : latest.getRecordedAt();
            String stationVerdict = worstVerdict(rows.stream().map(BulletinRow::verdict).toList());

            stationDtos.add(new BulletinStation(
                    stationId,
                    station.getName(),
                    station.getProvince(),
                    latestSalinity,
                    latestMeasuredAt,
                    reporting,
                    stationVerdict,
                    rows));
        }

        stationDtos.sort(STATION_ORDER);

        int rowCount = 0;
        int attentionCount = 0;
        int delayFertilizerCount = 0;
        boolean hasFertilizerAdvice = false;
        Set<String> attentionCrops = new LinkedHashSet<>();
        List<String> stationVerdicts = new ArrayList<>();

        for (BulletinStation st : stationDtos) {
            stationVerdicts.add(st.verdict());
            for (BulletinRow row : st.rows()) {
                rowCount++;
                if (ActionPlan.RED.equals(row.verdict()) || ActionPlan.YELLOW.equals(row.verdict())) {
                    attentionCount++;
                    attentionCrops.add(row.cropLabel());
                }
                if (row.delayFertilizer()) {
                    delayFertilizerCount++;
                }
                if (!row.fertilizerNotes().isEmpty()) {
                    hasFertilizerAdvice = true;
                }
            }
        }

        String overallVerdict = worstVerdict(stationVerdicts);
        BulletinSummary summary = new BulletinSummary(
                overallVerdict,
                stationDtos.size(),
                rowCount,
                attentionCount,
                delayFertilizerCount,
                List.copyOf(attentionCrops));

        return new BulletinDto(
                title,
                generatedAt,
                today,
                until,
                showFieldNames,
                hasFertilizerAdvice,
                summary,
                stationDtos);
    }

    private BulletinRow buildRow(StationWatch watch, Function<Long, StationSnapshot> snapshots,
                                 Map<Integer, Et0> et0, boolean showFieldNames, LocalDate today, Instant now) {
        FieldProfile field = watch.getFieldProfile();
        if (field != null) {
            Optional<FieldPlan> maybePlan = fieldPlanService.plan(field, snapshots, et0, now);
            CurrentStage stage = CropStages.current(
                    field.getCrop().getStages(), field.getPlantedOn(), field.getVarietyDays(), today);
            String stageName = field.getCrop().getStages() != null && field.getCrop().getStages().size() > 1
                    && stage != null ? stage.stage().getName() : null;
            String cropLabel = field.getCrop().getName();
            String fieldName = showFieldNames ? field.getName() : null;
            boolean aquaculture = field.getCrop().getCategory() == Crop.Category.AQUACULTURE;
            double threshold = stage != null && stage.stage().getMaxSalinity() != null
                    ? stage.stage().getMaxSalinity() : watch.getThreshold();
            Double minThreshold = stage != null ? stage.stage().getMinSalinity() : watch.getMinThreshold();

            if (maybePlan.isPresent()) {
                FieldPlan plan = maybePlan.get();
                List<WaterDay> days = plan.waterPlan().days();
                List<String> waterNotes = plan.actions().stream()
                        .filter(a -> ActionPlan.WATER.equals(a.source()) && !ActionPlan.TAKE_WATER.equals(a.kind()))
                        .map(PlanAction::message)
                        .toList();
                // Phần phân bón chỉ đọc lại việc có source = FERTILIZER từ FieldPlanService
                List<PlanAction> fertActions = plan.actions().stream()
                        .filter(a -> FERTILIZER_SOURCE.equals(a.source()))
                        .toList();
                boolean delayFertilizer = fertActions.stream().anyMatch(a -> FERT_DELAY_KIND.equals(a.kind()));
                List<String> fertilizerNotes = fertActions.stream().map(PlanAction::message).toList();

                return new BulletinRow(
                        cropLabel,
                        stageName,
                        fieldName,
                        aquaculture,
                        threshold,
                        minThreshold,
                        plan.verdict(),
                        plan.headline(),
                        safeDaysText(days),
                        WaterPlan.fillBy(days),
                        waterNotes,
                        delayFertilizer,
                        fertilizerNotes,
                        toBulletinDays(days));
            }

            return manualRow(
                    watch.getStation().getId(),
                    snapshots,
                    cropLabel,
                    stageName,
                    fieldName,
                    aquaculture,
                    threshold,
                    minThreshold,
                    now);
        }

        boolean aquaculture = watch.getMinThreshold() != null;
        String cropLabel = cleanTitle(watch.getCrop());
        if (cropLabel == null) {
            cropLabel = "Ngưỡng tự đặt";
        }
        return manualRow(
                watch.getStation().getId(),
                snapshots,
                cropLabel,
                null,
                null,
                aquaculture,
                watch.getThreshold(),
                watch.getMinThreshold(),
                now);
    }

    private BulletinRow manualRow(Long stationId, Function<Long, StationSnapshot> snapshots,
                                  String cropLabel, String stageName, String fieldName, boolean aquaculture,
                                  double threshold, Double minThreshold, Instant now) {
        List<WaterDay> days = WaterPlan.days(snapshots.apply(stationId), threshold, minThreshold, aquaculture, now);
        FieldDtos.WaterPlan waterPlan = new FieldDtos.WaterPlan(days, null, WaterPlan.POND_SALINITY);
        String verdict = ActionPlan.verdict(waterPlan);
        String headline = ActionPlan.headline(verdict, waterPlan, aquaculture);
        return new BulletinRow(
                cropLabel,
                stageName,
                fieldName,
                aquaculture,
                threshold,
                minThreshold,
                verdict,
                headline,
                safeDaysText(days),
                WaterPlan.fillBy(days),
                List.of(),
                false,
                List.of(),
                toBulletinDays(days));
    }

    private static List<BulletinDay> toBulletinDays(List<WaterDay> days) {
        return days.stream()
                .map(d -> new BulletinDay(d.date(), d.status(), d.salinity(), d.riskSalinity(), d.threshold(),
                        d.minThreshold()))
                .toList();
    }

    static String safeDaysText(List<WaterDay> days) {
        List<String> ranges = new ArrayList<>();
        LocalDate start = null;
        LocalDate end = null;
        for (WaterDay day : days) {
            if (WaterPlan.SAFE.equals(day.status())) {
                if (start == null) {
                    start = day.date();
                }
                end = day.date();
            } else if (start != null) {
                ranges.add(formatRange(start, end));
                start = null;
                end = null;
            }
        }
        if (start != null) {
            ranges.add(formatRange(start, end));
        }
        return ranges.isEmpty() ? null : String.join(", ", ranges);
    }

    private static String formatRange(LocalDate start, LocalDate end) {
        return start.equals(end) ? DAY.format(start) : DAY.format(start) + "–" + DAY.format(end);
    }

    private static final Comparator<BulletinRow> ROW_ORDER = Comparator
            .comparingInt((BulletinRow r) -> verdictRank(r.verdict()))
            .thenComparing(BulletinRow::cropLabel, String.CASE_INSENSITIVE_ORDER)
            .thenComparing(r -> r.fieldName() == null ? "" : r.fieldName(), String.CASE_INSENSITIVE_ORDER);

    private static final Comparator<BulletinStation> STATION_ORDER = Comparator
            .comparingInt((BulletinStation s) -> verdictRank(s.verdict()))
            .thenComparing(BulletinStation::stationName, String.CASE_INSENSITIVE_ORDER);

    private static int verdictRank(String verdict) {
        return switch (verdict == null ? "" : verdict) {
            case ActionPlan.RED -> 0;
            case ActionPlan.YELLOW -> 1;
            case ActionPlan.GREY -> 2;
            default -> 3;
        };
    }

    private static String worstVerdict(List<String> verdicts) {
        return verdicts.stream()
                .min(Comparator.comparingInt(BulletinService::verdictRank))
                .orElse(ActionPlan.GREY);
    }

    private static String resolveTitle(String title) {
        String cleaned = cleanTitle(title);
        return cleaned == null ? DEFAULT_TITLE : cleaned;
    }

    private static String cleanTitle(String raw) {
        if (raw == null) return null;
        String trimmed = raw.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static Double round2(Double value) {
        return value == null ? null : Math.round(value * 100.0) / 100.0;
    }

    private User findUser(String username) {
        return userRepository.findByUsername(username)
                .orElseThrow(() -> new EntityNotFoundException("Không tìm thấy người dùng: " + username));
    }
}
