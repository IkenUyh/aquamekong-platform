package com.aquamekong.controller.forecast;

import com.aquamekong.dto.forecast.ForecastRunDto;
import com.aquamekong.dto.forecast.PredictRequestDto;
import com.aquamekong.dto.forecast.SalinityForecastDto;
import com.aquamekong.service.forecast.ForecastService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/forecasts")
@RequiredArgsConstructor
@Tag(name = "Forecasts", description = "Dự báo xâm nhập mặn (ML-powered)")
public class ForecastController {

    private final ForecastService forecastService;

    @GetMapping("/model-info")
    @Operation(summary = "Điểm đánh giá ST-GNN đã cài", description = "404 nếu ML service chưa cài ST-GNN")
    public ResponseEntity<Map<String, Object>> modelInfo() {
        return forecastService.stgnnModelInfo()
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @GetMapping("/runs")
    @Operation(summary = "Danh sách các đợt chạy dự báo ML", description = "Mới nhất trước, tối đa `limit` dòng (≤ 1000)")
    public ResponseEntity<List<ForecastRunDto>> getAllRuns(@RequestParam(defaultValue = "100") int limit) {
        return ResponseEntity.ok(forecastService.getAllRuns(limit));
    }

    @GetMapping("/runs/{id}")
    @Operation(summary = "Chi tiết lượt chạy dự báo ML")
    public ResponseEntity<ForecastRunDto> getRunById(@PathVariable Long id) {
        return ResponseEntity.ok(forecastService.getRunById(id));
    }

    @PostMapping("/runs")
    @Operation(summary = "Tạo lượt chạy dự báo ML mới")
    public ResponseEntity<ForecastRunDto> createRun(@RequestBody ForecastRunDto runDto) {
        return ResponseEntity.status(HttpStatus.CREATED).body(forecastService.createRun(runDto));
    }

    @PostMapping("/predict")
    @Operation(summary = "Chạy dự báo độ mặn qua ML service và lưu kết quả")
    public ResponseEntity<List<SalinityForecastDto>> predict(@Valid @RequestBody PredictRequestDto request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(forecastService.predict(request.getStationId(), request.getDaysAhead()));
    }

    @GetMapping("/station/{stationId}")
    @Operation(summary = "Kết quả dự báo theo trạm (lượt chạy mới nhất)")
    public ResponseEntity<List<SalinityForecastDto>> getForecastsByStationId(@PathVariable Long stationId) {
        return ResponseEntity.ok(forecastService.getForecastsByStationId(stationId));
    }

    @GetMapping("/latest")
    @Operation(summary = "Lượt dự báo mới nhất của mọi trạm",
            description = "Một request cho cả vùng, theo stationId; trạm chưa có dự báo không có trong kết quả")
    public ResponseEntity<Map<Long, List<SalinityForecastDto>>> getLatestForecasts() {
        return ResponseEntity.ok(forecastService.getLatestForecastsByStation());
    }

    @GetMapping("/run/{runId}")
    @Operation(summary = "Kết quả dự báo theo đợt chạy (runId)")
    public ResponseEntity<List<SalinityForecastDto>> getForecastsByRunId(@PathVariable Long runId) {
        return ResponseEntity.ok(forecastService.getForecastsByRunId(runId));
    }

    @GetMapping("/station/{stationId}/range")
    @Operation(summary = "Kết quả dự báo theo trạm và khoảng ngày")
    public ResponseEntity<List<SalinityForecastDto>> getForecastsByStationAndDateRange(
            @PathVariable Long stationId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return ResponseEntity.ok(forecastService.getForecastsByStationAndDateRange(stationId, from, to));
    }

    @PostMapping
    @Operation(summary = "Lưu kết quả dự báo độ mặn mới")
    public ResponseEntity<SalinityForecastDto> saveForecast(@RequestBody SalinityForecastDto dto) {
        return ResponseEntity.status(HttpStatus.CREATED).body(forecastService.saveForecast(dto));
    }
}
