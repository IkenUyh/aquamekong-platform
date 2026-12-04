package com.aquamekong.service.partner;

import com.aquamekong.config.PartnerApiProperties;
import com.aquamekong.dto.partner.PartnerDtos.*;
import com.aquamekong.entity.forecast.SalinityForecast;
import com.aquamekong.entity.station.Station;
import com.aquamekong.entity.telemetry.Measurement;
import com.aquamekong.repository.forecast.SalinityForecastRepository;
import com.aquamekong.repository.station.StationRepository;
import com.aquamekong.repository.telemetry.MeasurementRepository;
import com.aquamekong.service.station.StationService;
import com.aquamekong.util.MetricTypes;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.*;

/**
 * Truy vấn dữ liệu và xuất CSV chỉ đọc cho Partner API (/api/partner/v1/**).
 * <p>
 * Dữ liệu cảm biến là của RYNAN: khi {@code app.partner.raw-measurements-enabled=false}
 * (mặc định), các endpoint số đo thô theo giờ trả 403; đối tác chỉ nhận dự báo
 * của nhóm và số đo đã lấy trung bình theo ngày.
 */
@Service
@RequiredArgsConstructor
public class PartnerDataService {

    static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    static final int MAX_RAW_ROWS = 5000;

    private final StationRepository stationRepository;
    private final MeasurementRepository measurementRepository;
    private final SalinityForecastRepository forecastRepository;
    private final NamedParameterJdbcTemplate jdbc;
    private final PartnerApiProperties properties;

    @Transactional(readOnly = true)
    public List<PartnerStationDto> listStations(String province, String status) {
        MapSqlParameterSource params = new MapSqlParameterSource();
        StringBuilder sql = new StringBuilder("""
                SELECT s.id,
                       s.code,
                       s.name,
                       s.province,
                       r.name AS river_name,
                       ST_X(s.location) AS longitude,
                       ST_Y(s.location) AS latitude,
                       s.status::text AS status,
                       d.latest_day AS latest_daily_date,
                       d.avg_salinity AS latest_daily_salinity
                FROM stations s
                LEFT JOIN rivers r ON r.id = s.river_id
                -- Lấy ngày của số đo mới nhất trước (một lần dò index), rồi chỉ tính trung bình trong ngày đó,
                -- tránh gom theo ngày toàn bộ lịch sử số đo của trạm mỗi lần gọi
                LEFT JOIN LATERAL (
                    SELECT (lm.recorded_at AT TIME ZONE 'Asia/Ho_Chi_Minh')::date AS latest_day
                    FROM measurements lm
                    WHERE lm.station_id = s.id
                      AND lm.metric_type = 'salinity'
                    ORDER BY lm.recorded_at DESC
                    LIMIT 1
                ) ld ON TRUE
                LEFT JOIN LATERAL (
                    SELECT ld.latest_day,
                           AVG(m.value) AS avg_salinity
                    FROM measurements m
                    WHERE ld.latest_day IS NOT NULL
                      AND m.station_id = s.id
                      AND m.metric_type = 'salinity'
                      AND m.recorded_at >= (ld.latest_day::timestamp AT TIME ZONE 'Asia/Ho_Chi_Minh')
                      AND m.recorded_at < ((ld.latest_day + 1)::timestamp AT TIME ZONE 'Asia/Ho_Chi_Minh')
                ) d ON TRUE
                WHERE 1=1
                """);
        if (province != null && !province.isBlank()) {
            sql.append(" AND LOWER(s.province) = LOWER(:province) ");
            params.addValue("province", province.trim());
        }
        if (status != null && !status.isBlank()) {
            sql.append(" AND UPPER(s.status::text) = UPPER(:status) ");
            params.addValue("status", status.trim());
        }
        sql.append(" ORDER BY s.id ASC ");

        return jdbc.query(sql.toString(), params, (rs, rowNum) -> {
            Double avg = round(rs.getObject("latest_daily_salinity", Double.class));
            return new PartnerStationDto(
                    rs.getLong("id"),
                    rs.getString("code"),
                    rs.getString("name"),
                    rs.getString("province"),
                    rs.getString("river_name"),
                    rs.getObject("longitude", Double.class),
                    rs.getObject("latitude", Double.class),
                    rs.getString("status"),
                    rs.getObject("latest_daily_date", LocalDate.class),
                    avg,
                    StationService.classifySalinity(avg)
            );
        });
    }

    @Transactional(readOnly = true)
    public PartnerStationForecastDto latestForecasts(Long stationId) {
        Station station = requireStation(stationId);
        List<SalinityForecast> rows = forecastRepository.findLatestRunByStationId(stationId);
        if (rows.isEmpty()) {
            return new PartnerStationForecastDto(
                    station.getId(), station.getCode(), station.getName(), station.getProvince(),
                    null, null, null, List.of());
        }
        SalinityForecast first = rows.get(0);
        LocalDate dataUntil = first.getRun() != null && first.getRun().getInputTo() != null
                ? first.getRun().getInputTo().atZoneSameInstant(ZONE).toLocalDate()
                : null;
        List<PartnerForecastPointDto> points = rows.stream()
                .map(PartnerDataService::toForecastPoint)
                .toList();
        return new PartnerStationForecastDto(
                station.getId(),
                station.getCode(),
                station.getName(),
                station.getProvince(),
                first.getRun() != null ? first.getRun().getModelVersion() : null,
                first.getRun() != null ? first.getRun().getRunAt() : null,
                dataUntil,
                points
        );
    }

    @Transactional(readOnly = true)
    public List<PartnerForecastPointDto> forecastsInRange(Long stationId, LocalDate from, LocalDate to) {
        requireStation(stationId);
        validateDateRange(from, to);
        return jdbc.query("""
                SELECT DISTINCT ON (sf.forecast_date)
                       sf.forecast_date,
                       sf.predicted_salinity,
                       sf.lower_bound,
                       sf.upper_bound,
                       sf.confidence_level,
                       sf.risk_salinity,
                       fr.model_version,
                       fr.run_at
                FROM salinity_forecasts sf
                JOIN forecast_runs fr ON fr.id = sf.run_id
                WHERE sf.station_id = :stationId
                  AND sf.forecast_date BETWEEN :fromDate AND :toDate
                ORDER BY sf.forecast_date ASC, sf.run_id DESC
                """,
                new MapSqlParameterSource()
                        .addValue("stationId", stationId)
                        .addValue("fromDate", from)
                        .addValue("toDate", to),
                (rs, i) -> new PartnerForecastPointDto(
                        rs.getObject("forecast_date", LocalDate.class),
                        round(rs.getObject("predicted_salinity", Double.class)),
                        round(rs.getObject("lower_bound", Double.class)),
                        round(rs.getObject("upper_bound", Double.class)),
                        rs.getObject("confidence_level", Double.class),
                        round(rs.getObject("risk_salinity", Double.class)),
                        rs.getString("model_version"),
                        rs.getObject("run_at", OffsetDateTime.class)
                ));
    }

    @Transactional(readOnly = true)
    public List<PartnerDailyMeasurementDto> dailyMeasurements(Long stationId, LocalDate from, LocalDate to, String metricType) {
        Station station = requireStation(stationId);
        validateDateRange(from, to);

        OffsetDateTime start = from.atStartOfDay(ZONE).toOffsetDateTime();
        OffsetDateTime end = to.plusDays(1).atStartOfDay(ZONE).toOffsetDateTime();

        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("stationId", stationId)
                .addValue("fromTime", start)
                .addValue("toTime", end);

        StringBuilder sql = new StringBuilder("""
                SELECT (m.recorded_at AT TIME ZONE 'Asia/Ho_Chi_Minh')::date AS day,
                       m.metric_type,
                       MAX(m.unit) AS unit,
                       AVG(m.value) AS avg_value,
                       MIN(m.value) AS min_value,
                       MAX(m.value) AS max_value,
                       COUNT(*) AS sample_count
                FROM measurements m
                WHERE m.station_id = :stationId
                  AND m.recorded_at >= :fromTime
                  AND m.recorded_at < :toTime
                """);
        if (metricType != null && !metricType.isBlank()) {
            sql.append(" AND m.metric_type = :metricType ");
            params.addValue("metricType", MetricTypes.normalize(metricType));
        }
        sql.append(" GROUP BY day, m.metric_type ORDER BY day ASC, m.metric_type ASC ");

        return jdbc.query(sql.toString(), params, (rs, i) -> new PartnerDailyMeasurementDto(
                station.getId(),
                station.getCode(),
                station.getName(),
                rs.getObject("day", LocalDate.class),
                rs.getString("metric_type"),
                rs.getString("unit"),
                round(rs.getObject("avg_value", Double.class)),
                round(rs.getObject("min_value", Double.class)),
                round(rs.getObject("max_value", Double.class)),
                rs.getLong("sample_count")
        ));
    }

    @Transactional(readOnly = true)
    public List<PartnerRawMeasurementDto> rawMeasurements(Long stationId, LocalDate from, LocalDate to, String metricType) {
        requireRawMeasurementsEnabled();
        Station station = requireStation(stationId);
        validateDateRange(from, to);

        OffsetDateTime start = from.atStartOfDay(ZONE).toOffsetDateTime();
        OffsetDateTime end = to.plusDays(1).atStartOfDay(ZONE).toOffsetDateTime().minusNanos(1);
        PageRequest page = PageRequest.of(0, MAX_RAW_ROWS);

        List<Measurement> rows = (metricType == null || metricType.isBlank())
                ? measurementRepository.findByStationIdAndRecordedAtBetweenOrderByRecordedAtDesc(stationId, start, end, page)
                : measurementRepository.findByStationIdAndMetricTypeAndRecordedAtBetweenOrderByRecordedAtDesc(
                        stationId, MetricTypes.normalize(metricType), start, end, page);

        return rows.stream()
                .map(m -> new PartnerRawMeasurementDto(
                        m.getId(),
                        station.getId(),
                        station.getCode(),
                        station.getName(),
                        m.getMetricType(),
                        m.getValue(),
                        m.getUnit(),
                        m.getRecordedAt(),
                        m.getQualityStatus() != null ? m.getQualityStatus().name() : null
                ))
                .toList();
    }

    @Transactional(readOnly = true)
    public byte[] exportMeasurementsCsv(Long stationId, LocalDate from, LocalDate to, String metricType, String granularity) {
        String mode = granularity == null || granularity.isBlank() ? "daily" : granularity.trim().toLowerCase(Locale.ROOT);
        if ("raw".equals(mode)) {
            List<PartnerRawMeasurementDto> rows = rawMeasurements(stationId, from, to, metricType);
            List<String> headers = List.of(
                    "id", "station_id", "station_code", "station_name",
                    "metric_type", "value", "unit", "recorded_at", "quality_status");
            List<List<Object>> csvRows = rows.stream()
                    .map(r -> Arrays.<Object>asList(
                            r.id(), r.stationId(), r.stationCode(), r.stationName(),
                            r.metricType(), r.value(), r.unit(), r.recordedAt(), r.qualityStatus()))
                    .toList();
            return PartnerCsvWriter.write(headers, csvRows);
        }
        if (!"daily".equals(mode)) {
            throw new IllegalArgumentException("granularity chỉ nhận 'daily' hoặc 'raw'");
        }
        List<PartnerDailyMeasurementDto> rows = dailyMeasurements(stationId, from, to, metricType);
        List<String> headers = List.of(
                "station_id", "station_code", "station_name", "date",
                "metric_type", "unit", "avg_value", "min_value", "max_value", "sample_count");
        List<List<Object>> csvRows = rows.stream()
                .map(r -> Arrays.<Object>asList(
                        r.stationId(), r.stationCode(), r.stationName(), r.date(),
                        r.metricType(), r.unit(), r.avgValue(), r.minValue(), r.maxValue(), r.sampleCount()))
                .toList();
        return PartnerCsvWriter.write(headers, csvRows);
    }

    @Transactional(readOnly = true)
    public byte[] exportForecastsCsv(Long stationId, LocalDate from, LocalDate to) {
        Station station = requireStation(stationId);
        LocalDate today = LocalDate.now(ZONE);
        LocalDate effectiveFrom = from != null ? from : today;
        LocalDate effectiveTo = to != null ? to : effectiveFrom.plusDays(7);
        List<PartnerForecastPointDto> rows = forecastsInRange(stationId, effectiveFrom, effectiveTo);

        List<String> headers = List.of(
                "station_id", "station_code", "station_name", "province",
                "forecast_date", "predicted_salinity_ppt", "lower_bound_ppt", "upper_bound_ppt",
                "confidence_level", "risk_salinity_ppt", "model_version", "run_at");
        List<List<Object>> csvRows = rows.stream()
                .map(r -> Arrays.<Object>asList(
                        station.getId(), station.getCode(), station.getName(), station.getProvince(),
                        r.forecastDate(), r.predictedSalinity(), r.lowerBound(), r.upperBound(),
                        r.confidenceLevel(), r.riskSalinity(), r.modelVersion(), r.runAt()))
                .toList();
        return PartnerCsvWriter.write(headers, csvRows);
    }

    private void requireRawMeasurementsEnabled() {
        if (!properties.isRawMeasurementsEnabled()) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Số đo thô theo giờ thuộc quyền dữ liệu của RYNAN và hiện đang tắt. "
                            + "Vui lòng dùng số đo trung bình theo ngày (/measurements/station/{id}/daily) "
                            + "hoặc dữ liệu dự báo cho tới khi có văn bản đồng ý của RYNAN.");
        }
    }

    private Station requireStation(Long stationId) {
        return stationRepository.findById(stationId)
                .orElseThrow(() -> new EntityNotFoundException("Không tìm thấy trạm: " + stationId));
    }

    private void validateDateRange(LocalDate from, LocalDate to) {
        if (from == null || to == null) {
            throw new IllegalArgumentException("Cần truyền đủ ngày bắt đầu (from) và ngày kết thúc (to)");
        }
        if (from.isAfter(to)) {
            throw new IllegalArgumentException("Ngày bắt đầu (from) phải nhỏ hơn hoặc bằng ngày kết thúc (to)");
        }
        long days = ChronoUnit.DAYS.between(from, to) + 1;
        int maxDays = Math.max(1, properties.getMaxExportDays());
        if (days > maxDays) {
            throw new IllegalArgumentException("Khoảng ngày tối đa cho mỗi truy vấn là " + maxDays + " ngày");
        }
    }

    private static PartnerForecastPointDto toForecastPoint(SalinityForecast f) {
        return new PartnerForecastPointDto(
                f.getForecastDate(),
                round(f.getPredictedSalinity()),
                round(f.getLowerBound()),
                round(f.getUpperBound()),
                f.getConfidenceLevel(),
                round(f.getRiskSalinity()),
                f.getRun() != null ? f.getRun().getModelVersion() : null,
                f.getRun() != null ? f.getRun().getRunAt() : null
        );
    }

    private static Double round(Double value) {
        return value == null ? null : Math.round(value * 100.0) / 100.0;
    }
}

