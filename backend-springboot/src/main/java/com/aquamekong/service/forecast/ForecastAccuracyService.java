package com.aquamekong.service.forecast;

import com.aquamekong.client.MlServiceClient;
import com.aquamekong.client.MlServiceClient.EarlyWarningRerun;
import com.aquamekong.client.MlServiceClient.RerunSeason;
import com.aquamekong.dto.forecast.RerunDto;
import com.aquamekong.dto.forecast.VerificationPointDto;
import com.aquamekong.exception.MlServiceException;
import lombok.extern.slf4j.Slf4j;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Objects;
import java.util.Map;
import java.util.Optional;

/**
 * Dự báo đúng tới đâu. Hai nguồn: backtest của ML service (chạy lại mô hình trên số đo quá khứ, có kết quả ngay)
 * và dự báo đã lưu hằng ngày đặt cạnh số đo thật về sau (tích dần, đo đúng thứ người dùng đã thấy).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ForecastAccuracyService {

    private static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    private final MlServiceClient mlServiceClient;
    private final NamedParameterJdbcTemplate jdbc;

    public Map<String, Object> accuracy(int days) {
        return mlServiceClient.accuracy(Math.max(30, Math.min(days, 365)));
    }

    /** Cảnh báo sớm trên từng mùa khô cũ (mô hình rủi ro); rỗng khi ML service chưa học xong lần đầu */
    public Optional<Map<String, Object>> earlyWarning() {
        return mlServiceClient.earlyWarning();
    }

    /**
     * Dự báo đã lưu của trạm trong `days` ngày qua, mỗi ngày chạy lấy lượt mới nhất (job 07:30 hoặc người dùng
     * bấm chạy lại), ghép với độ mặn cao nhất đo được của ngày được dự báo. Ngày chưa có số đo thì chưa có trong kết quả;
     * ngày dự báo không sau ngày chạy (ST-GNN với dữ liệu cũ) bị bỏ.
     */
    public List<VerificationPointDto> verification(Long stationId, int days) {
        OffsetDateTime since = LocalDate.now(ZONE).minusDays(Math.max(1, Math.min(days, 90))).atStartOfDay(ZONE).toOffsetDateTime();
        String sql = """
            WITH runs AS (
                SELECT DISTINCT ON ((r.run_at AT TIME ZONE 'Asia/Ho_Chi_Minh')::date)
                       r.id, (r.run_at AT TIME ZONE 'Asia/Ho_Chi_Minh')::date AS issued_on, r.model_version
                FROM forecast_runs r
                WHERE r.run_at >= :since
                  AND EXISTS (SELECT 1 FROM salinity_forecasts f WHERE f.run_id = r.id AND f.station_id = :stationId)
                ORDER BY (r.run_at AT TIME ZONE 'Asia/Ho_Chi_Minh')::date, r.run_at DESC
            ), actual AS (
                SELECT (recorded_at AT TIME ZONE 'Asia/Ho_Chi_Minh')::date AS day, MAX(value) AS value
                FROM measurements
                WHERE station_id = :stationId AND metric_type = 'salinity' AND recorded_at >= :since
                GROUP BY 1
            )
            SELECT f.forecast_date, runs.issued_on, f.forecast_date - runs.issued_on AS lead_days,
                   f.predicted_salinity, a.value AS actual, runs.model_version
            FROM runs
            JOIN salinity_forecasts f ON f.run_id = runs.id AND f.station_id = :stationId
            JOIN actual a ON a.day = f.forecast_date
            -- ST-GNN dự báo theo ngày cuối của dữ liệu của nó, có thể trước ngày chạy: không phải dự báo
            WHERE f.predicted_salinity IS NOT NULL AND f.forecast_date > runs.issued_on
            ORDER BY f.forecast_date, lead_days
            """;
        return jdbc.query(sql, new MapSqlParameterSource().addValue("stationId", stationId).addValue("since", since),
                (rs, i) -> new VerificationPointDto(
                        rs.getObject("forecast_date", LocalDate.class),
                        rs.getObject("issued_on", LocalDate.class),
                        rs.getInt("lead_days"),
                        rs.getDouble("predicted_salinity"),
                        rs.getDouble("actual"),
                        rs.getString("model_version")));
    }

    /**
     * Dự báo của trạm chạy lại trên mùa khô (ML service, mô hình học số đo trước mùa) cho các ngày trong `days` ngày
     * qua, ghép với độ mặn cao nhất đo được của ngày được dự báo; ngày chưa có số đo thì bỏ. ML service lỗi thì
     * available = false, trang vẫn có dự báo đã lưu.
     */
    public RerunDto rerun(Long stationId, int days) {
        LocalDate today = LocalDate.now(ZONE);
        LocalDate from = today.minusDays(Math.max(1, Math.min(days, 90)));
        EarlyWarningRerun rerun;
        try {
            rerun = mlServiceClient.earlyWarningRerun(stationId, from, today);
        } catch (MlServiceException e) {
            log.warn("Không lấy được dự báo chạy lại của trạm {}: {}", stationId, e.getMessage());
            return new RerunDto(false, null, null, List.of());
        }
        if (!rerun.available() || rerun.points() == null || rerun.points().isEmpty()) {
            return new RerunDto(rerun.available(), rerun.modelVersion(), null, List.of());
        }
        Map<LocalDate, Double> actual = dailyMax(stationId, from.atStartOfDay(ZONE).toOffsetDateTime());
        List<VerificationPointDto> points = rerun.points().stream()
                .filter(p -> actual.containsKey(p.forecastDate()))
                .map(p -> new VerificationPointDto(p.forecastDate(), p.issuedOn(), p.leadDays(), p.predicted(),
                        actual.get(p.forecastDate()), rerun.modelVersion()))
                .sorted(Comparator.comparing(VerificationPointDto::forecastDate).thenComparing(VerificationPointDto::leadDays))
                .toList();
        LocalDate trainedUntil = rerun.seasons() == null ? null : rerun.seasons().stream()
                .map(RerunSeason::trainedUntil).filter(Objects::nonNull).max(Comparator.naturalOrder()).orElse(null);
        return new RerunDto(true, rerun.modelVersion(), points.isEmpty() ? null : trainedUntil, points);
    }

    private Map<LocalDate, Double> dailyMax(Long stationId, OffsetDateTime since) {
        String sql = """
            SELECT (recorded_at AT TIME ZONE 'Asia/Ho_Chi_Minh')::date AS day, MAX(value) AS value
            FROM measurements
            WHERE station_id = :stationId AND metric_type = 'salinity' AND recorded_at >= :since
            GROUP BY 1
            """;
        Map<LocalDate, Double> result = new HashMap<>();
        jdbc.query(sql, new MapSqlParameterSource().addValue("stationId", stationId).addValue("since", since),
                rs -> { result.put(rs.getObject("day", LocalDate.class), rs.getDouble("value")); });
        return result;
    }
}
