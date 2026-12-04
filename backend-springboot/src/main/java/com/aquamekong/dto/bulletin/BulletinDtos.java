package com.aquamekong.dto.bulletin;

import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

/**
 * DTO cho tính năng 8: bản tin HTX (/api/v1/bulletin). Tuyệt đối không chứa tên đăng nhập, email hay vị trí ruộng
 * của chủ tài khoản để link chia sẻ công khai không làm lộ thông tin cá nhân.
 */
public final class BulletinDtos {

    private BulletinDtos() {
    }

    /** Tạo mới hoặc cập nhật cài đặt link chia sẻ bản tin */
    public record ShareRequest(
            @Size(max = 100) String title,
            Boolean showFieldNames) {
    }

    /** Trạng thái link chia sẻ của chủ tài khoản (không bao giờ trả token hay hash) */
    public record ShareStatusDto(
            boolean active,
            Long id,
            String title,
            boolean showFieldNames,
            OffsetDateTime createdAt) {
    }

    /** Kết quả khi tạo link chia sẻ mới: {@code token} chỉ trả về một lần duy nhất lúc tạo */
    public record ShareCreatedDto(
            Long id,
            String token,
            String title,
            boolean showFieldNames,
            OffsetDateTime createdAt) {
    }

    /** Bản tin 7 ngày gom theo trạm đang theo dõi */
    public record BulletinDto(
            String title,
            OffsetDateTime generatedAt,
            LocalDate fromDate,
            LocalDate untilDate,
            boolean showFieldNames,
            boolean hasFertilizerAdvice,
            BulletinSummary summary,
            List<BulletinStation> stations) {
    }

    /** Tóm tắt nhanh đầu bản tin */
    public record BulletinSummary(
            String overallVerdict,
            int stationCount,
            int rowCount,
            int attentionCount,
            int delayFertilizerCount,
            List<String> attentionCrops) {
    }

    /** Một trạm trong bản tin, chứa một hoặc nhiều dòng theo dõi (mỗi cây / ruộng một dòng) */
    public record BulletinStation(
            Long stationId,
            String stationName,
            String province,
            Double latestSalinity,
            OffsetDateTime latestMeasuredAt,
            boolean reporting,
            String verdict,
            List<BulletinRow> rows) {
    }

    /** Một dòng cây/ngưỡng trong trạm */
    public record BulletinRow(
            String cropLabel,
            String stageName,
            String fieldName,
            boolean aquaculture,
            double threshold,
            Double minThreshold,
            String verdict,
            String headline,
            String safeDaysText,
            LocalDate fillBy,
            List<String> waterNotes,
            boolean delayFertilizer,
            List<String> fertilizerNotes,
            List<BulletinDay> days) {
    }

    /** Trạng thái một ngày trong lưới 8 ngày (hôm nay .. hôm nay + 7) */
    public record BulletinDay(
            LocalDate date,
            String status,
            Double salinity,
            Double riskSalinity,
            Double threshold,
            Double minThreshold) {
    }
}
