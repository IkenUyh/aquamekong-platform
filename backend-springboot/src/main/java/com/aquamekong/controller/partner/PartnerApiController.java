package com.aquamekong.controller.partner;

import com.aquamekong.config.OpenApiConfig;
import com.aquamekong.dto.partner.PartnerDtos.*;
import com.aquamekong.service.partner.PartnerDataService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;

/**
 * API chỉ đọc cho doanh nghiệp và dự án đối tác, xác thực bằng {@code X-API-Key} ({@code ROLE_PARTNER}).
 */
@RestController
@RequestMapping("/api/partner/v1")
@RequiredArgsConstructor
@Tag(name = "Partner API", description = "Truy vấn dữ liệu độ mặn, dự báo và xuất CSV cho đối tác")
@SecurityRequirement(name = OpenApiConfig.PARTNER_SECURITY_SCHEME)
public class PartnerApiController {

    private static final MediaType TEXT_CSV = new MediaType("text", "csv", StandardCharsets.UTF_8);

    private final PartnerDataService dataService;

    @GetMapping("/stations")
    @Operation(summary = "Danh sách trạm quan trắc",
            description = "Trả danh sách trạm kèm độ mặn trung bình ngày đo mới nhất (không lộ điểm đo thô theo giờ).")
    public ResponseEntity<List<PartnerStationDto>> listStations(
            @RequestParam(required = false) String province,
            @RequestParam(required = false) String status) {
        return ResponseEntity.ok(dataService.listStations(province, status));
    }

    @GetMapping("/forecasts/station/{stationId}")
    @Operation(summary = "Dự báo mới nhất theo trạm",
            description = "Lượt dự báo xâm nhập mặn mới nhất của nhóm cho một trạm.")
    public ResponseEntity<PartnerStationForecastDto> latestForecasts(@PathVariable Long stationId) {
        return ResponseEntity.ok(dataService.latestForecasts(stationId));
    }

    @GetMapping("/forecasts/station/{stationId}/range")
    @Operation(summary = "Dự báo theo trạm và khoảng ngày",
            description = "Mỗi ngày lấy giá trị từ lượt chạy mới nhất trong khoảng [from, to].")
    public ResponseEntity<List<PartnerForecastPointDto>> forecastsInRange(
            @PathVariable Long stationId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return ResponseEntity.ok(dataService.forecastsInRange(stationId, from, to));
    }

    @GetMapping("/measurements/station/{stationId}/daily")
    @Operation(summary = "Số đo trung bình theo ngày",
            description = "Trung bình, min, max theo ngày (giờ VN). Luôn mở kể cả khi chưa có văn bản đồng ý dữ liệu thô của RYNAN.")
    public ResponseEntity<List<PartnerDailyMeasurementDto>> dailyMeasurements(
            @PathVariable Long stationId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) String metricType) {
        return ResponseEntity.ok(dataService.dailyMeasurements(stationId, from, to, metricType));
    }

    @GetMapping("/measurements/station/{stationId}/raw")
    @Operation(summary = "Số đo thô theo giờ (RYNAN)",
            description = "Mặc định tắt (403) cho tới khi có văn bản đồng ý của RYNAN (bật qua PARTNER_RAW_MEASUREMENTS_ENABLED=true).")
    public ResponseEntity<List<PartnerRawMeasurementDto>> rawMeasurements(
            @PathVariable Long stationId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) String metricType) {
        return ResponseEntity.ok(dataService.rawMeasurements(stationId, from, to, metricType));
    }

    @GetMapping(value = "/exports/measurements.csv", produces = "text/csv")
    @Operation(summary = "Xuất CSV số đo theo trạm và khoảng ngày",
            description = "CSV dấu phẩy, UTF-8 có BOM để Excel hiển thị đúng tiếng Việt. Mặc định granularity=daily; granularity=raw cần bật cờ RYNAN.")
    public ResponseEntity<byte[]> exportMeasurementsCsv(
            @RequestParam Long stationId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) String metricType,
            @Parameter(description = "daily (mặc định) hoặc raw (khi đã bật cờ RYNAN)")
            @RequestParam(defaultValue = "daily") String granularity) {
        byte[] csv = dataService.exportMeasurementsCsv(stationId, from, to, metricType, granularity);
        String filename = String.format("aquamekong-measurements-station-%d-%s-to-%s.csv", stationId, from, to);
        return csvResponse(csv, filename);
    }

    @GetMapping(value = "/exports/forecasts.csv", produces = "text/csv")
    @Operation(summary = "Xuất CSV dự báo theo trạm và khoảng ngày",
            description = "CSV dấu phẩy, UTF-8 có BOM. Bỏ trống from/to mặc định lấy 7 ngày từ hôm nay (giờ VN).")
    public ResponseEntity<byte[]> exportForecastsCsv(
            @RequestParam Long stationId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        byte[] csv = dataService.exportForecastsCsv(stationId, from, to);
        String filename = String.format("aquamekong-forecasts-station-%d.csv", stationId);
        return csvResponse(csv, filename);
    }

    private static ResponseEntity<byte[]> csvResponse(byte[] body, String filename) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(TEXT_CSV);
        headers.setContentDisposition(ContentDisposition.attachment().filename(filename, StandardCharsets.UTF_8).build());
        headers.setCacheControl("no-store");
        return ResponseEntity.ok().headers(headers).body(body);
    }
}

