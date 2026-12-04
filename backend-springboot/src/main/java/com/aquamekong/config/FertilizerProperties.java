package com.aquamekong.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Ngưỡng kích hoạt quy tắc phân bón khi nhiễm mặn.
 * <p>
 * Toàn bộ các giá trị mặc định dưới đây là giả định của nhóm phát triển (chưa có nguồn ấn định một con số cố định),
 * tách ra cấu hình để cán bộ khuyến nông điều chỉnh và duyệt trong {@code docs/fertilizer-rules.md}.
 */
@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "app.fertilizer")
public class FertilizerProperties {

    /** Giả định của nhóm: số ngày nước sông ở trạng thái SAFE để rửa mặn trước ngày gợi ý bón lại. */
    private int flushDaysAfterSalinity = 1;

    /** Giả định của nhóm: ngưỡng độ mặn (‰) nước sông để khuyên đổi KCl sang K2SO4 (lấy min với ngưỡng giai đoạn nếu chặt hơn). */
    private double swapKclSalinityPpt = 1.0;

    /** Giả định của nhóm: ngưỡng mặn tích luỹ (‰·ngày) kích hoạt khuyến nghị chia nhỏ liều đạm. */
    private double splitNCumulativeThreshold = 5.0;

    /** Giả định của nhóm: số lần chia nhỏ liều đạm khi đất/nước nhiễm mặn. */
    private int splitNParts = 2;

    /** Giả định của nhóm: khoảng cách giữa các lần chia nhỏ đạm (ngày). */
    private int splitNGapDays = 7;

    /** Giả định của nhóm: ngưỡng mặn tích luỹ (‰·ngày) kích hoạt khuyến nghị bổ sung thạch cao / canxi và đổi KCl. */
    private double gypsumCumulativeThreshold = 10.0;

    /** Liều thạch cao tham khảo ĐBSCL cho đất mặn nhẹ đến trung bình (kg/ha, qua trích dẫn hướng dẫn cải tạo đất mặn). */
    private double gypsumMinKgHa = 300.0;

    /** Cận trên liều thạch cao tham khảo ĐBSCL cho đất mặn nhẹ đến trung bình (kg/ha). */
    private double gypsumMaxKgHa = 500.0;

    /** Giả định của nhóm: ngưỡng mặn tích luỹ (‰·ngày) kích hoạt khuyến nghị tăng phân hữu cơ hoặc humic phục hồi rễ. */
    private double organicCumulativeThreshold = 5.0;

    /** Khởi tạo cấu hình mặc định cho unit test không chạy Spring. */
    public static FertilizerProperties defaults() {
        return new FertilizerProperties();
    }
}
