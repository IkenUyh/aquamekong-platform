package com.aquamekong.service.field;

import com.aquamekong.dto.field.SowingDtos;
import com.aquamekong.dto.field.SowingDtos.Candidate;
import com.aquamekong.dto.field.SowingDtos.WeekStat;
import com.aquamekong.dto.field.SowingDtos.Window;
import com.aquamekong.entity.crop.Crop;
import com.aquamekong.entity.crop.CropStage;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.MonthDay;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import static org.assertj.core.api.Assertions.assertThat;

class SowingCalendarTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 4);

    /** Như V14 + V17; 95 ngày = 30 đẻ nhánh + 35 làm đòng – trổ (ngày 31–65) + 30 chín */
    static Crop rice() {
        Crop crop = Crop.builder().code("lua").name("Lúa").category(Crop.Category.CROP)
                .faoEcw100(2.0).faoEcw90(2.6).faoEcw75(3.4).faoEcw50(4.8).faoSource("FAO 29").build();
        crop.setStages(List.of(
                CropStage.builder().code("ma").name("Mạ").stageOrder(1).maxSalinity(1.0).saltSensitivity(1.5).build(),
                CropStage.builder().code("de_nhanh").name("Đẻ nhánh").stageOrder(2).flexible(true).maxSalinity(4.0).saltSensitivity(1.0).build(),
                CropStage.builder().code("lam_dong_tro").name("Làm đòng – trổ").stageOrder(3).durationDays(35).maxSalinity(4.0).saltSensitivity(1.5).build(),
                CropStage.builder().code("chin").name("Chín").stageOrder(4).durationDays(30).maxSalinity(4.0).saltSensitivity(0.5).build()));
        return crop;
    }

    /** Mỗi ngày từ {@code from} tới hết {@code to}, giá trị theo ngày (null = không có số đo) */
    static Map<LocalDate, Double> history(LocalDate from, LocalDate to, Function<LocalDate, Double> value) {
        Map<LocalDate, Double> daily = new HashMap<>();
        for (LocalDate d = from; !d.isAfter(to); d = d.plusDays(1)) {
            Double v = value.apply(d);
            if (v != null) daily.put(d, v);
        }
        return daily;
    }

    /** Lịch sử như dữ liệu thật: 09/2021 → 08/2026, 5 mùa khô 2022–2026 */
    static Map<LocalDate, Double> history(Function<LocalDate, Double> value) {
        return history(LocalDate.of(2021, 9, 1), LocalDate.of(2026, 8, 31), value);
    }

    private static SowingDtos.SowingCalendar calendar(Map<LocalDate, Double> daily) {
        return SowingCalendar.calendar(7L, "Trạm A", rice(), 95, daily, TODAY);
    }

    private static Candidate candidate(SowingDtos.SowingCalendar cal, int month, int day) {
        return cal.candidates().stream().filter(c -> MonthDay.from(c.sowOn()).equals(MonthDay.of(month, day)))
                .findFirst().orElseThrow();
    }

    @Test
    void candidatesRunEveryFiveDaysFromSeptemberToTheEndOfFebruaryWithoutTheLeapDay() {
        assertThat(SowingCalendar.CANDIDATES).hasSize(37);
        assertThat(SowingCalendar.CANDIDATES.get(0)).isEqualTo(MonthDay.of(9, 1));
        assertThat(SowingCalendar.CANDIDATES.get(36)).isEqualTo(MonthDay.of(2, 28));
        assertThat(SowingCalendar.CANDIDATES).doesNotContain(MonthDay.of(2, 29));
    }

    @Test
    void marchPeakIsAvoided() {
        var cal = calendar(history(d -> d.getMonthValue() == 3 ? 8.0 : 0.5));

        assertThat(cal.status()).isEqualTo(SowingCalendar.SUGGEST);
        assertThat(cal.sensitiveStage()).isEqualTo("Làm đòng – trổ");
        assertThat(cal.sensitiveThreshold()).isEqualTo(4.0);
        assertThat(cal.seasons()).containsExactly(2022, 2023, 2024, 2025, 2026);

        // Gieo 01/10: trổ 31/10 – 04/12, cả 5 năm không gặp mặn
        Candidate october = candidate(cal, 10, 1);
        assertThat(october.yearsEvaluated()).isEqualTo(5);
        assertThat(october.yearsExceeded()).isZero();
        assertThat(october.medianLossPercent()).isZero();
        assertThat(october.sowOn()).isEqualTo(LocalDate.of(2026, 10, 1));
        assertThat(october.sensitiveFrom()).isEqualTo(LocalDate.of(2026, 10, 31));
        assertThat(october.sensitiveTo()).isEqualTo(LocalDate.of(2026, 12, 4));
        assertThat(october.harvestOn()).isEqualTo(LocalDate.of(2027, 1, 3));

        // Gieo 14/01: trổ 13/02 – 19/03, năm nào cũng gặp mặn 8‰
        Candidate january = candidate(cal, 1, 14);
        assertThat(january.yearsExceeded()).isEqualTo(5);
        assertThat(january.maxSalinity()).isEqualTo(8.0);
        assertThat(january.medianLossPercent()).isPositive();

        assertThat(cal.sow()).isNotEmpty().hasSizeLessThanOrEqualTo(2);
        for (Window w : cal.sow()) {
            assertThat(w.yearsExceeded()).isZero();
            assertThat(w.to()).isBefore(LocalDate.of(2026, 12, 26)); // trổ kết thúc trước 01/03
        }
        assertThat(cal.avoid()).isNotNull();
        assertThat(cal.avoid().yearsExceeded()).isEqualTo(5);
        assertThat(cal.avoid().from()).isBeforeOrEqualTo(LocalDate.of(2027, 1, 14));
        assertThat(cal.avoid().to()).isAfterOrEqualTo(LocalDate.of(2027, 1, 14));
    }

    @Test
    void yearWithTooFewReadingsIsSkipped() {
        // Mùa 2023–24 mất 1/4 số ngày (75% < 80%): mùa khô vẫn đủ 120 ngày nhưng vụ gieo trong mùa đó bị bỏ
        LocalDate gapFrom = LocalDate.of(2023, 9, 1);
        LocalDate gapTo = LocalDate.of(2024, 6, 30);
        var cal = calendar(history(d -> !d.isBefore(gapFrom) && !d.isAfter(gapTo) && d.getDayOfYear() % 4 == 0 ? null : 0.5));

        assertThat(cal.seasons()).containsExactly(2022, 2023, 2024, 2025, 2026);
        assertThat(candidate(cal, 10, 1).yearsEvaluated()).isEqualTo(4);
        assertThat(candidate(cal, 1, 14).yearsEvaluated()).isEqualTo(4);
    }

    @Test
    void fewerThanThreeSeasonsGivesNoSuggestion() {
        var cal = calendar(history(LocalDate.of(2024, 9, 1), LocalDate.of(2026, 8, 31), d -> 8.0));

        assertThat(cal.status()).isEqualTo(SowingCalendar.INSUFFICIENT_DATA);
        assertThat(cal.seasons()).containsExactly(2025, 2026);
        assertThat(cal.candidates()).isEmpty();
        assertThat(cal.sow()).isEmpty();
        assertThat(cal.avoid()).isNull();
    }

    @Test
    void leapYearSeasonsAreSimulatedAndTheLeapDayIsNeverACandidate() {
        var cal = SowingCalendar.calendar(7L, "Trạm A", rice(), 95, history(d -> 0.5), LocalDate.of(2027, 12, 1));
        Candidate last = cal.candidates().get(cal.candidates().size() - 1);
        assertThat(last.sowOn()).isEqualTo(LocalDate.of(2028, 2, 28));
        // Gieo 28/02/2024 (qua 29/02) vẫn được tính
        assertThat(last.yearsEvaluated()).isEqualTo(5);
        assertThat(cal.candidates()).noneMatch(c -> MonthDay.from(c.sowOn()).equals(MonthDay.of(2, 29)));
    }

    @Test
    void saltyAllSeasonHasNoSafeDate() {
        var cal = calendar(history(d -> 20.0));
        assertThat(cal.status()).isEqualTo(SowingCalendar.NO_SAFE_DATE);
        assertThat(cal.sow()).isEmpty();
        assertThat(cal.avoid()).isNull();
        assertThat(candidate(cal, 10, 31).yearsExceeded()).isEqualTo(5);
    }

    @Test
    void freshStationNeverExceeds() {
        var cal = calendar(history(d -> 0.5));
        assertThat(cal.status()).isEqualTo(SowingCalendar.NONE_EXCEEDED);
        assertThat(cal.candidates()).allMatch(c -> c.yearsExceeded() == 0 && c.medianLossPercent() == 0);
        assertThat(cal.sow()).isEmpty();
    }

    @Test
    void climatologyGivesMedianAndP90PerWeek() {
        // Tuần 1 (01/01 – 07/01): 3 năm, mỗi năm 1‰, 2‰, 3‰ ... tuỳ năm
        Map<LocalDate, Double> daily = history(LocalDate.of(2022, 1, 1), LocalDate.of(2024, 12, 31),
                d -> (double) (d.getYear() - 2021));
        List<WeekStat> weeks = SalinityClimatology.weeks(daily);

        WeekStat first = weeks.get(0);
        assertThat(first.week()).isEqualTo(1);
        assertThat(first.from()).isEqualTo(LocalDate.of(2001, 1, 1));
        assertThat(first.years()).isEqualTo(3);
        assertThat(first.median()).isEqualTo(2.0);
        assertThat(first.p90()).isEqualTo(3.0);
        assertThat(weeks).hasSize(52);

        assertThat(SalinityClimatology.weekOf(LocalDate.of(2024, 12, 31))).isEqualTo(52);
        assertThat(SalinityClimatology.weekOf(LocalDate.of(2024, 2, 29)))
                .isEqualTo(SalinityClimatology.weekOf(LocalDate.of(2023, 2, 28)));
        // Mùa 2022 có 01/01 – 31/05 (151 ngày) nên đủ; mùa 2025 chỉ có tháng 12
        assertThat(SalinityClimatology.usableDrySeasons(daily)).containsExactly(2022, 2023, 2024);
    }
}
