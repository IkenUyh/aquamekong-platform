"""
Tạo/cập nhật trạm từ file dữ liệu, kèm device CRAWLER và 3 sensor như Flyway V3,
để số đo nạp vào gắn được với sensor (measurements.sensor_id là NOT NULL).
"""

import csv
from pathlib import Path

import pandas as pd
from sqlalchemy import text

DEFAULT_RIVER = "Chưa phân loại"

# Trạm RYNAN đã loại vì dữ liệu kém cho việc train (chỉ đo mực nước, ngừng gửi số liệu, khoảng trống dài).
# Không tạo lại khi nạp file, và bị xoá như trạm demo. Lý do từng trạm ghi trong file CSV.
EXCLUDED_STATIONS_FILE = Path(__file__).with_name("excluded_stations.csv")
with EXCLUDED_STATIONS_FILE.open(encoding="utf-8") as f:
    EXCLUDED_STATION_CODES = frozenset(row["code"] for row in csv.DictReader(f))

# Trạm demo seed ở Flyway V2 (số đo giả), bị xoá khi nạp dữ liệu trạm thật
DEMO_STATION_CODES = ("CT-001", "MT-001", "BT-001", "TV-001", "ST-001", "CM-001")

_UPSERT_STATION = text("""
    INSERT INTO stations (code, name, location, river_id, status)
    VALUES (:code, :name, ST_SetSRID(ST_MakePoint(:lon, :lat), 4326), :river_id, 'ACTIVE')
    ON CONFLICT (code) DO UPDATE
       SET name = EXCLUDED.name, location = EXCLUDED.location, updated_at = NOW()
""")

# Giống V3__crawler_sensors.sql: idempotent nhờ ON CONFLICT
_CRAWLER_DEVICES = text("""
    INSERT INTO devices (station_id, device_code, name, device_type, manufacturer, status, installed_at)
    SELECT s.id, 'CRAWLER-' || s.code, 'Data Crawler ' || s.name, 'CRAWLER', 'AquaMekong', 'ONLINE', NOW()
    FROM stations s
    ON CONFLICT (device_code) DO NOTHING
""")

_CRAWLER_SENSORS = text("""
    INSERT INTO sensors (device_id, sensor_code, name, metric_type, unit, status)
    SELECT d.id, 'CRW-' || s.code || '-' || m.suffix, m.label || ' (crawler) ' || s.code, m.metric_type, m.unit, 'ACTIVE'
    FROM devices d
    JOIN stations s ON s.id = d.station_id
    CROSS JOIN (VALUES
        ('salinity',    'SAL', 'Độ mặn',   '‰'),
        ('water_level', 'WL',  'Mực nước', 'm'),
        ('flow_rate',   'FR',  'Lưu lượng', 'm³/s')
    ) AS m(metric_type, suffix, label, unit)
    WHERE d.device_type = 'CRAWLER'
    ON CONFLICT (sensor_code) DO NOTHING
""")


# Như Flyway V11: tỉnh chứa trạm, hoặc tỉnh gần nhất trong ~5 km (trạm ven biển, cửa sông).
# Chỉ trạm chưa có tỉnh, để không ghi đè tỉnh admin đã sửa.
_ASSIGN_PROVINCES = text("""
    UPDATE stations s
    SET province = (
        SELECT p.name FROM provinces p
        WHERE ST_DWithin(p.geom, s.location, 0.05)
        ORDER BY ST_Distance(p.geom, s.location)
        LIMIT 1
    )
    WHERE s.code = ANY(:codes) AND s.province IS NULL
""")


# Cùng ngưỡng với backend classifySalinity và frontend utils/salinity.ts
SALINITY_THRESHOLD = 4.0

_DEFAULT_ALERT_RULES = text("""
    INSERT INTO alert_rules (station_id, metric_type, operator, threshold, severity)
    SELECT s.id, 'salinity', '>', :threshold, 'HIGH'
    FROM stations s
    WHERE s.code = ANY(:codes)
      AND NOT EXISTS (SELECT 1 FROM alert_rules r WHERE r.station_id = s.id AND r.metric_type = 'salinity')
""")


def _river_id(conn) -> int:
    conn.execute(
        text("INSERT INTO rivers (name, description) VALUES (:name, :desc) ON CONFLICT (name) DO NOTHING"),
        {"name": DEFAULT_RIVER, "desc": "Trạm nạp từ dữ liệu RYNAN, chưa gán sông"},
    )
    return conn.execute(text("SELECT id FROM rivers WHERE name = :name"), {"name": DEFAULT_RIVER}).scalar_one()


def upsert_stations(conn, stations: pd.DataFrame, create: bool = True, salinity_codes=None) -> int:
    """
    Trả về số trạm được tạo/cập nhật. Trạm thiếu toạ độ chỉ dùng được nếu đã có trong DB.
    create=False: chỉ cập nhật trạm đã có, bỏ qua trạm mới.
    salinity_codes: nếu có, chỉ tạo trạm mới nằm trong đó (trạm có số đo mặn); trạm chỉ đo mực nước
    không dùng được cho dự báo mặn. Trạm trong EXCLUDED_STATION_CODES không bao giờ được tạo/cập nhật.
    """
    # Xoá trước khi nạp: trạm demo chỉ có số đo giả, trạm loại có dữ liệu kém (CASCADE số đo, rule, cảnh báo, dự báo)
    conn.execute(text("DELETE FROM stations WHERE code = ANY(:codes)"),
                 {"codes": list(DEMO_STATION_CODES) + sorted(EXCLUDED_STATION_CODES)})

    located = stations.dropna(subset=["latitude", "longitude"])
    located = located[~located["station_code"].isin(EXCLUDED_STATION_CODES)]
    if located.empty:
        return 0

    codes = located["station_code"].tolist()
    existing = set(conn.execute(text("SELECT code FROM stations WHERE code = ANY(:codes)"), {"codes": codes}).scalars())
    known = located["station_code"].isin(existing)
    if not create:
        keep = known
    elif salinity_codes is not None:
        keep = known | located["station_code"].isin(salinity_codes)
    else:
        keep = None
    if keep is not None:
        located = located[keep]
        if located.empty:
            return 0
        codes = located["station_code"].tolist()

    river_id = _river_id(conn)
    conn.execute(_UPSERT_STATION, [
        {
            "code": row.station_code,
            "name": row.station_name if isinstance(row.station_name, str) and row.station_name else row.station_code,
            "lat": float(row.latitude),
            "lon": float(row.longitude),
            "river_id": river_id,
        }
        for row in located.itertuples(index=False)
    ])
    conn.execute(_CRAWLER_DEVICES)
    conn.execute(_CRAWLER_SENSORS)
    # Bảng provinces do Flyway V11 tạo; backend cũ chưa có thì bỏ qua, trạm để trống tỉnh như trước
    if conn.execute(text("SELECT to_regclass('provinces') IS NOT NULL")).scalar():
        conn.execute(_ASSIGN_PROVINCES, {"codes": codes})
    # Rule mặc định chỉ cho trạm mới tạo, để không tạo lại rule admin đã xoá
    new_codes = [c for c in codes if c not in existing]
    if new_codes:
        conn.execute(_DEFAULT_ALERT_RULES, {"codes": new_codes, "threshold": SALINITY_THRESHOLD})
    return len(located)
