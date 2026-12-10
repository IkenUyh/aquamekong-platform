package com.aquamekong.service.field;

import com.aquamekong.entity.crop.Crop;
import com.aquamekong.entity.crop.CropStage;
import com.aquamekong.entity.field.FieldProfile;
import com.aquamekong.entity.station.Station;
import com.aquamekong.repository.crop.CropRepository;
import com.aquamekong.repository.field.FieldProfileRepository;
import com.aquamekong.repository.station.StationRepository;
import jakarta.persistence.EntityNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class SowingCalendarServiceTest {

    private final StationRepository stationRepository = mock(StationRepository.class);
    private final CropRepository cropRepository = mock(CropRepository.class);
    private final FieldProfileRepository fieldRepository = mock(FieldProfileRepository.class);
    private final SalinityExposureService exposureService = mock(SalinityExposureService.class);
    private final SowingCalendarService service =
            new SowingCalendarService(stationRepository, cropRepository, fieldRepository, exposureService);

    private final Station station = Station.builder().id(3L).name("Phà Cổ Chiên").build();
    private final Crop rice = SowingCalendarTest.rice();
    private final Crop coconut = Crop.builder().code("dua").name("Dừa").category(Crop.Category.CROP).stages(List.of(
            CropStage.builder().code("ca_nam").name("Cả năm").stageOrder(1).flexible(true).maxSalinity(4.0).build())).build();

    @BeforeEach
    void setUp() {
        when(stationRepository.findById(3L)).thenReturn(Optional.of(station));
        when(cropRepository.findByCode("lua")).thenReturn(Optional.of(rice));
        when(cropRepository.findByCode("dua")).thenReturn(Optional.of(coconut));
        when(exposureService.dailyMax(eq(3L), any(), any()))
                .thenReturn(SowingCalendarTest.history(d -> d.getMonthValue() == 3 ? 8.0 : 0.5));
    }

    @Test
    void readsTheWholeHistoryOfTheStation() {
        var cal = service.calendar(3L, " lua ", 95).orElseThrow();
        assertThat(cal.status()).isEqualTo(SowingCalendar.SUGGEST);
        assertThat(cal.stationName()).isEqualTo("Phà Cổ Chiên");
        assertThat(cal.varietyDays()).isEqualTo(95);
        verify(exposureService).dailyMax(eq(3L), eq(LocalDate.of(2000, 1, 1)), any());
    }

    @Test
    void cropsWithoutStagesHaveNoCalendar() {
        assertThat(service.calendar(3L, "dua", null)).isEmpty();
        verify(exposureService, never()).dailyMax(anyLong(), any(), any());
    }

    @Test
    void rejectsBadInput() {
        assertThatThrownBy(() -> service.calendar(3L, "lua", null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.calendar(3L, "lua", 0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.calendar(3L, "lua", 4000)).isInstanceOf(IllegalArgumentException.class);
        // Không dài hơn 35 + 30 ngày của làm đòng và chín
        assertThatThrownBy(() -> service.calendar(3L, "lua", 65)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.calendar(3L, "ngo", 95)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.calendar(99L, "lua", 95)).isInstanceOf(EntityNotFoundException.class);
    }

    @Test
    void fieldUsesItsOwnStationCropAndVariety() {
        when(fieldRepository.findById(5L)).thenReturn(Optional.of(
                FieldProfile.builder().id(5L).station(station).crop(rice).varietyDays(100).build()));
        assertThat(service.forField(5L)).hasValueSatisfying(c -> assertThat(c.varietyDays()).isEqualTo(100));

        when(fieldRepository.findById(6L)).thenReturn(Optional.of(
                FieldProfile.builder().id(6L).crop(rice).varietyDays(100).build()));
        assertThat(service.forField(6L)).isEmpty();

        when(fieldRepository.findById(7L)).thenReturn(Optional.of(
                FieldProfile.builder().id(7L).station(station).crop(coconut).build()));
        assertThat(service.forField(7L)).isEmpty();

        assertThatThrownBy(() -> service.forField(99L)).isInstanceOf(EntityNotFoundException.class);
    }

    @Test
    void climatologyCountsUsableSeasons() {
        var clim = service.climatology(3L);
        assertThat(clim.seasonsAvailable()).isEqualTo(5);
        assertThat(clim.seasons()).containsExactly(2022, 2023, 2024, 2025, 2026);
        assertThat(clim.firstDate()).isEqualTo(LocalDate.of(2021, 9, 1));
        assertThat(clim.lastDate()).isEqualTo(LocalDate.of(2026, 8, 31));
        assertThat(clim.weeks()).hasSize(52);
    }
}
