package com.aquamekong.service.field;

import com.aquamekong.config.FertilizerProperties;
import com.aquamekong.dto.field.FieldDtos.PlanAction;
import com.aquamekong.dto.field.FieldDtos.WaterDay;
import com.aquamekong.dto.field.FieldDtos.WaterPlan;
import com.aquamekong.entity.crop.Crop;
import com.aquamekong.entity.crop.CropStage;
import com.aquamekong.entity.crop.Fertilizer;
import com.aquamekong.entity.field.FieldFertilizerSchedule;
import com.aquamekong.entity.field.FieldProfile;
import com.aquamekong.repository.crop.CropStageNutrientRepository;
import com.aquamekong.repository.crop.FertilizerRepository;
import com.aquamekong.repository.field.FieldFertilizerPriceRepository;
import com.aquamekong.repository.field.FieldFertilizerScheduleRepository;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class FertilizerPlanContributorTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 11, 14);

    private final FieldFertilizerScheduleRepository scheduleRepo = mock(FieldFertilizerScheduleRepository.class);
    private final FertilizerRepository fertilizerRepo = mock(FertilizerRepository.class);
    private final FieldFertilizerPriceRepository priceRepo = mock(FieldFertilizerPriceRepository.class);
    private final CropStageNutrientRepository nutrientRepo = mock(CropStageNutrientRepository.class);
    private final SalinityExposureService exposureService = mock(SalinityExposureService.class);

    private final FertilizerPlanContributor contributor = new FertilizerPlanContributor(
            scheduleRepo, fertilizerRepo, priceRepo, nutrientRepo, exposureService, FertilizerProperties.defaults());

    private static WaterPlan waterPlan() {
        return new WaterPlan(List.of(
                new WaterDay(TODAY, com.aquamekong.service.field.WaterPlan.EXCEED, 6.0, null, false, 4.0, null, 0.0),
                new WaterDay(TODAY.plusDays(1), com.aquamekong.service.field.WaterPlan.SAFE, 1.0, null, false, 4.0, null, 0.0),
                new WaterDay(TODAY.plusDays(2), com.aquamekong.service.field.WaterPlan.SAFE, 1.0, null, false, 4.0, null, 0.0)),
                null, 0);
    }

    private static Crop crop(Crop.Category category) {
        Crop c = Crop.builder().code("lua").name("Lúa").category(category).build();
        c.setStages(List.of(CropStage.builder().id(1L).code("ca_nam").name("Cả năm").stageOrder(1).flexible(true).build()));
        return c;
    }

    @Test
    void returnsEmptyForQuickPlanWithoutIdAndNonCrops() {
        FieldProfile unsaved = FieldProfile.builder().name("Tra nhanh").crop(crop(Crop.Category.CROP)).build();
        assertThat(contributor.actions(unsaved, waterPlan(), TODAY)).isEmpty();

        FieldProfile shrimp = FieldProfile.builder().id(8L).name("Ao tôm").crop(crop(Crop.Category.AQUACULTURE)).build();
        assertThat(contributor.actions(shrimp, waterPlan(), TODAY)).isEmpty();

        verifyNoInteractions(scheduleRepo, fertilizerRepo, priceRepo, exposureService);
    }

    @Test
    void returnsEmptyWhenFieldHasNoFertilizerSchedules() {
        FieldProfile field = FieldProfile.builder().id(7L).name("Ruộng A").crop(crop(Crop.Category.CROP)).build();
        when(scheduleRepo.findByFieldIdOrderByPlannedOnAscIdAsc(7L)).thenReturn(List.of());

        assertThat(contributor.actions(field, waterPlan(), TODAY)).isEmpty();
        verifyNoInteractions(fertilizerRepo, priceRepo, exposureService);
    }

    @Test
    void emitsFertilizerActionsWhenScheduleHitsSaltyDay() {
        FieldProfile field = FieldProfile.builder().id(7L).name("Ruộng A").crop(crop(Crop.Category.CROP)).areaHa(1.0).build();
        Fertilizer kcl = Fertilizer.builder().id(3L).code("kcl").name("KCl (Kali clorua)")
                .role(Fertilizer.Role.PRIMARY).k2oPct(60.0).hasChloride(true).build();
        Fertilizer k2so4 = Fertilizer.builder().id(4L).code("k2so4").name("K₂SO₄ (Kali sunfat)")
                .role(Fertilizer.Role.PRIMARY).k2oPct(50.0).hasChloride(false).build();
        FieldFertilizerSchedule s = FieldFertilizerSchedule.builder().id(1L).field(field).fertilizer(kcl)
                .plannedOn(TODAY).amountKg(50.0).build();

        when(scheduleRepo.findByFieldIdOrderByPlannedOnAscIdAsc(7L)).thenReturn(List.of(s));
        when(fertilizerRepo.findAllByOrderBySortOrderAsc()).thenReturn(List.of(kcl, k2so4));
        when(priceRepo.findByFieldId(7L)).thenReturn(List.of());
        when(nutrientRepo.findByCropStageId(1L)).thenReturn(Optional.empty());
        when(exposureService.exposure(field, TODAY)).thenReturn(Optional.empty());

        List<PlanAction> actions = contributor.actions(field, waterPlan(), TODAY);

        assertThat(actions).isNotEmpty().allMatch(a -> FertilizerPlan.SOURCE.equals(a.source()));
        assertThat(actions).extracting(PlanAction::kind)
                .containsExactlyInAnyOrder(FertilizerPlan.FERT_DELAY, FertilizerPlan.FERT_SWAP);
    }
}
