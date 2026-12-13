package com.aquamekong.controller.bulletin;

import com.aquamekong.dto.bulletin.BulletinDtos.BulletinDto;
import com.aquamekong.dto.bulletin.BulletinDtos.ShareCreatedDto;
import com.aquamekong.dto.bulletin.BulletinDtos.ShareRequest;
import com.aquamekong.dto.bulletin.BulletinDtos.ShareStatusDto;
import com.aquamekong.service.bulletin.BulletinService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

/**
 * Bản tin HTX (/api/v1/bulletin): xem bản tin tổng hợp 7 ngày từ {@code station_watches} của tài khoản, quản lý
 * link chia sẻ chỉ đọc và endpoint công khai {@code /public/{token}} không cần đăng nhập.
 */
@RestController
@RequestMapping("/api/v1/bulletin")
@RequiredArgsConstructor
@Tag(name = "Bản tin vùng nguyên liệu", description = "Tổng hợp 7 ngày theo trạm theo dõi và link chia sẻ chỉ đọc")
public class BulletinController {

    private final BulletinService bulletinService;

    @GetMapping
    @Operation(summary = "Xem bản tin 7 ngày của tài khoản đang đăng nhập")
    public BulletinDto getMyBulletin(
            Authentication auth,
            @RequestParam(required = false) Boolean showFieldNames) {
        return bulletinService.getMyBulletin(auth.getName(), showFieldNames);
    }

    @GetMapping("/share")
    @Operation(summary = "Kiểm tra trạng thái link chia sẻ hiện tại")
    public ShareStatusDto getShareStatus(Authentication auth) {
        return bulletinService.getShareStatus(auth.getName());
    }

    @PostMapping("/share")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Tạo link chia sẻ mới (tự thu hồi link cũ nếu có)")
    public ShareCreatedDto createShare(Authentication auth, @Valid @RequestBody(required = false) ShareRequest request) {
        return bulletinService.createShare(auth.getName(), request);
    }

    @PatchMapping("/share")
    @Operation(summary = "Cập nhật tiêu đề hoặc tuỳ chọn hiện tên ruộng của link đang bật")
    public ShareStatusDto updateShare(Authentication auth, @Valid @RequestBody ShareRequest request) {
        return bulletinService.updateShare(auth.getName(), request);
    }

    @DeleteMapping("/share")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Thu hồi link chia sẻ hiện tại")
    public void revokeShare(Authentication auth) {
        bulletinService.revokeShare(auth.getName());
    }

    @GetMapping("/public/{token}")
    @Operation(summary = "Mở bản tin chỉ đọc bằng link chia sẻ (không cần đăng nhập)")
    public ResponseEntity<BulletinDto> getPublicBulletin(@PathVariable String token) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(bulletinService.getPublicBulletin(token));
    }
}
