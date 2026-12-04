package com.aquamekong.controller.partner;

import com.aquamekong.dto.partner.PartnerDtos.DeveloperConfigDto;
import com.aquamekong.service.partner.PartnerAdminService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Thông tin cấu hình công khai cho trang "Dành cho nhà phát triển". */
@RestController
@RequestMapping("/api/v1/developers")
@RequiredArgsConstructor
@Tag(name = "Developers", description = "Thông tin tài liệu và cấu hình công khai cho nhà phát triển")
public class DeveloperConfigController {

    private final PartnerAdminService adminService;

    @GetMapping("/config")
    @Operation(summary = "Cấu hình Partner API công khai (trạng thái cờ RYNAN, hạn mức ngày CSV, danh sách gói)")
    public ResponseEntity<DeveloperConfigDto> config() {
        return ResponseEntity.ok(adminService.developerConfig());
    }
}

