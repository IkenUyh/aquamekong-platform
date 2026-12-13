-- ============================================================
-- AquaMekong: DỮ LIỆU MẪU cho demo khách hàng doanh nghiệp sầu riêng (Bến Tre cũ)
-- ============================================================
-- Không phải migration Flyway: chỉ chạy tay trên DB demo, không tự vào production.
--
-- Tạo một tài khoản doanh nghiệp mẫu (tên giả) và các hộ sầu riêng (hồ sơ ruộng của tài khoản đó):
--   - 5 hộ quanh trạm Phà Cổ Chiên - MCN - BT (Mỏ Cày Nam)
--   - 3 hộ quanh trạm Thành Thành Công - GT - BT (Giồng Trôm)
-- Mỗi hộ có một theo dõi trạm với ngưỡng sầu riêng trong crop_stages (0,5‰), giống như khi khai ruộng trên app.
-- Năng suất, giá bán, diện tích, thể tích mương vườn đều là số giả định cho demo.
--
-- Chạy lại được: xoá tài khoản mẫu và các hộ của nó rồi tạo lại.
--
-- Cách chạy (Docker local), mật khẩu đăng nhập của tài khoản mẫu truyền qua biến demo_password:
--   docker exec -i aquamekong-postgres psql -U aquamekong -d aquamekong -v ON_ERROR_STOP=1 \
--     -v demo_password='...' < scripts/demo/seed-sau-rieng-ben-tre.sql
--
-- Gỡ dữ liệu mẫu: chạy với -v only_remove=1

\set ON_ERROR_STOP on
\if :{?only_remove}
\else
  \set only_remove 0
\endif
\if :only_remove
\else
  \if :{?demo_password}
  \else
    \echo 'Thiếu biến demo_password (mật khẩu đăng nhập của tài khoản mẫu): thêm -v demo_password=...'
    \quit
  \endif
\endif

BEGIN;

-- Gỡ bản cũ. field_profiles.user_id là ON DELETE SET NULL nên phải xoá ruộng trước, không thì ruộng mẫu thành ruộng khách.
DELETE FROM field_profiles WHERE user_id IN (SELECT id FROM users WHERE username = 'dn_sau_rieng_mau');
DELETE FROM users WHERE username = 'dn_sau_rieng_mau';

\if :only_remove
COMMIT;
\echo 'Đã gỡ dữ liệu mẫu sầu riêng.'
\quit
\endif

-- Băm mật khẩu kiểu BCrypt ($2a$) như BCryptPasswordEncoder của backend
CREATE EXTENSION IF NOT EXISTS pgcrypto;

INSERT INTO users (username, email, password_hash, full_name, status)
VALUES ('dn_sau_rieng_mau', 'dn-sau-rieng-mau@aquamekong.local', crypt(:'demo_password', gen_salt('bf', 10)),
        'Công ty Sầu riêng Cổ Chiên (dữ liệu mẫu)', 'ACTIVE');

INSERT INTO user_roles (user_id, role_id)
SELECT u.id, r.id FROM users u, roles r
WHERE u.username = 'dn_sau_rieng_mau' AND r.name = 'ROLE_USER';

-- Các hộ trong vùng trồng. Tên field_profiles tối đa 60 ký tự.
CREATE TEMP TABLE demo_fields (name TEXT, station_code TEXT, variety TEXT, planted_on DATE,
                               area_ha DOUBLE PRECISION, pond_m3 DOUBLE PRECISION, yield_t_ha DOUBLE PRECISION) ON COMMIT DROP;
INSERT INTO demo_fields VALUES
    -- Phà Cổ Chiên - MCN - BT
    ('Hộ 01 · Mỏ Cày Nam (mẫu)',  'L1119R2M001N001', 'Ri6',      '2018-06-15', 2.5, 800, 16),
    ('Hộ 02 · Mỏ Cày Nam (mẫu)',  'L1119R2M001N001', 'Monthong', '2019-05-20', 1.8, 500, 14),
    ('Hộ 03 · Mỏ Cày Nam (mẫu)',  'L1119R2M001N001', 'Ri6',      '2020-07-01', 1.2, 350, 12),
    ('Hộ 04 · Mỏ Cày Nam (mẫu)',  'L1119R2M001N001', 'Ri6',      '2017-04-10', 3.0, 900, 18),
    ('Hộ 05 · Mỏ Cày Nam (mẫu)',  'L1119R2M001N001', 'Monthong', '2021-06-05', 0.8, 250, 10),
    -- Thành Thành Công - GT - BT
    ('Hộ 06 · Giồng Trôm (mẫu)',  'L1250R1M001N001', 'Ri6',      '2019-08-12', 1.5, 450, 15),
    ('Hộ 07 · Giồng Trôm (mẫu)',  'L1250R1M001N001', 'Monthong', '2018-05-25', 2.2, 650, 15),
    ('Hộ 08 · Giồng Trôm (mẫu)',  'L1250R1M001N001', 'Ri6',      '2020-06-18', 1.0, 300, 12);

-- Báo lỗi rõ nếu thiếu trạm hay cây (DB chưa nạp danh sách trạm)
DO $$
BEGIN
    IF (SELECT COUNT(DISTINCT s.code) FROM stations s WHERE s.code IN ('L1119R2M001N001', 'L1250R1M001N001')) < 2 THEN
        RAISE EXCEPTION 'Chưa có trạm Phà Cổ Chiên (L1119R2M001N001) hoặc Thành Thành Công (L1250R1M001N001) trong bảng stations';
    END IF;
    IF NOT EXISTS (SELECT 1 FROM crops c JOIN crop_stages cs ON cs.crop_id = c.id
                   WHERE c.code = 'sau_rieng' AND cs.max_salinity IS NOT NULL) THEN
        RAISE EXCEPTION 'Chưa có cây sầu riêng với ngưỡng mặn (migration V14/V16)';
    END IF;
END $$;

INSERT INTO field_profiles (user_id, name, station_id, crop_id, variety, variety_days, planted_on, area_ha,
                            has_pond, pond_volume_m3, yield_t_ha, price_vnd_kg)
SELECT u.id, f.name, s.id, c.id, f.variety, NULL, f.planted_on, f.area_ha, TRUE, f.pond_m3, f.yield_t_ha, 70000
FROM demo_fields f
JOIN stations s ON s.code = f.station_code
CROSS JOIN (SELECT id FROM users WHERE username = 'dn_sau_rieng_mau') u
CROSS JOIN (SELECT id FROM crops WHERE code = 'sau_rieng') c;

-- Theo dõi trạm cho từng hộ, như StationWatchService.syncFieldWatch tạo khi khai ruộng.
-- Sầu riêng có một giai đoạn (cả năm) nên lấy ngưỡng của giai đoạn đó.
-- forecast_exceeding ước theo lượt dự báo mới nhất (giống findLatestRunByStationId); job buổi sáng tính lại đầy đủ.
INSERT INTO station_watches (user_id, station_id, threshold, crop, forecast_exceeding, field_profile_id)
SELECT fp.user_id, fp.station_id, cs.max_salinity, c.name,
       COALESCE((SELECT MAX(fc.predicted_salinity) > cs.max_salinity
                 FROM salinity_forecasts fc
                 WHERE fc.station_id = fp.station_id
                   AND fc.run_id = (SELECT MAX(run_id) FROM salinity_forecasts WHERE station_id = fp.station_id)), FALSE),
       fp.id
FROM field_profiles fp
JOIN users u ON u.id = fp.user_id AND u.username = 'dn_sau_rieng_mau'
JOIN crops c ON c.id = fp.crop_id
JOIN crop_stages cs ON cs.crop_id = c.id AND cs.stage_order = 1;

COMMIT;

SELECT fp.name AS ho, s.name AS tram, fp.variety AS giong, fp.area_ha AS ha, w.threshold AS nguong,
       w.forecast_exceeding AS du_bao_vuot
FROM field_profiles fp
JOIN users u ON u.id = fp.user_id AND u.username = 'dn_sau_rieng_mau'
JOIN stations s ON s.id = fp.station_id
JOIN station_watches w ON w.field_profile_id = fp.id
ORDER BY fp.name;
