package com.aquamekong.dto.field;

import java.time.LocalDate;
import java.util.List;

/** DTO cho lịch xuống giống né mặn và mùa mặn thường gặp theo tuần, tính từ lịch sử số đo của trạm. */
public final class SowingDtos {

    private SowingDtos() {
    }

    /**
     * @param week  tuần thứ mấy trong năm (1–52, tuần 52 gộp cả ngày 31/12)
     * @param from  ngày đầu tuần (theo năm không nhuận; chỉ dùng ngày/tháng)
     * @param years số năm có số đo trong tuần này
     */
    public record WeekStat(int week, LocalDate from, double median, double p90, int years) {
    }

    /** @param seasons các mùa khô đủ số đo (năm kết thúc mùa, vd. 2022 = 12/2021 – 5/2022) */
    public record Climatology(Long stationId, String stationName, List<WeekStat> weeks, int seasonsAvailable,
                              List<Integer> seasons, LocalDate firstDate, LocalDate lastDate) {
    }

    /**
     * Một ngày gieo thử trên từng năm lịch sử. Các ngày dưới đây là của vụ sắp tới (chỉ dùng ngày/tháng).
     *
     * @param yearsExceeded    số năm có ngày trong giai đoạn nhạy (làm đòng – trổ) mặn hơn ngưỡng của giai đoạn đó
     * @param medianLossPercent % năng suất có thể giảm (FAO 29), trung vị qua các năm; null khi cây không có số FAO
     * @param maxSalinity      độ mặn cao nhất trong giai đoạn nhạy, qua mọi năm đã tính (‰)
     */
    public record Candidate(LocalDate sowOn, LocalDate sensitiveFrom, LocalDate sensitiveTo, LocalDate harvestOn,
                            int yearsEvaluated, int yearsExceeded, Integer medianLossPercent, Integer worstLossPercent,
                            Double maxSalinity) {
    }

    /** Khoảng ngày gieo liền nhau; số năm/% là mức xấu nhất trong khoảng */
    public record Window(LocalDate from, LocalDate to, int yearsExceeded, int yearsEvaluated, Integer medianLossPercent) {
    }

    /**
     * @param status SUGGEST (có khoảng nên gieo), NO_SAFE_DATE (ngày nào cũng gặp mặn mọi năm),
     *               NONE_EXCEEDED (chưa năm nào vượt ngưỡng), INSUFFICIENT_DATA (dưới 3 mùa khô đủ số đo)
     */
    public record SowingCalendar(String status, Long stationId, String stationName, String cropCode, int varietyDays,
                                 String sensitiveStage, Double sensitiveThreshold, List<Integer> seasons,
                                 List<Candidate> candidates, List<Window> sow, Window avoid) {
    }
}
