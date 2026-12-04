package com.aquamekong.dto.field;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/** DTO cho bảng phân bón theo hoạt chất, lịch bón của ruộng và tính toán điều chỉnh theo độ mặn (V22). */
public final class FertilizerDtos {

    private FertilizerDtos() {
    }

    public record FertilizerDto(
            String code,
            String name,
            String role,
            Double nPct,
            Double p2o5Pct,
            Double k2oPct,
            Double caPct,
            String nutrientSource,
            boolean hasChloride,
            Double saltIndex,
            String saltIndexSource,
            Double defaultPriceVndKg,
            String priceSource,
            LocalDate priceAsOf,
            String note) {
    }

    public record ScheduleRequest(
            @NotNull LocalDate plannedOn,
            @NotBlank @Size(max = 30) String fertilizerCode,
            @NotNull @DecimalMin(value = "0", inclusive = false) @DecimalMax("100000") Double amountKg) {
    }

    public record PriceOverrideRequest(
            @NotNull @DecimalMin(value = "0", inclusive = false) @DecimalMax("10000000") Double priceVndKg) {
    }

    public record ScheduleItemDto(
            Long id,
            LocalDate plannedOn,
            String fertilizerCode,
            String fertilizerName,
            String role,
            Double amountKg,
            Double amountKgPerHa,
            boolean inWindow,
            boolean past,
            boolean delayed,
            LocalDate delayedTo,
            String delayReason,
            boolean swapped,
            String adjustedFertilizerCode,
            String adjustedFertilizerName,
            Double adjustedAmountKg,
            Double adjustedAmountKgPerHa,
            Integer splitParts,
            Integer splitGapDays,
            Long originalCostVnd,
            Long adjustedCostVnd,
            Long costDeltaVnd) {
    }

    public record SupplementDto(String kind, String priority, String message) {
    }

    public record PriceUsedDto(
            String fertilizerCode,
            String fertilizerName,
            Double priceVndKg,
            boolean isDefault,
            LocalDate priceAsOf,
            String priceSource) {
    }

    public record CostSummaryDto(
            Long originalTotalVnd,
            Long adjustedTotalVnd,
            Long deltaVnd,
            boolean incomplete,
            List<PriceUsedDto> pricesUsed) {
    }

    public record StageNutrientDto(
            String stageCode,
            String stageName,
            Double nMinKgHa,
            Double nMaxKgHa,
            Double p2o5MinKgHa,
            Double p2o5MaxKgHa,
            Double k2oMinKgHa,
            Double k2oMaxKgHa,
            Double nSharePct,
            Double p2o5SharePct,
            Double k2oSharePct,
            boolean chlorideSensitive,
            String source,
            String chlorideSource,
            String note) {
    }

    public record FieldFertilizerPlanDto(
            List<ScheduleItemDto> items,
            List<SupplementDto> supplements,
            CostSummaryDto costSummary,
            Map<String, Double> customPrices,
            StageNutrientDto stageNutrient,
            String disclaimer) {
    }
}
