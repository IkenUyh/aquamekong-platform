package com.aquamekong.service.field;

import com.aquamekong.dto.field.SowingDtos;
import com.aquamekong.dto.field.SowingDtos.Climatology;
import com.aquamekong.entity.crop.Crop;
import com.aquamekong.entity.field.FieldProfile;
import com.aquamekong.entity.station.Station;
import com.aquamekong.repository.crop.CropRepository;
import com.aquamekong.repository.field.FieldProfileRepository;
import com.aquamekong.repository.station.StationRepository;
import com.aquamekong.service.crop.CropStages;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Đọc toàn bộ lịch sử độ mặn cao nhất mỗi ngày của trạm (~1.900 ngày), rồi tính mùa mặn theo tuần
 * ({@link SalinityClimatology}) hoặc lịch xuống giống ({@link SowingCalendar}). Không cache: một truy vấn gộp theo ngày.
 */
@Service
@RequiredArgsConstructor
public class SowingCalendarService {

    private static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    /** Trước mọi số đo của hệ thống: đọc cả lịch sử */
    private static final LocalDate HISTORY_START = LocalDate.of(2000, 1, 1);

    private final StationRepository stationRepository;
    private final CropRepository cropRepository;
    private final FieldProfileRepository fieldRepository;
    private final SalinityExposureService exposureService;

    @Transactional(readOnly = true)
    public Climatology climatology(Long stationId) {
        Station station = station(stationId);
        Map<LocalDate, Double> daily = history(stationId);
        List<Integer> seasons = SalinityClimatology.usableDrySeasons(daily);
        return new Climatology(station.getId(), station.getName(), SalinityClimatology.weeks(daily), seasons.size(),
                seasons, daily.keySet().stream().min(LocalDate::compareTo).orElse(null),
                daily.keySet().stream().max(LocalDate::compareTo).orElse(null));
    }

    /** Rỗng khi cây không chia giai đoạn (chỉ lúa có lịch gieo) */
    @Transactional(readOnly = true)
    public Optional<SowingDtos.SowingCalendar> calendar(Long stationId, String cropCode, Integer varietyDays) {
        if (varietyDays != null && (varietyDays < 1 || varietyDays > QuickPlanService.MAX_VARIETY_DAYS)) {
            throw new IllegalArgumentException("Số ngày của giống phải từ 1 tới " + QuickPlanService.MAX_VARIETY_DAYS);
        }
        Station station = station(stationId);
        String code = cropCode == null ? "" : cropCode.trim();
        Crop crop = cropRepository.findByCode(code)
                .orElseThrow(() -> new IllegalArgumentException("Không có loại cây: " + cropCode));
        if (!staged(crop)) return Optional.empty();
        if (varietyDays == null) throw new IllegalArgumentException("Cần số ngày của giống để tính lịch gieo");
        // Ngày gieo chỉ để qua bước kiểm tra; lịch thử mọi ngày gieo
        FieldProfileService.validateSchedule(crop, LocalDate.now(ZONE), varietyDays);
        return Optional.of(compute(station, crop, varietyDays));
    }

    /** Theo cây, giống và trạm của ruộng; rỗng khi ruộng không có trạm, không phải lúa hoặc thiếu số ngày giống */
    @Transactional(readOnly = true)
    public Optional<SowingDtos.SowingCalendar> forField(Long fieldId) {
        FieldProfile field = fieldRepository.findById(fieldId)
                .orElseThrow(() -> new EntityNotFoundException("Không tìm thấy ruộng: " + fieldId));
        Integer days = field.getVarietyDays();
        if (field.getStation() == null || !staged(field.getCrop()) || days == null
                || days <= CropStages.fixedDays(field.getCrop().getStages())) {
            return Optional.empty();
        }
        return Optional.of(compute(field.getStation(), field.getCrop(), days));
    }

    private SowingDtos.SowingCalendar compute(Station station, Crop crop, int varietyDays) {
        return SowingCalendar.calendar(station.getId(), station.getName(), crop, varietyDays, history(station.getId()),
                LocalDate.now(ZONE));
    }

    private static boolean staged(Crop crop) {
        return crop.getCategory() == Crop.Category.CROP && CropStages.needsSchedule(crop.getStages());
    }

    private Map<LocalDate, Double> history(Long stationId) {
        return exposureService.dailyMax(stationId, HISTORY_START, LocalDate.now(ZONE));
    }

    private Station station(Long stationId) {
        return stationRepository.findById(stationId)
                .orElseThrow(() -> new EntityNotFoundException("Không tìm thấy trạm: " + stationId));
    }
}
