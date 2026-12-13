package com.aquamekong.dto.forecast;

import java.time.LocalDate;
import java.util.List;

/**
 * Dự báo của trạm chạy lại trên mùa khô hiện tại, đặt cạnh số đo thật: cho những ngày app chưa lưu dự báo (trạm mới
 * thêm, máy chủ không chạy). Mô hình chỉ học số đo tới trainedUntil, nên không thấy đáp án của các ngày này.
 *
 * @param available     false khi ML service chưa học xong hoặc không gọi được
 * @param trainedUntil  ngày cuối của số đo mô hình được học; null khi không có điểm nào
 */
public record RerunDto(boolean available, String modelVersion, LocalDate trainedUntil, List<VerificationPointDto> points) {
}
