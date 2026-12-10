package com.aquamekong.service.field;

import com.aquamekong.config.FertilizerProperties;
import com.aquamekong.dto.field.FertilizerDtos.PriceOverrideRequest;
import com.aquamekong.dto.field.FertilizerDtos.ScheduleItemDto;
import com.aquamekong.dto.field.FertilizerDtos.ScheduleRequest;
import com.aquamekong.entity.crop.Crop;
import com.aquamekong.entity.crop.CropStage;
import com.aquamekong.entity.crop.Fertilizer;
import com.aquamekong.entity.field.FieldFertilizerPrice;
import com.aquamekong.entity.field.FieldFertilizerSchedule;
import com.aquamekong.entity.field.FieldProfile;
import com.aquamekong.repository.crop.CropStageNutrientRepository;
import com.aquamekong.repository.crop.FertilizerRepository;
import com.aquamekong.repository.field.FieldFertilizerPriceRepository;
import com.aquamekong.repository.field.FieldFertilizerScheduleRepository;
import com.aquamekong.repository.field.FieldProfileRepository;
import com.aquamekong.service.watch.StationWatchService;
import jakarta.persistence.EntityNotFoundException;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class FieldFertilizerServiceTest {

    private final FieldProfileRepository fieldRepo = mock(FieldProfileRepository.class);
    private final FertilizerRepository fertilizerRepo = mock(FertilizerRepository.class);
    private final CropStageNutrientRepository nutrientRepo = mock(CropStageNutrientRepository.class);
    private final FieldFertilizerScheduleRepository scheduleRepo = mock(FieldFertilizerScheduleRepository.class);
    private final FieldFertilizerPriceRepository priceRepo = mock(FieldFertilizerPriceRepository.class);
    private final WaterPlanService waterPlanService = mock(WaterPlanService.class);
    private final SalinityExposureService exposureService = mock(SalinityExposureService.class);
    private final StationWatchService watchService = mock(StationWatchService.class);

    private final FieldFertilizerService service = new FieldFertilizerService(
            fieldRepo, fertilizerRepo, nutrientRepo, scheduleRepo, priceRepo,
            waterPlanService, exposureService, watchService, FertilizerProperties.defaults());

    private static FieldProfile cropField(Long id) {
        Crop rice = Crop.builder().code("lua").name("Lúa").category(Crop.Category.CROP)
                .stages(List.of(CropStage.builder().id(1L).code("ca_nam").name("Cả năm").stageOrder(1).flexible(true).build()))
                .build();
        return FieldProfile.builder().id(id).name("Ruộng A").crop(rice).build();
    }

    @Test
    void planReturnsEmptyForNonCropField() {
        Crop shrimp = Crop.builder().code("tom_su").name("Tôm sú").category(Crop.Category.AQUACULTURE).build();
        FieldProfile pond = FieldProfile.builder().id(5L).name("Ao tôm").crop(shrimp).build();
        when(fieldRepo.findById(5L)).thenReturn(Optional.of(pond));

        assertThat(service.plan(5L)).isEmpty();
    }

    @Test
    void addScheduleSavesClearsPlanDigestAndRejectsOverLimitOrUnknownFertilizer() {
        FieldProfile field = cropField(7L);
        Fertilizer ure = Fertilizer.builder().id(1L).code("ure").name("Urê").role(Fertilizer.Role.PRIMARY)
                .nPct(46.0).hasChloride(false).build();
        FieldFertilizerSchedule saved = FieldFertilizerSchedule.builder().id(22L).field(field).fertilizer(ure)
                .plannedOn(LocalDate.now()).amountKg(40.0).build();

        when(fieldRepo.findById(7L)).thenReturn(Optional.of(field));
        when(scheduleRepo.countByFieldId(7L)).thenReturn(0L);
        when(fertilizerRepo.findByCode("ure")).thenReturn(Optional.of(ure));
        when(scheduleRepo.save(any())).thenReturn(saved);
        when(waterPlanService.plan(eq(field), any())).thenReturn(Optional.empty());
        when(exposureService.exposure(eq(field), any())).thenReturn(Optional.empty());
        when(scheduleRepo.findByFieldIdOrderByPlannedOnAscIdAsc(7L)).thenReturn(List.of(saved));
        when(fertilizerRepo.findAllByOrderBySortOrderAsc()).thenReturn(List.of(ure));
        when(priceRepo.findByFieldId(7L)).thenReturn(List.of());
        when(nutrientRepo.findByCropStageId(1L)).thenReturn(Optional.empty());

        ScheduleItemDto item = service.addSchedule(7L, new ScheduleRequest(LocalDate.now(), "ure", 40.0));
        assertThat(item.id()).isEqualTo(22L);
        verify(watchService).clearPlanDigest(7L);

        when(scheduleRepo.countByFieldId(7L)).thenReturn((long) FieldFertilizerService.MAX_SCHEDULES_PER_FIELD);
        assertThatThrownBy(() -> service.addSchedule(7L, new ScheduleRequest(LocalDate.now(), "ure", 10.0)))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("50");

        when(scheduleRepo.countByFieldId(7L)).thenReturn(1L);
        when(fertilizerRepo.findByCode("nope")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.addSchedule(7L, new ScheduleRequest(LocalDate.now(), "nope", 10.0)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void deleteScheduleAndPriceOverridesWork() {
        FieldProfile field = cropField(7L);
        Fertilizer kcl = Fertilizer.builder().id(3L).code("kcl").name("KCl").role(Fertilizer.Role.PRIMARY).build();
        FieldFertilizerSchedule s = FieldFertilizerSchedule.builder().id(11L).field(field).fertilizer(kcl).build();

        when(fieldRepo.findById(7L)).thenReturn(Optional.of(field));
        when(scheduleRepo.findByIdAndFieldId(11L, 7L)).thenReturn(Optional.of(s));
        when(fertilizerRepo.findByCode("kcl")).thenReturn(Optional.of(kcl));
        when(priceRepo.findByFieldIdAndFertilizerCode(7L, "kcl")).thenReturn(Optional.empty());

        service.setPrice(7L, "kcl", new PriceOverrideRequest(14000.0));
        verify(priceRepo).save(any(FieldFertilizerPrice.class));

        service.deleteSchedule(7L, 11L);
        verify(scheduleRepo).delete(s);
        verify(watchService).clearPlanDigest(7L);

        when(fieldRepo.findById(99L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.plan(99L)).isInstanceOf(EntityNotFoundException.class);
    }
}
