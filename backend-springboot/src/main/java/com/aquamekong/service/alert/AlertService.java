package com.aquamekong.service.alert;

import com.aquamekong.dto.alert.AlertDto;
import com.aquamekong.dto.alert.AlertRuleDto;
import com.aquamekong.dto.telemetry.MeasurementDto;
import com.aquamekong.entity.alert.Alert;
import com.aquamekong.entity.alert.AlertRule;
import com.aquamekong.entity.enums.AlertSeverity;
import com.aquamekong.entity.enums.AlertStatus;
import com.aquamekong.entity.station.Station;
import com.aquamekong.repository.alert.AlertRepository;
import com.aquamekong.repository.alert.AlertRuleRepository;
import com.aquamekong.repository.station.StationRepository;
import com.aquamekong.service.push.AlertCreatedEvent;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class AlertService {

    /** Cảnh báo chưa xử lý xong */
    public static final List<AlertStatus> OPEN_STATUSES = List.of(AlertStatus.ACTIVE, AlertStatus.ACKNOWLEDGED);

    /**
     * Biên trễ (hysteresis) để tự đóng cảnh báo: số đo phải về phía an toàn cách ngưỡng ít nhất 10% ngưỡng,
     * để giá trị dao động quanh ngưỡng không đóng rồi mở lại (và đẩy thông báo) liên tục.
     */
    static final double RESOLVE_MARGIN_RATIO = 0.1;

    private final AlertRuleRepository alertRuleRepository;
    private final AlertRepository alertRepository;
    private final StationRepository stationRepository;
    private final ApplicationEventPublisher eventPublisher;

    @Transactional(readOnly = true)
    public List<AlertRuleDto> getAllRules() {
        return alertRuleRepository.findAll().stream()
                .map(this::toRuleDto)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<AlertRuleDto> getRulesByStationId(Long stationId) {
        return alertRuleRepository.findByStationId(stationId).stream()
                .map(this::toRuleDto)
                .collect(Collectors.toList());
    }

    @Transactional
    public AlertRuleDto saveRule(AlertRuleDto dto) {
        Station station = stationRepository.findById(dto.getStationId())
                .orElseThrow(() -> new IllegalArgumentException("Station không tồn tại với ID: " + dto.getStationId()));

        AlertRule rule = AlertRule.builder()
                .id(dto.getId())
                .station(station)
                .metricType(dto.getMetricType())
                .operator(dto.getOperator() != null ? dto.getOperator() : ">")
                .threshold(dto.getThreshold())
                .severity(dto.getSeverity() != null ? dto.getSeverity() : AlertSeverity.MEDIUM)
                .isActive(dto.getIsActive() != null ? dto.getIsActive() : true)
                .build();

        AlertRule saved = alertRuleRepository.save(rule);
        return toRuleDto(saved);
    }

    @Transactional
    public void deleteRule(Long ruleId) {
        alertRuleRepository.deleteById(ruleId);
    }

    @Transactional(readOnly = true)
    public List<AlertDto> getAllAlerts(int limit) {
        return alertRepository.findAllByOrderByTriggeredAtDesc(PageRequest.of(0, Math.max(1, Math.min(limit, 1000)))).stream()
                .map(this::toAlertDto)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<AlertDto> getAlertsByStationId(Long stationId) {
        return alertRepository.findByStationIdOrderByTriggeredAtDesc(stationId).stream()
                .map(this::toAlertDto)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<AlertDto> getAlertsByStatus(AlertStatus status) {
        return alertRepository.findByStatusOrderByTriggeredAtDesc(status).stream()
                .map(this::toAlertDto)
                .collect(Collectors.toList());
    }

    @Transactional
    public AlertDto updateAlertStatus(Long alertId, AlertStatus status) {
        Alert alert = alertRepository.findById(alertId)
                .orElseThrow(() -> new EntityNotFoundException("Alert không tồn tại với ID: " + alertId));

        alert.setStatus(status);
        // Mở lại cảnh báo đã xử lý thì xoá thời điểm xử lý cũ
        alert.setResolvedAt(status == AlertStatus.RESOLVED ? OffsetDateTime.now() : null);

        Alert saved = alertRepository.save(alert);
        return toAlertDto(saved);
    }

    @Transactional
    public void evaluateMeasurement(MeasurementDto measurement) {
        if (measurement == null || measurement.getStationId() == null) return;

        List<AlertRule> rules = alertRuleRepository.findByStationIdAndMetricTypeAndIsActiveTrue(
                measurement.getStationId(), measurement.getMetricType()
        );

        for (AlertRule rule : rules) {
            boolean triggered = false;
            double val = measurement.getValue();
            double thresh = rule.getThreshold();

            switch (rule.getOperator()) {
                case ">" -> triggered = val > thresh;
                case ">=" -> triggered = val >= thresh;
                case "<" -> triggered = val < thresh;
                case "<=" -> triggered = val <= thresh;
                case "==" -> triggered = val == thresh;
            }

            OffsetDateTime recordedAt = measurement.getRecordedAt() != null ? measurement.getRecordedAt() : OffsetDateTime.now();
            if (!triggered && cleared(rule.getOperator(), val, thresh)) {
                resolveOpenAlerts(rule, recordedAt);
                continue;
            }

            // Rule đang có cảnh báo chưa xử lý (ACTIVE/ACKNOWLEDGED) thì không tạo thêm (tránh spam mỗi lần đo)
            if (triggered && !alertRepository.existsByRuleIdAndStatusIn(rule.getId(), OPEN_STATUSES)) {
                Alert alert = Alert.builder()
                        .station(rule.getStation())
                        .rule(rule)
                        .metricType(measurement.getMetricType())
                        .value(val)
                        .threshold(thresh)
                        .severity(rule.getSeverity())
                        .status(AlertStatus.ACTIVE)
                        .triggeredAt(recordedAt)
                        .build();

                Alert saved = alertRepository.save(alert);
                // Thông báo đẩy được gửi sau khi transaction commit (PushService)
                eventPublisher.publishEvent(new AlertCreatedEvent(saved.getId(), rule.getStation().getId(), rule.getStation().getName(),
                        saved.getMetricType(), rule.getOperator(), val, thresh, saved.getSeverity()));
            }
        }
    }

    /** Số đo đã về hẳn phía an toàn của ngưỡng (có biên trễ); "==" không có phía an toàn rõ nên chỉ cần khác ngưỡng */
    static boolean cleared(String operator, double val, double thresh) {
        double margin = Math.abs(thresh) * RESOLVE_MARGIN_RATIO;
        return switch (operator) {
            case ">", ">=" -> val <= thresh - margin;
            case "<", "<=" -> val >= thresh + margin;
            case "==" -> val != thresh;
            default -> false;
        };
    }

    /**
     * Đóng cảnh báo còn mở của rule khi số đo đã an toàn. Chỉ xét số đo sau lúc cảnh báo kích hoạt,
     * để một số đo cũ về muộn không đóng cảnh báo mới hơn nó.
     */
    private void resolveOpenAlerts(AlertRule rule, OffsetDateTime recordedAt) {
        for (Alert alert : alertRepository.findByRuleIdAndStatusIn(rule.getId(), OPEN_STATUSES)) {
            if (alert.getTriggeredAt() != null && !recordedAt.isAfter(alert.getTriggeredAt())) continue;
            alert.setStatus(AlertStatus.RESOLVED);
            alert.setResolvedAt(recordedAt);
            alertRepository.save(alert);
        }
    }

    public AlertRuleDto toRuleDto(AlertRule entity) {
        if (entity == null) return null;
        return AlertRuleDto.builder()
                .id(entity.getId())
                .stationId(entity.getStation() != null ? entity.getStation().getId() : null)
                .stationCode(entity.getStation() != null ? entity.getStation().getCode() : null)
                .stationName(entity.getStation() != null ? entity.getStation().getName() : null)
                .metricType(entity.getMetricType())
                .operator(entity.getOperator())
                .threshold(entity.getThreshold())
                .severity(entity.getSeverity())
                .isActive(entity.getIsActive())
                .createdAt(entity.getCreatedAt())
                .updatedAt(entity.getUpdatedAt())
                .build();
    }

    public AlertDto toAlertDto(Alert entity) {
        if (entity == null) return null;
        return AlertDto.builder()
                .id(entity.getId())
                .stationId(entity.getStation() != null ? entity.getStation().getId() : null)
                .stationCode(entity.getStation() != null ? entity.getStation().getCode() : null)
                .stationName(entity.getStation() != null ? entity.getStation().getName() : null)
                .province(entity.getStation() != null ? entity.getStation().getProvince() : null)
                .ruleId(entity.getRule() != null ? entity.getRule().getId() : null)
                .metricType(entity.getMetricType())
                .value(entity.getValue())
                .threshold(entity.getThreshold())
                .severity(entity.getSeverity())
                .status(entity.getStatus())
                .triggeredAt(entity.getTriggeredAt())
                .resolvedAt(entity.getResolvedAt())
                .createdAt(entity.getCreatedAt())
                .build();
    }
}
