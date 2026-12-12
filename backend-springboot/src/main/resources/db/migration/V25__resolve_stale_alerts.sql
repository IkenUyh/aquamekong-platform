-- Trước khi AlertService tự đóng cảnh báo, cảnh báo chỉ đóng khi có người bấm "Đã xử lý", nên nhiều cảnh báo
-- vẫn "Đang mở" hàng chục ngày dù độ mặn đã xuống rất thấp. Đóng một lần những cảnh báo mà số đo mới nhất
-- của trạm (sau lúc kích hoạt) đã về phía an toàn cách ngưỡng ít nhất 10%, cùng quy tắc với AlertService.cleared.
WITH stale AS (
    SELECT a.id, latest.recorded_at
    FROM alerts a
    JOIN alert_rules r ON r.id = a.rule_id
    CROSS JOIN LATERAL (
        SELECT m.value, m.recorded_at
        FROM measurements m
        WHERE m.station_id = a.station_id
          AND m.metric_type = a.metric_type
        ORDER BY m.recorded_at DESC
        LIMIT 1
    ) latest
    WHERE a.status IN ('ACTIVE', 'ACKNOWLEDGED')
      AND latest.recorded_at > a.triggered_at
      AND (
          (r.operator IN ('>', '>=') AND latest.value <= r.threshold - ABS(r.threshold) * 0.1)
       OR (r.operator IN ('<', '<=') AND latest.value >= r.threshold + ABS(r.threshold) * 0.1)
      )
)
UPDATE alerts
SET status = 'RESOLVED',
    resolved_at = stale.recorded_at
FROM stale
WHERE alerts.id = stale.id;
