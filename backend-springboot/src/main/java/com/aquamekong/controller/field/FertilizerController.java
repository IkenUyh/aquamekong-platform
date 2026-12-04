package com.aquamekong.controller.field;

import com.aquamekong.dto.field.FertilizerDtos.FertilizerDto;
import com.aquamekong.dto.field.FertilizerDtos.FieldFertilizerPlanDto;
import com.aquamekong.dto.field.FertilizerDtos.PriceOverrideRequest;
import com.aquamekong.dto.field.FertilizerDtos.ScheduleItemDto;
import com.aquamekong.dto.field.FertilizerDtos.ScheduleRequest;
import com.aquamekong.service.field.FieldFertilizerService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Danh mục phân bón theo hoạt chất, lịch bón của từng ruộng và tính toán điều chỉnh theo mặn (V22). */
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
@Tag(name = "Fertilizers", description = "Bảng phân bón theo hoạt chất và lịch bón điều chỉnh theo độ mặn")
public class FertilizerController {

    private final FieldFertilizerService fertilizerService;

    @GetMapping("/fertilizers")
    @Operation(summary = "Danh mục phân bón theo hoạt chất kèm hàm lượng, clo, chỉ số muối, giá tham khảo và nguồn")
    public ResponseEntity<List<FertilizerDto>> listCatalog() {
        return ResponseEntity.ok(fertilizerService.listCatalog());
    }

    @GetMapping("/fields/{id}/fertilizer-plan")
    @Operation(summary = "Lịch bón phân đã nhập và điều chỉnh theo độ mặn, chênh lệch chi phí; 204 khi không phải cây trồng")
    public ResponseEntity<FieldFertilizerPlanDto> plan(@PathVariable Long id) {
        return fertilizerService.plan(id)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.noContent().build());
    }

    @PostMapping("/fields/{id}/fertilizer-schedules")
    @Operation(summary = "Thêm một đợt bón phân vào lịch của ruộng")
    public ResponseEntity<ScheduleItemDto> addSchedule(@PathVariable Long id,
                                                       @Valid @RequestBody ScheduleRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(fertilizerService.addSchedule(id, request));
    }

    @PutMapping("/fields/{id}/fertilizer-schedules/{scheduleId}")
    @Operation(summary = "Sửa một đợt bón phân trong lịch của ruộng")
    public ResponseEntity<ScheduleItemDto> updateSchedule(@PathVariable Long id,
                                                          @PathVariable Long scheduleId,
                                                          @Valid @RequestBody ScheduleRequest request) {
        return ResponseEntity.ok(fertilizerService.updateSchedule(id, scheduleId, request));
    }

    @DeleteMapping("/fields/{id}/fertilizer-schedules/{scheduleId}")
    @Operation(summary = "Xoá một đợt bón phân khỏi lịch của ruộng")
    public ResponseEntity<Void> deleteSchedule(@PathVariable Long id, @PathVariable Long scheduleId) {
        fertilizerService.deleteSchedule(id, scheduleId);
        return ResponseEntity.noContent().build();
    }

    @PutMapping("/fields/{id}/fertilizer-prices/{code}")
    @Operation(summary = "Ghi đè giá phân bón (đồng/kg) cho riêng ruộng này")
    public ResponseEntity<Void> setPrice(@PathVariable Long id,
                                         @PathVariable String code,
                                         @Valid @RequestBody PriceOverrideRequest request) {
        fertilizerService.setPrice(id, code, request);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/fields/{id}/fertilizer-prices/{code}")
    @Operation(summary = "Đặt lại giá phân bón về mức mặc định của hệ thống")
    public ResponseEntity<Void> resetPrice(@PathVariable Long id, @PathVariable String code) {
        fertilizerService.resetPrice(id, code);
        return ResponseEntity.noContent().build();
    }
}
