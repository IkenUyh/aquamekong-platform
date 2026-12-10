package com.aquamekong.controller.field;

import com.aquamekong.dto.field.SowingDtos.Climatology;
import com.aquamekong.dto.field.SowingDtos.SowingCalendar;
import com.aquamekong.service.field.SowingCalendarService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Lịch xuống giống né mặn và mùa mặn thường gặp, từ lịch sử số đo của trạm. Chỉ đọc, không cần đăng nhập. */
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
@Tag(name = "Fields", description = "Hồ sơ ruộng dùng chung, không cần đăng nhập")
public class SowingCalendarController {

    private final SowingCalendarService sowingService;

    @GetMapping("/sowing-calendar")
    @Operation(summary = "Thử từng ngày gieo 01/09 → 28/02 trên các mùa khô đã qua của trạm: mấy năm trổ gặp mặn, năng suất giảm bao nhiêu; 204 khi cây không chia giai đoạn")
    public ResponseEntity<SowingCalendar> calendar(@RequestParam Long stationId, @RequestParam String cropCode,
                                                   @RequestParam(required = false) Integer varietyDays) {
        return sowingService.calendar(stationId, cropCode, varietyDays)
                .map(ResponseEntity::ok).orElseGet(() -> ResponseEntity.noContent().build());
    }

    @GetMapping("/fields/{id}/sowing-calendar")
    @Operation(summary = "Lịch xuống giống theo trạm, cây và giống của ruộng; 204 khi ruộng không có trạm hoặc không phải lúa")
    public ResponseEntity<SowingCalendar> forField(@PathVariable Long id) {
        return sowingService.forField(id).map(ResponseEntity::ok).orElseGet(() -> ResponseEntity.noContent().build());
    }

    @GetMapping("/stations/{id}/salinity-climatology")
    @Operation(summary = "Mùa mặn thường gặp: trung vị và P90 độ mặn cao nhất trong ngày theo tuần, qua các năm có số đo")
    public ResponseEntity<Climatology> climatology(@PathVariable Long id) {
        return ResponseEntity.ok(sowingService.climatology(id));
    }
}
