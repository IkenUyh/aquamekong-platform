package com.aquamekong.service.partner;

import com.aquamekong.config.PartnerApiProperties;
import com.aquamekong.dto.partner.PartnerDtos.PartnerRawMeasurementDto;
import com.aquamekong.entity.enums.QualityStatus;
import com.aquamekong.entity.station.Station;
import com.aquamekong.entity.telemetry.Measurement;
import com.aquamekong.repository.forecast.SalinityForecastRepository;
import com.aquamekong.repository.station.StationRepository;
import com.aquamekong.repository.telemetry.MeasurementRepository;
import com.aquamekong.service.partner.PartnerDataService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PartnerDataServiceTest {

    @Mock StationRepository stationRepository;
    @Mock MeasurementRepository measurementRepository;
    @Mock SalinityForecastRepository forecastRepository;
    @Mock NamedParameterJdbcTemplate jdbc;

    @Test
    void rawMeasurementsAndRawCsvFollowRynanFeatureFlag() {
        LocalDate from = LocalDate.of(2026, 4, 1);
        LocalDate to = LocalDate.of(2026, 4, 2);

        PartnerApiProperties disabled = PartnerApiProperties.defaults();
        PartnerDataService disabledService = new PartnerDataService(
                stationRepository, measurementRepository, forecastRepository, jdbc, disabled);

        assertThatThrownBy(() -> disabledService.rawMeasurements(1L, from, to, "salinity"))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(ex -> assertThat(((ResponseStatusException) ex).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN));
        assertThatThrownBy(() -> disabledService.exportMeasurementsCsv(1L, from, to, "salinity", "raw"))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(ex -> assertThat(((ResponseStatusException) ex).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN));
        verifyNoInteractions(measurementRepository);

        PartnerApiProperties enabled = PartnerApiProperties.defaults();
        enabled.setRawMeasurementsEnabled(true);
        Station station = Station.builder().id(1L).code("ST01").name("Trạm Mỹ Tho").build();
        when(stationRepository.findById(1L)).thenReturn(Optional.of(station));
        when(measurementRepository.findByStationIdAndMetricTypeAndRecordedAtBetweenOrderByRecordedAtDesc(
                eq(1L), eq("salinity"), any(), any(), any()))
                .thenReturn(List.of(Measurement.builder()
                        .id(55L)
                        .station(station)
                        .metricType("salinity")
                        .value(2.75)
                        .unit("‰")
                        .recordedAt(OffsetDateTime.now())
                        .qualityStatus(QualityStatus.VALID)
                        .build()));

        PartnerDataService enabledService = new PartnerDataService(
                stationRepository, measurementRepository, forecastRepository, jdbc, enabled);
        List<PartnerRawMeasurementDto> raw = enabledService.rawMeasurements(1L, from, to, "salinity");

        assertThat(raw).hasSize(1);
        assertThat(raw.get(0).value()).isEqualTo(2.75);
        byte[] rawCsv = enabledService.exportMeasurementsCsv(1L, from, to, "salinity", "raw");
        assertThat(new String(rawCsv)).contains("Trạm Mỹ Tho").contains("2.75");
    }

    @Test
    void rejectsExportRangeExceedingConfiguredMaximumDays() {
        PartnerApiProperties props = PartnerApiProperties.defaults();
        props.setMaxExportDays(30);
        when(stationRepository.findById(1L)).thenReturn(Optional.of(Station.builder().id(1L).build()));
        PartnerDataService service = new PartnerDataService(
                stationRepository, measurementRepository, forecastRepository, jdbc, props);

        assertThatThrownBy(() -> service.dailyMeasurements(1L, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 3, 1), null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("30 ngày");
    }
}
