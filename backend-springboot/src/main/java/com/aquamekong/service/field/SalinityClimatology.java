package com.aquamekong.service.field;

import com.aquamekong.dto.field.SowingDtos.WeekStat;

import java.time.LocalDate;
import java.time.MonthDay;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * Mùa mặn thường gặp của trạm: mỗi tuần trong năm, trung vị và P90 của độ mặn cao nhất trong ngày qua các năm có số đo.
 * Tuần tính theo ngày trong năm của một năm không nhuận (29/02 gộp vào 28/02), tuần 52 gộp cả ngày 31/12, nên tuần
 * nào cũng rơi vào cùng ngày/tháng mọi năm.
 */
public final class SalinityClimatology {

    /** Mùa khô 01/12 – 31/05 (182–183 ngày) đủ số đo khi có ít nhất ngần này ngày */
    static final int MIN_DRY_SEASON_DAYS = 120;
    private static final int REF_YEAR = 2001;

    private SalinityClimatology() {
    }

    public static List<WeekStat> weeks(Map<LocalDate, Double> dailyMax) {
        Map<Integer, List<Double>> values = new TreeMap<>();
        Map<Integer, Set<Integer>> years = new TreeMap<>();
        dailyMax.forEach((day, value) -> {
            if (value == null) return;
            int week = weekOf(day);
            values.computeIfAbsent(week, w -> new ArrayList<>()).add(value);
            years.computeIfAbsent(week, w -> new HashSet<>()).add(day.getYear());
        });
        List<WeekStat> weeks = new ArrayList<>();
        values.forEach((week, list) -> {
            List<Double> sorted = list.stream().sorted().toList();
            weeks.add(new WeekStat(week, LocalDate.ofYearDay(REF_YEAR, (week - 1) * 7 + 1),
                    round2(percentile(sorted, 0.5)), round2(percentile(sorted, 0.9)), years.get(week).size()));
        });
        return weeks;
    }

    static int weekOf(LocalDate day) {
        MonthDay md = MonthDay.from(day);
        if (md.equals(MonthDay.of(2, 29))) md = MonthDay.of(2, 28);
        return Math.min(52, (md.atYear(REF_YEAR).getDayOfYear() - 1) / 7 + 1);
    }

    /** Các mùa khô đủ số đo, ghi bằng năm kết thúc mùa (2022 = 01/12/2021 – 31/05/2022), tăng dần */
    public static List<Integer> usableDrySeasons(Map<LocalDate, Double> dailyMax) {
        if (dailyMax.isEmpty()) return List.of();
        TreeMap<LocalDate, Double> sorted = new TreeMap<>(dailyMax);
        List<Integer> seasons = new ArrayList<>();
        for (int year = sorted.firstKey().getYear(); year <= sorted.lastKey().getYear() + 1; year++) {
            int days = sorted.subMap(LocalDate.of(year - 1, 12, 1), true, LocalDate.of(year, 5, 31), true).size();
            if (days >= MIN_DRY_SEASON_DAYS) seasons.add(year);
        }
        return seasons;
    }

    /** Nội suy tuyến tính giữa hai hạng gần nhất; {@code sorted} tăng dần, không rỗng */
    static double percentile(List<Double> sorted, double q) {
        double pos = (sorted.size() - 1) * q;
        int lo = (int) Math.floor(pos);
        int hi = (int) Math.ceil(pos);
        return sorted.get(lo) + (sorted.get(hi) - sorted.get(lo)) * (pos - lo);
    }

    private static double round2(double v) {
        return Math.round(v * 100) / 100.0;
    }
}
