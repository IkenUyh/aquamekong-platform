package com.aquamekong.service.field;

import com.aquamekong.config.FertilizerProperties;
import com.aquamekong.dto.field.FieldDtos.Exposure;
import com.aquamekong.dto.field.FieldDtos.PlanAction;
import com.aquamekong.dto.field.FieldDtos.WaterPlan;
import com.aquamekong.entity.crop.Crop;
import com.aquamekong.entity.crop.CropStageNutrient;
import com.aquamekong.entity.crop.Fertilizer;
import com.aquamekong.entity.field.FieldFertilizerPrice;
import com.aquamekong.entity.field.FieldFertilizerSchedule;
import com.aquamekong.entity.field.FieldProfile;
import com.aquamekong.repository.crop.CropStageNutrientRepository;
import com.aquamekong.repository.crop.FertilizerRepository;
import com.aquamekong.repository.field.FieldFertilizerPriceRepository;
import com.aquamekong.repository.field.FieldFertilizerScheduleRepository;
import com.aquamekong.service.crop.CropStages;
import com.aquamekong.service.crop.CropStages.CurrentStage;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Nguồn việc cần làm về phân bón ({@code source = "FERTILIZER"}) gắn vào {@link FieldPlanService}.
 * Ruộng chưa lưu ({@link QuickPlanService}), ruộng không phải cây trồng hoặc chưa nhập lịch bón thì trả rỗng.
 */
@Component
@RequiredArgsConstructor
public class FertilizerPlanContributor implements PlanContributor {

    private final FieldFertilizerScheduleRepository scheduleRepository;
    private final FertilizerRepository fertilizerRepository;
    private final FieldFertilizerPriceRepository priceRepository;
    private final CropStageNutrientRepository stageNutrientRepository;
    private final SalinityExposureService exposureService;
    private final FertilizerProperties properties;

    @Override
    public List<PlanAction> actions(FieldProfile field, WaterPlan plan, LocalDate today) {
        if (field.getId() == null || field.getCrop().getCategory() != Crop.Category.CROP) {
            return List.of();
        }
        List<FieldFertilizerSchedule> schedules = scheduleRepository.findByFieldIdOrderByPlannedOnAscIdAsc(field.getId());
        if (schedules.isEmpty()) {
            return List.of();
        }
        Map<String, Fertilizer> catalog = fertilizerRepository.findAllByOrderBySortOrderAsc().stream()
                .collect(Collectors.toMap(Fertilizer::getCode, Function.identity()));
        Map<String, Double> customPrices = priceRepository.findByFieldId(field.getId()).stream()
                .collect(Collectors.toMap(p -> p.getFertilizer().getCode(), FieldFertilizerPrice::getPriceVndKg));
        CurrentStage stage = CropStages.current(
                field.getCrop().getStages(), field.getPlantedOn(), field.getVarietyDays(), today);
        CropStageNutrient stageNutrient = stage == null || stage.stage().getId() == null
                ? null : stageNutrientRepository.findByCropStageId(stage.stage().getId()).orElse(null);
        Exposure exposure = exposureService.exposure(field, today).orElse(null);

        return FertilizerPlan.evaluate(
                field, plan, exposure, schedules, catalog, customPrices, stageNutrient, properties, today).actions();
    }
}
