package com.aquamekong.service.field;

import com.aquamekong.config.FertilizerProperties;
import com.aquamekong.dto.field.FertilizerDtos.FertilizerDto;
import com.aquamekong.dto.field.FertilizerDtos.FieldFertilizerPlanDto;
import com.aquamekong.dto.field.FertilizerDtos.PriceOverrideRequest;
import com.aquamekong.dto.field.FertilizerDtos.ScheduleItemDto;
import com.aquamekong.dto.field.FertilizerDtos.ScheduleRequest;
import com.aquamekong.dto.field.FieldDtos.Exposure;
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
import com.aquamekong.repository.field.FieldProfileRepository;
import com.aquamekong.service.crop.CropStages;
import com.aquamekong.service.crop.CropStages.CurrentStage;
import com.aquamekong.service.watch.StationWatchService;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Service mỏng quản lý danh mục phân bón, lịch bón của từng ruộng, giá phân tuỳ chỉnh và gọi {@link FertilizerPlan}. */
@Service
@RequiredArgsConstructor
public class FieldFertilizerService {

    static final int MAX_SCHEDULES_PER_FIELD = 50;
    private static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    private final FieldProfileRepository fieldRepository;
    private final FertilizerRepository fertilizerRepository;
    private final CropStageNutrientRepository stageNutrientRepository;
    private final FieldFertilizerScheduleRepository scheduleRepository;
    private final FieldFertilizerPriceRepository priceRepository;
    private final WaterPlanService waterPlanService;
    private final SalinityExposureService exposureService;
    private final StationWatchService watchService;
    private final FertilizerProperties properties;

    @Transactional(readOnly = true)
    public List<FertilizerDto> listCatalog() {
        return fertilizerRepository.findAllByOrderBySortOrderAsc().stream()
                .map(FieldFertilizerService::toDto)
                .toList();
    }

    /** Rỗng (204) khi không phải cây trồng (nuôi thuỷ sản hoặc nước sinh hoạt). */
    @Transactional(readOnly = true)
    public Optional<FieldFertilizerPlanDto> plan(Long fieldId) {
        FieldProfile field = fieldRepository.findById(fieldId)
                .orElseThrow(() -> new EntityNotFoundException("Không tìm thấy ruộng: " + fieldId));
        if (field.getCrop().getCategory() != Crop.Category.CROP) {
            return Optional.empty();
        }
        Instant now = Instant.now();
        LocalDate today = now.atZone(ZONE).toLocalDate();

        WaterPlan waterPlan = waterPlanService.plan(field, now).orElse(null);
        Exposure exposure = exposureService.exposure(field, today).orElse(null);
        List<FieldFertilizerSchedule> schedules = scheduleRepository.findByFieldIdOrderByPlannedOnAscIdAsc(fieldId);
        Map<String, Fertilizer> catalog = catalogMap();
        Map<String, Double> customPrices = customPricesMap(fieldId);
        CropStageNutrient stageNutrient = currentStageNutrient(field, today);

        return Optional.of(FertilizerPlan.evaluate(
                field, waterPlan, exposure, schedules, catalog, customPrices, stageNutrient, properties, today).dto());
    }

    @Transactional
    public ScheduleItemDto addSchedule(Long fieldId, ScheduleRequest request) {
        FieldProfile field = cropField(fieldId);
        if (scheduleRepository.countByFieldId(fieldId) >= MAX_SCHEDULES_PER_FIELD) {
            throw new IllegalArgumentException("Mỗi ruộng lưu tối đa " + MAX_SCHEDULES_PER_FIELD + " đợt bón");
        }
        Fertilizer fertilizer = fertilizer(request.fertilizerCode());
        FieldFertilizerSchedule saved = scheduleRepository.save(FieldFertilizerSchedule.builder()
                .field(field)
                .fertilizer(fertilizer)
                .plannedOn(request.plannedOn())
                .amountKg(request.amountKg())
                .build());
        watchService.clearPlanDigest(fieldId);
        return itemFromPlan(fieldId, saved.getId());
    }

    @Transactional
    public ScheduleItemDto updateSchedule(Long fieldId, Long scheduleId, ScheduleRequest request) {
        cropField(fieldId);
        FieldFertilizerSchedule schedule = scheduleRepository.findByIdAndFieldId(scheduleId, fieldId)
                .orElseThrow(() -> new EntityNotFoundException("Không tìm thấy đợt bón: " + scheduleId));
        Fertilizer fertilizer = fertilizer(request.fertilizerCode());
        schedule.setPlannedOn(request.plannedOn());
        schedule.setFertilizer(fertilizer);
        schedule.setAmountKg(request.amountKg());
        scheduleRepository.save(schedule);
        watchService.clearPlanDigest(fieldId);
        return itemFromPlan(fieldId, scheduleId);
    }

    @Transactional
    public void deleteSchedule(Long fieldId, Long scheduleId) {
        cropField(fieldId);
        FieldFertilizerSchedule schedule = scheduleRepository.findByIdAndFieldId(scheduleId, fieldId)
                .orElseThrow(() -> new EntityNotFoundException("Không tìm thấy đợt bón: " + scheduleId));
        scheduleRepository.delete(schedule);
        watchService.clearPlanDigest(fieldId);
    }

    @Transactional
    public void setPrice(Long fieldId, String fertilizerCode, PriceOverrideRequest request) {
        FieldProfile field = cropField(fieldId);
        Fertilizer fertilizer = fertilizer(fertilizerCode);
        FieldFertilizerPrice price = priceRepository.findByFieldIdAndFertilizerCode(fieldId, fertilizer.getCode())
                .orElseGet(() -> FieldFertilizerPrice.builder().field(field).fertilizer(fertilizer).build());
        price.setPriceVndKg(request.priceVndKg());
        priceRepository.save(price);
    }

    @Transactional
    public void resetPrice(Long fieldId, String fertilizerCode) {
        cropField(fieldId);
        String code = fertilizerCode == null ? "" : fertilizerCode.trim();
        priceRepository.findByFieldIdAndFertilizerCode(fieldId, code).ifPresent(priceRepository::delete);
    }

    private ScheduleItemDto itemFromPlan(Long fieldId, Long scheduleId) {
        return plan(fieldId).stream()
                .flatMap(p -> p.items().stream())
                .filter(item -> scheduleId.equals(item.id()))
                .findFirst()
                .orElseThrow(() -> new EntityNotFoundException("Không tìm thấy đợt bón: " + scheduleId));
    }

    private FieldProfile cropField(Long fieldId) {
        FieldProfile field = fieldRepository.findById(fieldId)
                .orElseThrow(() -> new EntityNotFoundException("Không tìm thấy ruộng: " + fieldId));
        if (field.getCrop().getCategory() != Crop.Category.CROP) {
            throw new IllegalArgumentException("Chỉ nhập lịch bón phân cho ruộng cây trồng");
        }
        return field;
    }

    private Fertilizer fertilizer(String code) {
        String trimmed = code == null ? "" : code.trim();
        return fertilizerRepository.findByCode(trimmed)
                .orElseThrow(() -> new IllegalArgumentException("Không có loại phân: " + code));
    }

    private Map<String, Fertilizer> catalogMap() {
        return fertilizerRepository.findAllByOrderBySortOrderAsc().stream()
                .collect(Collectors.toMap(Fertilizer::getCode, Function.identity()));
    }

    private Map<String, Double> customPricesMap(Long fieldId) {
        return priceRepository.findByFieldId(fieldId).stream()
                .collect(Collectors.toMap(p -> p.getFertilizer().getCode(), FieldFertilizerPrice::getPriceVndKg));
    }

    private CropStageNutrient currentStageNutrient(FieldProfile field, LocalDate today) {
        CurrentStage stage = CropStages.current(
                field.getCrop().getStages(), field.getPlantedOn(), field.getVarietyDays(), today);
        if (stage == null || stage.stage().getId() == null) return null;
        return stageNutrientRepository.findByCropStageId(stage.stage().getId()).orElse(null);
    }

    static FertilizerDto toDto(Fertilizer f) {
        return new FertilizerDto(
                f.getCode(),
                f.getName(),
                f.getRole().name(),
                f.getNPct(),
                f.getP2o5Pct(),
                f.getK2oPct(),
                f.getCaPct(),
                f.getNutrientSource(),
                f.isHasChloride(),
                f.getSaltIndex(),
                f.getSaltIndexSource(),
                f.getDefaultPriceVndKg(),
                f.getPriceSource(),
                f.getPriceAsOf(),
                f.getNote());
    }
}
