package com.aquamekong.service.field;

import com.aquamekong.config.FertilizerProperties;
import com.aquamekong.dto.field.FertilizerDtos.CostSummaryDto;
import com.aquamekong.dto.field.FertilizerDtos.FieldFertilizerPlanDto;
import com.aquamekong.dto.field.FertilizerDtos.PriceUsedDto;
import com.aquamekong.dto.field.FertilizerDtos.ScheduleItemDto;
import com.aquamekong.dto.field.FertilizerDtos.StageNutrientDto;
import com.aquamekong.dto.field.FertilizerDtos.SupplementDto;
import com.aquamekong.dto.field.FieldDtos;
import com.aquamekong.dto.field.FieldDtos.Exposure;
import com.aquamekong.dto.field.FieldDtos.PlanAction;
import com.aquamekong.dto.field.FieldDtos.WaterDay;
import com.aquamekong.entity.crop.CropStage;
import com.aquamekong.entity.crop.CropStageNutrient;
import com.aquamekong.entity.crop.Fertilizer;
import com.aquamekong.entity.field.FieldFertilizerSchedule;
import com.aquamekong.entity.field.FieldProfile;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Lớp tính toán thuần (không phụ thuộc Spring/DB) điều chỉnh lịch bón phân người dùng đã nhập theo dự báo độ mặn
 * 7 ngày ({@link WaterPlan}) và mức mặn tích luỹ mùa vụ ({@link Exposure}).
 * <p>
 * App không tự kê liều từ đầu vì liều bón phụ thuộc đất mà app không đo. Ruộng chưa nhập lịch thì không sinh việc
 * bón phân nào.
 */
public final class FertilizerPlan {

    public static final String SOURCE = "FERTILIZER";
    public static final String FERT_DELAY = "FERT_DELAY";
    public static final String FERT_SWAP = "FERT_SWAP";
    public static final String FERT_SPLIT_N = "FERT_SPLIT_N";
    public static final String FERT_SUPPLEMENT = "FERT_SUPPLEMENT";

    public static final String CODE_KCL = "kcl";
    public static final String CODE_K2SO4 = "k2so4";
    private static final Set<String> CALCIUM_AMENDMENTS = Set.of("thach_cao", "voi", "canxi_nitrat");
    private static final Set<String> ORGANIC_AMENDMENTS = Set.of("huu_co", "humic");

    public static final String DISCLAIMER =
            "Đây là gợi ý điều chỉnh dựa trên mặn nước sông, không thay cho phân tích đất.";

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd/MM");
    private static final Locale VI = Locale.forLanguageTag("vi-VN");

    private FertilizerPlan() {
    }

    /** Kết quả tính toán gồm cả DTO chi tiết cho thẻ ruộng và danh sách việc cần làm cho {@link ActionPlan}. */
    public record Result(FieldFertilizerPlanDto dto, List<PlanAction> actions) {
    }

    private record DelayTarget(LocalDate date, LocalDate firstSafe, boolean tentative) {
    }

    public static Result evaluate(
            FieldProfile field,
            FieldDtos.WaterPlan waterPlan,
            Exposure exposure,
            List<FieldFertilizerSchedule> schedules,
            Map<String, Fertilizer> catalog,
            Map<String, Double> customPrices,
            CropStageNutrient stageNutrient,
            FertilizerProperties props,
            LocalDate today) {
        StageNutrientDto stageNutrientDto = toStageNutrientDto(stageNutrient);
        Map<String, Double> cleanCustomPrices = customPrices == null ? Map.of() : Map.copyOf(customPrices);

        if (schedules == null || schedules.isEmpty()) {
            FieldFertilizerPlanDto emptyDto = new FieldFertilizerPlanDto(
                    List.of(), List.of(), null, cleanCustomPrices, stageNutrientDto, DISCLAIMER);
            return new Result(emptyDto, List.of());
        }

        List<WaterDay> waterDays = waterPlan == null || waterPlan.days() == null ? List.of() : waterPlan.days();
        Map<LocalDate, WaterDay> dayByDate = new HashMap<>();
        for (WaterDay wd : waterDays) {
            dayByDate.put(wd.date(), wd);
        }

        boolean anyUnsafeWeek = waterDays.stream().anyMatch(FertilizerPlan::isUnsafe);
        double peakWeekSalinity = peakSalinity(waterDays);
        Double areaHa = field.getAreaHa();
        double cumulative = exposure == null ? 0.0 : exposure.cumulative();

        List<FieldFertilizerSchedule> sorted = schedules.stream()
                .sorted(Comparator.comparing(FieldFertilizerSchedule::getPlannedOn)
                        .thenComparing(s -> s.getId() == null ? 0L : s.getId()))
                .toList();

        List<ScheduleItemDto> itemDtos = new ArrayList<>();
        List<PlanAction> actions = new ArrayList<>();

        long origSum = 0;
        long adjSum = 0;
        int pricedCount = 0;
        boolean incomplete = false;
        Map<String, PriceUsedDto> pricesUsed = new LinkedHashMap<>();

        for (FieldFertilizerSchedule s : sorted) {
            Fertilizer fert = s.getFertilizer();
            LocalDate plannedOn = s.getPlannedOn();
            double amountKg = s.getAmountKg();
            Double amountKgPerHa = areaHa == null ? null : round1(amountKg / areaHa);
            boolean past = plannedOn.isBefore(today);
            WaterDay wd = dayByDate.get(plannedOn);
            boolean inWindow = wd != null;

            boolean delayed = false;
            LocalDate delayedTo = null;
            String delayReason = null;
            boolean swapped = false;
            Fertilizer adjustedFert = fert;
            double adjustedKg = amountKg;
            Integer splitParts = null;
            Integer splitGapDays = null;

            if (inWindow) {
                // 1. Hoãn bón nếu ngày bón rơi vào ngày mặn (EXCEED hoặc RISK) với phân chính
                if (fert.getRole() == Fertilizer.Role.PRIMARY && isUnsafe(wd)) {
                    delayed = true;
                    DelayTarget target = findSafeDelayTarget(waterDays, plannedOn, Math.max(0, props.getFlushDaysAfterSalinity()));
                    if (target != null) {
                        delayedTo = target.date();
                        String note = target.tentative() ? ", dự kiến theo cuối dự báo" : "";
                        delayReason = "Nước sông " + statusText(wd) + " ngày " + day(plannedOn)
                                + "; chờ nước ngọt rửa mặn từ " + day(target.firstSafe()) + note;
                        actions.add(new PlanAction(
                                FERT_DELAY,
                                ActionPlan.HIGH,
                                plannedOn,
                                delayedTo,
                                null,
                                "Hoãn bón " + fert.getName() + " ngày " + day(plannedOn) + " tới " + day(delayedTo)
                                        + " (chờ nước ngọt rửa mặn từ " + day(target.firstSafe()) + ")",
                                SOURCE));
                    } else {
                        delayReason = "Nước sông " + statusText(wd) + " ngày " + day(plannedOn)
                                + "; chưa thấy ngày nước ngọt trong 7 ngày tới";
                        actions.add(new PlanAction(
                                FERT_DELAY,
                                ActionPlan.HIGH,
                                plannedOn,
                                plannedOn,
                                null,
                                "Hoãn bón " + fert.getName() + " ngày " + day(plannedOn)
                                        + ": chưa thấy ngày nước ngọt trong 7 ngày tới, chờ qua đợt mặn và rửa mặn rồi mới bón",
                                SOURCE));
                    }
                }

                // 2. Đổi KCl sang K2SO4 khi mặn cao hoặc cây nhạy clo khi có mặn, giữ nguyên K2O
                if (fert.isHasChloride() && shouldSwapChloride(wd, peakWeekSalinity, cumulative, stageNutrient, props)) {
                    Fertilizer k2so4 = catalog.get(CODE_K2SO4);
                    if (k2so4 != null && fert.getK2oPct() != null && fert.getK2oPct() > 0
                            && k2so4.getK2oPct() != null && k2so4.getK2oPct() > 0) {
                        swapped = true;
                        adjustedFert = k2so4;
                        adjustedKg = round1(amountKg * (fert.getK2oPct() / k2so4.getK2oPct()));
                        Double adjPerHa = areaHa == null ? null : round1(adjustedKg / areaHa);
                        String areaNote = areaHa == null || adjPerHa == null ? ""
                                : " (" + num(adjPerHa) + " kg/ha cho " + num(areaHa) + " ha)";
                        actions.add(new PlanAction(
                                FERT_SWAP,
                                ActionPlan.MEDIUM,
                                plannedOn,
                                plannedOn,
                                null,
                                "Đổi " + num(amountKg) + " kg " + fert.getName() + " sang khoảng " + num(adjustedKg)
                                        + " kg " + k2so4.getName() + areaNote + " để giảm muối và tránh clo, giữ nguyên K₂O",
                                SOURCE));
                    }
                }

                // 3. Chia nhỏ liều đạm khi có ngày mặn trong tuần hoặc mặn tích luỹ vượt ngưỡng
                if (fert.getRole() == Fertilizer.Role.PRIMARY && fert.getNPct() != null && fert.getNPct() > 0
                        && (anyUnsafeWeek || cumulative >= props.getSplitNCumulativeThreshold())) {
                    int parts = Math.max(2, props.getSplitNParts());
                    int gapDays = Math.max(1, props.getSplitNGapDays());
                    splitParts = parts;
                    splitGapDays = gapDays;
                    double eachKg = round1(adjustedKg / parts);
                    actions.add(new PlanAction(
                            FERT_SPLIT_N,
                            ActionPlan.MEDIUM,
                            plannedOn,
                            plannedOn,
                            null,
                            "Chia nhỏ " + num(adjustedKg) + " kg " + adjustedFert.getName() + " thành " + parts
                                    + " lần (mỗi lần " + num(eachKg) + " kg, cách nhau khoảng " + gapDays
                                    + " ngày) để giảm sốc mặn cho rễ",
                            SOURCE));
                }
            }

            Double adjKgPerHa = areaHa == null ? null : round1(adjustedKg / areaHa);
            Long origCost = null;
            Long adjCost = null;
            Long costDelta = null;

            if (inWindow) {
                PriceUsedDto origPrice = resolvePrice(fert, cleanCustomPrices);
                PriceUsedDto adjPrice = resolvePrice(adjustedFert, cleanCustomPrices);
                if (origPrice != null) pricesUsed.putIfAbsent(fert.getCode(), origPrice);
                if (adjPrice != null) pricesUsed.putIfAbsent(adjustedFert.getCode(), adjPrice);

                if (origPrice != null && adjPrice != null) {
                    origCost = roundThousand(amountKg * origPrice.priceVndKg());
                    adjCost = roundThousand(adjustedKg * adjPrice.priceVndKg());
                    costDelta = adjCost - origCost;
                    origSum += origCost;
                    adjSum += adjCost;
                    pricedCount++;
                } else {
                    incomplete = true;
                }
            }

            itemDtos.add(new ScheduleItemDto(
                    s.getId(),
                    plannedOn,
                    fert.getCode(),
                    fert.getName(),
                    fert.getRole().name(),
                    round1(amountKg),
                    amountKgPerHa,
                    inWindow,
                    past,
                    delayed,
                    delayedTo,
                    delayReason,
                    swapped,
                    adjustedFert.getCode(),
                    adjustedFert.getName(),
                    round1(adjustedKg),
                    adjKgPerHa,
                    splitParts,
                    splitGapDays,
                    origCost,
                    adjCost,
                    costDelta));
        }

        // 4. Bổ sung theo mức mặn tích luỹ mùa vụ (chỉ khi ruộng đã có lịch bón)
        List<SupplementDto> supplements = new ArrayList<>();
        if (exposure != null) {
            boolean hasCalciumInSchedule = sorted.stream()
                    .filter(s -> !s.getPlannedOn().isBefore(today))
                    .anyMatch(s -> CALCIUM_AMENDMENTS.contains(s.getFertilizer().getCode()));
            boolean hasOrganicInSchedule = sorted.stream()
                    .filter(s -> !s.getPlannedOn().isBefore(today))
                    .anyMatch(s -> ORGANIC_AMENDMENTS.contains(s.getFertilizer().getCode()));

            if (cumulative >= props.getGypsumCumulativeThreshold() && !hasCalciumInSchedule) {
                String doseHint;
                if (areaHa != null) {
                    long minTotal = Math.round(props.getGypsumMinKgHa() * areaHa);
                    long maxTotal = Math.round(props.getGypsumMaxKgHa() * areaHa);
                    doseHint = " (tham khảo " + intNum(props.getGypsumMinKgHa()) + "–"
                            + intNum(props.getGypsumMaxKgHa()) + " kg/ha, khoảng " + intNum(minTotal) + "–"
                            + intNum(maxTotal) + " kg cho " + num(areaHa) + " ha)";
                } else {
                    doseHint = " (tham khảo " + intNum(props.getGypsumMinKgHa()) + "–"
                            + intNum(props.getGypsumMaxKgHa()) + " kg/ha)";
                }
                String msg = "Mặn tích luỹ mùa này đạt " + num(cumulative)
                        + "‰·ngày: cân nhắc bổ sung thạch cao nông nghiệp" + doseHint
                        + " hoặc canxi rồi rửa mặn bằng nước ngọt";
                supplements.add(new SupplementDto(FERT_SUPPLEMENT, ActionPlan.MEDIUM, msg));
                actions.add(new PlanAction(FERT_SUPPLEMENT, ActionPlan.MEDIUM, today, today, null, msg, SOURCE));
            }

            if (cumulative >= props.getOrganicCumulativeThreshold() && !hasOrganicInSchedule) {
                String msg = "Mặn tích luỹ mùa này đạt " + num(cumulative)
                        + "‰·ngày: nên tăng phân hữu cơ hoai mục hoặc tưới humic để phục hồi rễ và cải tạo đất";
                supplements.add(new SupplementDto(FERT_SUPPLEMENT, ActionPlan.LOW, msg));
                actions.add(new PlanAction(FERT_SUPPLEMENT, ActionPlan.LOW, today, today, null, msg, SOURCE));
            }
        }

        CostSummaryDto costSummary = null;
        if (pricedCount > 0 || incomplete) {
            Long totalOrig = pricedCount > 0 ? origSum : null;
            Long totalAdj = pricedCount > 0 ? adjSum : null;
            Long totalDelta = (totalOrig != null && totalAdj != null) ? (totalAdj - totalOrig) : null;
            costSummary = new CostSummaryDto(totalOrig, totalAdj, totalDelta, incomplete,
                    List.copyOf(pricesUsed.values()));
        }

        FieldFertilizerPlanDto dto = new FieldFertilizerPlanDto(
                itemDtos, supplements, costSummary, cleanCustomPrices, stageNutrientDto, DISCLAIMER);
        return new Result(dto, actions);
    }

    /**
     * Tìm ngày bón lại sau đợt mặn: tìm ngày đầu tiên SAFE sau {@code plannedOn} làm ngày rửa mặn,
     * cộng {@code flushDays} ngày. Nếu chuỗi SAFE bị ngắt bởi ngày mặn khác trước khi đủ ngày rửa mặn thì tìm đợt sau.
     */
    private static DelayTarget findSafeDelayTarget(List<WaterDay> days, LocalDate plannedOn, int flushDays) {
        for (int i = 0; i < days.size(); i++) {
            WaterDay d = days.get(i);
            if (!d.date().isAfter(plannedOn) || !WaterPlan.SAFE.equals(d.status())) continue;

            LocalDate firstSafe = d.date();
            LocalDate targetDate = firstSafe.plusDays(flushDays);
            boolean interrupted = false;
            boolean reachedTargetInWindow = false;
            for (int j = i; j < days.size(); j++) {
                WaterDay dj = days.get(j);
                if (dj.date().isAfter(targetDate)) break;
                if (!WaterPlan.SAFE.equals(dj.status())) {
                    interrupted = true;
                    break;
                }
                if (dj.date().equals(targetDate)) {
                    reachedTargetInWindow = true;
                }
            }
            if (!interrupted) {
                return new DelayTarget(targetDate, firstSafe, !reachedTargetInWindow);
            }
        }
        return null;
    }

    private static boolean shouldSwapChloride(
            WaterDay day,
            double peakWeekSalinity,
            double cumulative,
            CropStageNutrient stageNutrient,
            FertilizerProperties props) {
        if (isUnsafe(day)) return true;
        double threshold = day.threshold() != null
                ? Math.min(day.threshold(), props.getSwapKclSalinityPpt())
                : props.getSwapKclSalinityPpt();
        if (stageNutrient != null && stageNutrient.isChlorideSensitive() && peakWeekSalinity > 0 && peakWeekSalinity >= threshold) {
            return true;
        }
        return peakWeekSalinity >= threshold || cumulative >= props.getGypsumCumulativeThreshold();
    }

    private static double peakSalinity(List<WaterDay> days) {
        double peak = 0.0;
        for (WaterDay d : days) {
            if (d.salinity() != null) peak = Math.max(peak, d.salinity());
            if (d.riskSalinity() != null) peak = Math.max(peak, d.riskSalinity());
        }
        return peak;
    }

    private static PriceUsedDto resolvePrice(Fertilizer fert, Map<String, Double> customPrices) {
        Double custom = customPrices.get(fert.getCode());
        if (custom != null) {
            return new PriceUsedDto(fert.getCode(), fert.getName(), custom, false, null, "Giá người dùng nhập cho ruộng");
        }
        if (fert.getDefaultPriceVndKg() != null) {
            return new PriceUsedDto(fert.getCode(), fert.getName(), fert.getDefaultPriceVndKg(), true,
                    fert.getPriceAsOf(), fert.getPriceSource());
        }
        return null;
    }

    private static StageNutrientDto toStageNutrientDto(CropStageNutrient n) {
        if (n == null) return null;
        CropStage stage = n.getCropStage();
        return new StageNutrientDto(
                stage == null ? null : stage.getCode(),
                stage == null ? null : stage.getName(),
                n.getNMinKgHa(),
                n.getNMaxKgHa(),
                n.getP2o5MinKgHa(),
                n.getP2o5MaxKgHa(),
                n.getK2oMinKgHa(),
                n.getK2oMaxKgHa(),
                n.getNSharePct(),
                n.getP2o5SharePct(),
                n.getK2oSharePct(),
                n.isChlorideSensitive(),
                n.getSource(),
                n.getChlorideSource(),
                n.getNote());
    }

    private static boolean isUnsafe(WaterDay d) {
        return d != null && (WaterPlan.EXCEED.equals(d.status()) || WaterPlan.RISK.equals(d.status()));
    }

    private static String statusText(WaterDay d) {
        return WaterPlan.EXCEED.equals(d.status()) ? "vượt ngưỡng mặn" : "có nguy cơ vượt ngưỡng";
    }

    private static String day(LocalDate date) {
        return DAY.format(date);
    }

    private static String num(double value) {
        return new DecimalFormat("#,##0.##", DecimalFormatSymbols.getInstance(VI)).format(value);
    }

    private static String intNum(double value) {
        return new DecimalFormat("#,##0", DecimalFormatSymbols.getInstance(VI)).format(Math.round(value));
    }

    private static double round1(double value) {
        return Math.round(value * 10.0) / 10.0;
    }

    private static long roundThousand(double vnd) {
        return Math.round(vnd / 1000.0) * 1000L;
    }
}
