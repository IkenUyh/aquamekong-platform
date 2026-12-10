package com.aquamekong.controller.partner;

import com.aquamekong.dto.partner.PartnerDtos.*;
import com.aquamekong.service.partner.PartnerAdminService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Quản trị API key đối tác và webhook (chỉ ROLE_ADMIN). */
@RestController
@RequestMapping("/api/v1/admin/partner-keys")
@RequiredArgsConstructor
@Tag(name = "Partner Admin", description = "Cấp, thu hồi API key đối tác, xem lượt dùng và quản lý webhook (ADMIN)")
public class PartnerAdminController {

    private final PartnerAdminService adminService;

    @GetMapping
    @Operation(summary = "Danh sách API key đối tác kèm thống kê lượt dùng")
    public ResponseEntity<List<PartnerKeyDto>> listKeys() {
        return ResponseEntity.ok(adminService.listKeys());
    }

    @PostMapping
    @Operation(summary = "Cấp API key đối tác mới (khoá thô chỉ trả về một lần)")
    public ResponseEntity<CreateKeyResponse> createKey(
            @Valid @RequestBody CreateKeyRequest request,
            Authentication auth) {
        return ResponseEntity.status(HttpStatus.CREATED).body(adminService.createKey(request, auth.getName()));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Cập nhật gói, hạn mức hoặc thông tin đối tác")
    public ResponseEntity<PartnerKeyDto> updateKey(
            @PathVariable Long id,
            @Valid @RequestBody UpdateKeyRequest request) {
        return ResponseEntity.ok(adminService.updateKey(id, request));
    }

    @PostMapping("/{id}/revoke")
    @Operation(summary = "Thu hồi API key đối tác")
    public ResponseEntity<PartnerKeyDto> revokeKey(@PathVariable Long id) {
        return ResponseEntity.ok(adminService.revokeKey(id));
    }

    @GetMapping("/{id}/usage")
    @Operation(summary = "Lịch sử lượt dùng theo ngày của một API key")
    public ResponseEntity<List<UsageDayDto>> usage(
            @PathVariable Long id,
            @RequestParam(defaultValue = "14") int days) {
        return ResponseEntity.ok(adminService.usage(id, days));
    }

    @GetMapping("/{keyId}/webhooks")
    @Operation(summary = "Danh sách webhook của một API key")
    public ResponseEntity<List<PartnerWebhookDto>> listWebhooks(@PathVariable Long keyId) {
        return ResponseEntity.ok(adminService.listWebhooks(keyId));
    }

    @PostMapping("/{keyId}/webhooks")
    @Operation(summary = "Đăng ký webhook mới cho API key (secret HMAC chỉ trả về một lần)")
    public ResponseEntity<CreateWebhookResponse> createWebhook(
            @PathVariable Long keyId,
            @Valid @RequestBody CreateWebhookRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(adminService.createWebhook(keyId, request));
    }

    @PutMapping("/{keyId}/webhooks/{webhookId}")
    @Operation(summary = "Cập nhật cấu hình webhook")
    public ResponseEntity<PartnerWebhookDto> updateWebhook(
            @PathVariable Long keyId,
            @PathVariable Long webhookId,
            @Valid @RequestBody UpdateWebhookRequest request) {
        return ResponseEntity.ok(adminService.updateWebhook(keyId, webhookId, request));
    }

    @DeleteMapping("/{keyId}/webhooks/{webhookId}")
    @Operation(summary = "Xoá webhook")
    public ResponseEntity<Void> deleteWebhook(@PathVariable Long keyId, @PathVariable Long webhookId) {
        adminService.deleteWebhook(keyId, webhookId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{keyId}/webhooks/{webhookId}/test")
    @Operation(summary = "Gửi sự kiện webhook thử nghiệm có ký HMAC-SHA256")
    public ResponseEntity<WebhookTestResultDto> testWebhook(@PathVariable Long keyId, @PathVariable Long webhookId) {
        return ResponseEntity.ok(adminService.testWebhook(keyId, webhookId));
    }
}

