package com.aquamekong.service.field;

import com.aquamekong.config.FertilizerProperties;
import com.aquamekong.dto.field.FertilizerDtos.FieldFertilizerPlanDto;
import com.aquamekong.dto.field.FertilizerDtos.ScheduleItemDto;
import com.aquamekong.dto.field.FieldDtos.Exposure;
import com.aquamekong.dto.field.FieldDtos.PlanAction;
import com.aquamekong.dto.field.FieldDtos.WaterDay;
import com.aquamekong.dto.field.FieldDtos.WaterPlan;
import com.aquamekong.entity.crop.Crop;
import com.aquamekong.entity.crop.CropStage;
import com.aquamekong.entity.crop.CropStageNutrient;
import com.aquamekong.entity.crop.Fertilizer;
import com.aquamekong.entity.field.FieldFertilizerSchedule;
import com.aquamekong.entity.field.FieldProfile;
import com.aquamekong.service.field.FertilizerPlan.Result;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class FertilizerPlanTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 11, 14);
    private static final FertilizerProperties PROPS = FertilizerProperties.defaults();

    private static Fertilizer ure() {
        return Fertilizer.builder().id(1L).code("ure").name("Urê").role(Fertilizer.Role.PRIMARY)
                .nPct(46.0).p2o5Pct(0.0).k2oPct(0.0).caPct(0.0).hasChloride(false).saltIndex(75.4)
                .defaultPriceVndKg(12200.0).priceAsOf(LocalDate.of(2026, 12, 4))
                .priceSource("Giá Urê tham khảo").build();
    }

    private static Fertilizer kcl() {
        return Fertilizer.builder().id(3L).code("kcl").name("KCl (Kali clorua)").role(Fertilizer.Role.PRIMARY)
                .nPct(0.0).p2o5Pct(0.0).k2oPct(60.0).caPct(0.0).hasChloride(true).saltIndex(116.3)
                .defaultPriceVndKg(10000.0).priceAsOf(LocalDate.of(2026, 12, 4))
                .priceSource("Giá KCl tham khảo").build();
    }

    private static Fertilizer k2so4() {
        return Fertilizer.builder().id(4L).code("k2so4").name("K₂SO₄ (Kali sunfat)").role(Fertilizer.Role.PRIMARY)
                .nPct(0.0).p2o5Pct(0.0).k2oPct(50.0).caPct(0.0).hasChloride(false).saltIndex(46.1)
                .defaultPriceVndKg(31600.0).priceAsOf(LocalDate.of(2026, 12, 4))
                .priceSource("Giá SOP tham khảo").build();
    }

    private static Fertilizer sa() {
        return Fertilizer.builder().id(5L).code("sa").name("SA (Sunfat đạm)").role(Fertilizer.Role.PRIMARY)
                .nPct(21.0).p2o5Pct(0.0).k2oPct(0.0).caPct(0.0).hasChloride(false).saltIndex(69.0).build();
    }

    private static Fertilizer gypsum() {
        return Fertilizer.builder().id(7L).code("thach_cao").name("Thạch cao nông nghiệp").role(Fertilizer.Role.AMENDMENT)
                .nPct(0.0).p2o5Pct(0.0).k2oPct(0.0).caPct(23.0).hasChloride(false).saltIndex(8.1).build();
    }

    private static Fertilizer organic() {
        return Fertilizer.builder().id(9L).code("huu_co").name("Phân hữu cơ").role(Fertilizer.Role.AMENDMENT)
                .hasChloride(false).build();
    }

    private static Map<String, Fertilizer> catalog() {
        return Map.of(
                "ure", ure(),
                "kcl", kcl(),
                "k2so4", k2so4(),
                "sa", sa(),
                "thach_cao", gypsum(),
                "huu_co", organic());
    }

    private static FieldProfile riceField(Double areaHa) {
        Crop rice = Crop.builder().code("lua").name("Lúa").category(Crop.Category.CROP).build();
        rice.setStages(List.of(CropStage.builder().id(10L).code("de_nhanh").name("Đẻ nhánh").stageOrder(1)
                .flexible(true).maxSalinity(4.0).build()));
        return FieldProfile.builder().id(1L).name("Ruộng A").crop(rice).areaHa(areaHa).build();
    }

    private static FieldFertilizerSchedule sched(long id, Fertilizer f, int offsetDays, double kg) {
        return FieldFertilizerSchedule.builder().id(id).fertilizer(f).plannedOn(TODAY.plusDays(offsetDays))
                .amountKg(kg).build();
    }

    private static WaterDay day(int offset, String status, double salinity, double threshold) {
        return new WaterDay(TODAY.plusDays(offset), status, salinity, null, false, threshold, null, 0.0);
    }

    private static WaterPlan saltyThenFreshPlan() {
        // 14/11 SAFE, 15-18/11 EXCEED, 19-21/11 SAFE -> rửa mặn 19/11, bón lại 20/11
        return new WaterPlan(List.of(
                day(0, com.aquamekong.service.field.WaterPlan.SAFE, 1.0, 4.0),
                day(1, com.aquamekong.service.field.WaterPlan.EXCEED, 6.0, 4.0),
                day(2, com.aquamekong.service.field.WaterPlan.EXCEED, 7.0, 4.0),
                day(3, com.aquamekong.service.field.WaterPlan.EXCEED, 6.5, 4.0),
                day(4, com.aquamekong.service.field.WaterPlan.EXCEED, 5.0, 4.0),
                day(5, com.aquamekong.service.field.WaterPlan.SAFE, 1.2, 4.0),
                day(6, com.aquamekong.service.field.WaterPlan.SAFE, 1.0, 4.0),
                day(7, com.aquamekong.service.field.WaterPlan.SAFE, 0.8, 4.0)),
                null, 0);
    }

    private static Exposure exposureWithCumulative(double cumulative) {
        return new Exposure("CROP_SEASON", TODAY.minusDays(20), TODAY.plusDays(70), TODAY,
                90, 20, 20, 5, 6.0, TODAY.minusDays(2), TODAY.minusDays(1), 1.28, "FAO",
                cumulative, 1.5, 5, null, null);
    }

    @Test
    void emptyScheduleProducesNoActionsOrSupplements() {
        Result res = FertilizerPlan.evaluate(
                riceField(1.0), saltyThenFreshPlan(), exposureWithCumulative(15.0),
                List.of(), catalog(), Map.of(), null, PROPS, TODAY);

        assertThat(res.actions()).isEmpty();
        assertThat(res.dto().items()).isEmpty();
        assertThat(res.dto().supplements()).isEmpty();
        assertThat(res.dto().costSummary()).isNull();
        assertThat(res.dto().disclaimer()).isEqualTo(FertilizerPlan.DISCLAIMER);
    }

    @Test
    void delaysFertilizerOnExceedDayUntilAfterFreshFlushAndSwapsKclWithExactRatio() {
        // Ngày 16/11 (offset +2) là EXCEED -> rửa mặn từ 19/11 (+5), bón lại 20/11 (+6)
        List<FieldFertilizerSchedule> schedules = List.of(sched(1L, kcl(), 2, 1.0));
        Result res = FertilizerPlan.evaluate(
                riceField(2.0), saltyThenFreshPlan(), exposureWithCumulative(2.0),
                schedules, catalog(), Map.of(), null, PROPS, TODAY);

        ScheduleItemDto item = res.dto().items().get(0);
        assertThat(item.delayed()).isTrue();
        assertThat(item.delayedTo()).isEqualTo(TODAY.plusDays(6)); // 20/11
        assertThat(item.swapped()).isTrue();
        assertThat(item.adjustedFertilizerCode()).isEqualTo("k2so4");
        assertThat(item.adjustedAmountKg()).isEqualTo(1.2); // 1 kg KCl (60%) -> 1,2 kg K2SO4 (50%)
        assertThat(item.adjustedAmountKgPerHa()).isEqualTo(0.6);

        assertThat(res.actions()).anySatisfy(a -> {
            assertThat(a.kind()).isEqualTo(FertilizerPlan.FERT_DELAY);
            assertThat(a.priority()).isEqualTo(ActionPlan.HIGH);
            assertThat(a.from()).isEqualTo(TODAY.plusDays(2));
            assertThat(a.until()).isEqualTo(TODAY.plusDays(6));
            assertThat(a.message()).contains("20/11");
            assertThat(a.source()).isEqualTo(FertilizerPlan.SOURCE);
        });
        assertThat(res.actions()).anySatisfy(a -> {
            assertThat(a.kind()).isEqualTo(FertilizerPlan.FERT_SWAP);
            assertThat(a.message()).contains("1,2 kg").contains("0,6 kg/ha cho 2 ha");
        });
    }

    @Test
    void delaysWithoutFreshDayInWindowKeepsUntilEqualToPlannedOn() {
        List<WaterDay> allExceed = java.util.stream.IntStream.range(0, 8)
                .mapToObj(i -> day(i, com.aquamekong.service.field.WaterPlan.EXCEED, 6.0, 4.0))
                .toList();
        Result res = FertilizerPlan.evaluate(
                riceField(1.0), new WaterPlan(allExceed, null, 0), null,
                List.of(sched(1L, ure(), 1, 50.0)), catalog(), Map.of(), null, PROPS, TODAY);

        ScheduleItemDto item = res.dto().items().get(0);
        assertThat(item.delayed()).isTrue();
        assertThat(item.delayedTo()).isNull();
        PlanAction delay = res.actions().stream().filter(a -> FertilizerPlan.FERT_DELAY.equals(a.kind())).findFirst().orElseThrow();
        assertThat(delay.from()).isEqualTo(TODAY.plusDays(1));
        assertThat(delay.until()).isEqualTo(TODAY.plusDays(1));
        assertThat(delay.message()).contains("chưa thấy ngày nước ngọt");
    }

    @Test
    void doesNotSwapKclWhenFreshAndLowExposureAndSwapsAtLowerStageThresholdForDurian() {
        List<WaterDay> lowSalinity = java.util.stream.IntStream.range(0, 8)
                .mapToObj(i -> day(i, com.aquamekong.service.field.WaterPlan.SAFE, 0.7, 4.0))
                .toList();
        // Lúa ngưỡng 4‰, nước 0,7‰ < 1‰ -> giữ nguyên KCl
        Result riceRes = FertilizerPlan.evaluate(
                riceField(1.0), new WaterPlan(lowSalinity, null, 0), exposureWithCumulative(1.0),
                List.of(sched(1L, kcl(), 2, 50.0)), catalog(), Map.of(), null, PROPS, TODAY);
        assertThat(riceRes.dto().items().get(0).swapped()).isFalse();

        // Sầu riêng ngưỡng 0,5‰ -> nước 0,7‰ là EXCEED -> đổi sang K2SO4 (60 kg)
        List<WaterDay> durianExceed = java.util.stream.IntStream.range(0, 8)
                .mapToObj(i -> day(i, com.aquamekong.service.field.WaterPlan.EXCEED, 0.7, 0.5))
                .toList();
        CropStageNutrient durianNutrient = CropStageNutrient.builder().chlorideSensitive(true).build();
        Result durianRes = FertilizerPlan.evaluate(
                riceField(1.0), new WaterPlan(durianExceed, null, 0), null,
                List.of(sched(1L, kcl(), 2, 50.0)), catalog(), Map.of(), durianNutrient, PROPS, TODAY);
        assertThat(durianRes.dto().items().get(0).swapped()).isTrue();
        assertThat(durianRes.dto().items().get(0).adjustedAmountKg()).isEqualTo(60.0);
    }

    @Test
    void splitsNitrogenAndAddsSupplementsBasedOnCumulativeExposure() {
        // Tuần nước ngọt nhưng mặn tích luỹ đạt 12‰·ngày -> chia nhỏ Urê + thêm thạch cao (300-500 kg/ha) + hữu cơ
        List<WaterDay> safeWeek = java.util.stream.IntStream.range(0, 8)
                .mapToObj(i -> day(i, com.aquamekong.service.field.WaterPlan.SAFE, 0.5, 4.0))
                .toList();
        Result res = FertilizerPlan.evaluate(
                riceField(1.5), new WaterPlan(safeWeek, null, 0), exposureWithCumulative(12.0),
                List.of(sched(1L, ure(), 2, 40.0)), catalog(), Map.of(), null, PROPS, TODAY);

        ScheduleItemDto item = res.dto().items().get(0);
        assertThat(item.delayed()).isFalse();
        assertThat(item.splitParts()).isEqualTo(2);
        assertThat(item.splitGapDays()).isEqualTo(7);

        assertThat(res.actions()).filteredOn(a -> FertilizerPlan.FERT_SPLIT_N.equals(a.kind())).singleElement()
                .satisfies(a -> assertThat(a.message()).contains("mỗi lần 20 kg").contains("7 ngày"));
        assertThat(res.actions()).filteredOn(a -> FertilizerPlan.FERT_SUPPLEMENT.equals(a.kind())).hasSize(2)
                .anySatisfy(a -> assertThat(a.message()).contains("450–750 kg cho 1,5 ha"))
                .anySatisfy(a -> assertThat(a.message()).contains("hữu cơ").contains("humic"));
    }

    @Test
    void skipsDuplicateSupplementsWhenUserAlreadyScheduledThem() {
        List<WaterDay> safeWeek = java.util.stream.IntStream.range(0, 8)
                .mapToObj(i -> day(i, com.aquamekong.service.field.WaterPlan.SAFE, 0.5, 4.0))
                .toList();
        Result res = FertilizerPlan.evaluate(
                riceField(1.0), new WaterPlan(safeWeek, null, 0), exposureWithCumulative(15.0),
                List.of(sched(1L, gypsum(), 1, 350.0), sched(2L, organic(), 2, 500.0)),
                catalog(), Map.of(), null, PROPS, TODAY);

        // Thạch cao là AMENDMENT nên không bị hoãn hay chia nhỏ; cả hai bổ sung đều đã có trong lịch nên không nhắc lại
        assertThat(res.dto().supplements()).isEmpty();
        assertThat(res.actions()).isEmpty();
    }

    @Test
    void computesCostDeltaWithDefaultAndCustomPricesAndMarksMissingPriceIncomplete() {
        // 50 kg KCl (10.000 đ = 500.000 đ) -> 60 kg K2SO4 (31.600 đ = 1.896.000 đ) => chênh +1.396.000 đ
        Result defaultCost = FertilizerPlan.evaluate(
                riceField(1.0), saltyThenFreshPlan(), null,
                List.of(sched(1L, kcl(), 2, 50.0)), catalog(), Map.of(), null, PROPS, TODAY);
        FieldFertilizerPlanDto dto = defaultCost.dto();
        assertThat(dto.costSummary().incomplete()).isFalse();
        assertThat(dto.costSummary().originalTotalVnd()).isEqualTo(500_000L);
        assertThat(dto.costSummary().adjustedTotalVnd()).isEqualTo(1_896_000L);
        assertThat(dto.costSummary().deltaVnd()).isEqualTo(1_396_000L);

        // Người dùng tự sửa giá K2SO4 thành 25.000 đ/kg -> 60 × 25.000 = 1.500.000 đ (chênh +1.000.000 đ)
        Result customCost = FertilizerPlan.evaluate(
                riceField(1.0), saltyThenFreshPlan(), null,
                List.of(sched(1L, kcl(), 2, 50.0)), catalog(), Map.of("k2so4", 25_000.0), null, PROPS, TODAY);
        assertThat(customCost.dto().costSummary().adjustedTotalVnd()).isEqualTo(1_500_000L);
        assertThat(customCost.dto().costSummary().deltaVnd()).isEqualTo(1_000_000L);

        // SA chưa có giá mặc định -> incomplete = true
        Result missingPrice = FertilizerPlan.evaluate(
                riceField(1.0), saltyThenFreshPlan(), null,
                List.of(sched(1L, sa(), 2, 30.0)), catalog(), Map.of(), null, PROPS, TODAY);
        assertThat(missingPrice.dto().costSummary().incomplete()).isTrue();
        assertThat(missingPrice.dto().costSummary().deltaVnd()).isNull();
    }
}
