package com.aquamekong.service.field;

import com.aquamekong.dto.field.FieldDtos.Exposure;
import com.aquamekong.dto.field.SowingDtos.Candidate;
import com.aquamekong.dto.field.SowingDtos;
import com.aquamekong.dto.field.SowingDtos.Window;
import com.aquamekong.entity.crop.Crop;
import com.aquamekong.entity.crop.CropStage;
import com.aquamekong.service.crop.CropStages;
import com.aquamekong.service.crop.CropStages.CurrentStage;
import com.aquamekong.service.field.SalinityExposure.Season;

import java.time.LocalDate;
import java.time.MonthDay;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.TreeMap;
import java.util.function.Predicate;

/**
 * Lịch xuống giống né mặn cho cây chia giai đoạn (lúa): thử từng ngày gieo 01/09 → 28/02 (cách 5 ngày) trên từng năm
 * lịch sử của trạm, không lấy "ngày đỉnh mặn trung bình" vì đỉnh mặn xê dịch nhiều giữa các năm.
 * <p>
 * Mỗi năm: dựng vụ bằng {@link SalinityExposure#season} và tính bằng {@link SalinityExposure#compute} với hôm nay là
 * ngày cuối vụ (cùng đường FAO và hệ số nhạy giai đoạn với mức mặn tích lũy của ruộng). Năm có dưới 80% số ngày của vụ
 * có số đo thì bỏ. Ghi lại: giai đoạn nhạy nhất (làm đòng – trổ) có ngày nào mặn hơn ngưỡng của giai đoạn đó không, và
 * % năng suất có thể giảm. Không dùng trạm lân cận thay thế: trạm gần có thể nằm trên sông khác.
 */
public final class SowingCalendar {

    public static final String SUGGEST = "SUGGEST";
    public static final String NO_SAFE_DATE = "NO_SAFE_DATE";
    public static final String NONE_EXCEEDED = "NONE_EXCEEDED";
    public static final String INSUFFICIENT_DATA = "INSUFFICIENT_DATA";

    /** Dưới ngần này mùa khô đủ số đo (hoặc năm tính được cho một ngày gieo) thì không gợi ý */
    static final int MIN_YEARS = 3;
    static final double MIN_COVERAGE = 0.8;
    static final int STEP_DAYS = 5;
    /** Ngày gieo có % giảm năng suất hơn mức tốt nhất không quá ngần này điểm vẫn tính vào khoảng nên gieo */
    static final int LOSS_TOLERANCE = 2;

    /** 01/09 → 28/02 của một năm không nhuận, nên không bao giờ ra 29/02 */
    static final List<MonthDay> CANDIDATES = candidates();

    private SowingCalendar() {
    }

    private record YearResult(boolean exceeded, Integer loss, Double maxSensitive) {
    }

    public static SowingDtos.SowingCalendar calendar(Long stationId, String stationName, Crop crop, int varietyDays,
                                          Map<LocalDate, Double> dailyMax, LocalDate today) {
        List<CropStage> stages = crop.getStages();
        int sowingYear = today.getMonthValue() >= 3 ? today.getYear() : today.getYear() - 1;
        LocalDate reference = LocalDate.of(sowingYear, 9, 1);
        CropStage sensitive = sensitiveStage(stages, reference, varietyDays);
        int[] window = stageWindow(stages, sensitive, reference, varietyDays);
        Double limit = sensitive.getMaxSalinity();
        List<Integer> seasons = SalinityClimatology.usableDrySeasons(dailyMax);

        if (seasons.size() < MIN_YEARS) {
            return new SowingDtos.SowingCalendar(INSUFFICIENT_DATA, stationId, stationName, crop.getCode(), varietyDays,
                    sensitive.getName(), limit, seasons, List.of(), List.of(), null);
        }

        NavigableMap<LocalDate, Double> daily = new TreeMap<>(dailyMax);
        int firstYear = daily.firstKey().getYear();
        int lastYear = daily.lastKey().getYear() + 1;
        List<Candidate> candidates = new ArrayList<>();
        for (MonthDay md : CANDIDATES) {
            List<YearResult> years = new ArrayList<>();
            for (int year = firstYear; year <= lastYear; year++) {
                LocalDate sow = md.atYear(md.getMonthValue() >= 9 ? year - 1 : year);
                YearResult result = simulate(crop, varietyDays, sow, daily, window, limit);
                if (result != null) years.add(result);
            }
            LocalDate sowOn = md.atYear(md.getMonthValue() >= 9 ? sowingYear : sowingYear + 1);
            List<Integer> losses = years.stream().map(YearResult::loss).filter(l -> l != null).sorted().toList();
            candidates.add(new Candidate(sowOn, sowOn.plusDays(window[0]), sowOn.plusDays(window[1]),
                    sowOn.plusDays(varietyDays - 1L), years.size(),
                    (int) years.stream().filter(YearResult::exceeded).count(),
                    losses.isEmpty() ? null : (int) Math.round(SalinityClimatology.percentile(
                            losses.stream().map(Integer::doubleValue).toList(), 0.5)),
                    losses.isEmpty() ? null : losses.get(losses.size() - 1),
                    years.stream().map(YearResult::maxSensitive).filter(v -> v != null)
                            .max(Double::compare).orElse(null)));
        }
        return suggest(stationId, stationName, crop.getCode(), varietyDays, sensitive, seasons, candidates);
    }

    /** null khi năm này thiếu số đo (dưới 80% số ngày của vụ) */
    private static YearResult simulate(Crop crop, int varietyDays, LocalDate sow, NavigableMap<LocalDate, Double> daily,
                                       int[] window, Double limit) {
        LocalDate end = sow.plusDays(varietyDays - 1L);
        NavigableMap<LocalDate, Double> season = daily.subMap(sow, true, end, true);
        if (season.size() < Math.ceil(varietyDays * MIN_COVERAGE)) return null;
        Season s = SalinityExposure.season(crop, sow, varietyDays, end);
        Exposure exposure = SalinityExposure.compute(crop, s, sow, varietyDays, season, end);
        Double max = season.subMap(sow.plusDays(window[0]), true, sow.plusDays(window[1]), true).values().stream()
                .max(Double::compare).orElse(null);
        return new YearResult(limit != null && max != null && max > limit, exposure.yieldLossPercent(), max);
    }

    private static SowingDtos.SowingCalendar suggest(Long stationId, String stationName, String cropCode, int varietyDays,
                                          CropStage sensitive, List<Integer> seasons, List<Candidate> candidates) {
        List<Candidate> eligible = candidates.stream().filter(c -> c.yearsEvaluated() >= MIN_YEARS).toList();
        String status;
        List<Window> sow = List.of();
        Window avoid = null;
        if (eligible.isEmpty()) {
            status = INSUFFICIENT_DATA;
        } else if (eligible.stream().allMatch(c -> c.yearsExceeded() == 0)) {
            status = NONE_EXCEEDED;
        } else if (eligible.stream().allMatch(c -> c.yearsExceeded() == c.yearsEvaluated())) {
            status = NO_SAFE_DATE;
        } else {
            status = SUGGEST;
            double bestShare = eligible.stream().mapToDouble(SowingCalendar::share).min().orElseThrow();
            int bestLoss = eligible.stream().filter(c -> share(c) == bestShare).mapToInt(SowingCalendar::loss).min().orElseThrow();
            sow = runs(candidates, c -> share(c) == bestShare && loss(c) <= bestLoss + LOSS_TOLERANCE).stream()
                    .sorted(Comparator.<List<Candidate>>comparingInt(List::size).reversed()
                            .thenComparingInt(r -> r.stream().mapToInt(SowingCalendar::loss).max().orElse(0)))
                    .limit(2)
                    .map(SowingCalendar::window)
                    .sorted(Comparator.comparing(Window::from))
                    .toList();

            double worstShare = eligible.stream().mapToDouble(SowingCalendar::share).max().orElseThrow();
            // Nên tránh: cả đoạn trổ gặp mặn nhiều năm nhất, không lọc theo % (% chỉ để xếp khoảng nên gieo)
            avoid = runs(candidates, c -> share(c) == worstShare).stream()
                    .max(Comparator.comparingInt(List::size)).map(SowingCalendar::window).orElse(null);
        }
        return new SowingDtos.SowingCalendar(status, stationId, stationName, cropCode, varietyDays, sensitive.getName(),
                sensitive.getMaxSalinity(), seasons, candidates, sow, avoid);
    }

    /** Các đoạn ngày gieo liền nhau thoả điều kiện; ngày gieo chưa đủ số năm tính cắt đoạn */
    private static List<List<Candidate>> runs(List<Candidate> candidates, Predicate<Candidate> keep) {
        List<List<Candidate>> runs = new ArrayList<>();
        List<Candidate> current = new ArrayList<>();
        for (Candidate c : candidates) {
            if (c.yearsEvaluated() >= MIN_YEARS && keep.test(c)) {
                current.add(c);
            } else if (!current.isEmpty()) {
                runs.add(current);
                current = new ArrayList<>();
            }
        }
        if (!current.isEmpty()) runs.add(current);
        return runs;
    }

    /** Số liệu của ngày gieo xấu nhất trong đoạn */
    private static Window window(List<Candidate> run) {
        Candidate worst = run.stream().max(Comparator.comparingDouble(SowingCalendar::share)
                .thenComparingInt(SowingCalendar::loss)).orElseThrow();
        return new Window(run.get(0).sowOn(), run.get(run.size() - 1).sowOn(), worst.yearsExceeded(),
                worst.yearsEvaluated(), worst.medianLossPercent());
    }

    private static double share(Candidate c) {
        return (double) c.yearsExceeded() / c.yearsEvaluated();
    }

    private static int loss(Candidate c) {
        return c.medianLossPercent() == null ? 0 : c.medianLossPercent();
    }

    /** Giai đoạn có hệ số nhạy mặn cao nhất trong số giai đoạn thực sự có ngày (lúa: làm đòng – trổ; mạ dài 0 ngày) */
    static CropStage sensitiveStage(List<CropStage> stages, LocalDate sow, int varietyDays) {
        CropStage best = null;
        for (int d = 0; d < varietyDays; d++) {
            CropStage stage = stageOn(stages, sow, varietyDays, sow.plusDays(d));
            if (stage != null && (best == null || stage.getSaltSensitivity() >= best.getSaltSensitivity())) {
                best = stage;
            }
        }
        return best;
    }

    /** Ngày đầu và ngày cuối của giai đoạn, tính từ ngày gieo (ngày gieo = 0) */
    private static int[] stageWindow(List<CropStage> stages, CropStage stage, LocalDate sow, int varietyDays) {
        int first = -1;
        int last = -1;
        for (int d = 0; d < varietyDays; d++) {
            if (stageOn(stages, sow, varietyDays, sow.plusDays(d)) == stage) {
                if (first < 0) first = d;
                last = d;
            }
        }
        return new int[]{first, last};
    }

    private static CropStage stageOn(List<CropStage> stages, LocalDate sow, int varietyDays, LocalDate day) {
        CurrentStage current = CropStages.current(stages, sow, varietyDays, day);
        return current == null ? null : current.stage();
    }

    private static List<MonthDay> candidates() {
        List<MonthDay> list = new ArrayList<>();
        for (LocalDate d = LocalDate.of(2001, 9, 1); !d.isAfter(LocalDate.of(2002, 2, 28)); d = d.plusDays(STEP_DAYS)) {
            list.add(MonthDay.from(d));
        }
        return List.copyOf(list);
    }
}
