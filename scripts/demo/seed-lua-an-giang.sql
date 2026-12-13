-- ============================================================
-- AquaMekong: DỮ LIỆU MẪU cho demo vùng nguyên liệu lúa (An Giang, Kiên Giang cũ)
-- ============================================================
-- Không phải migration Flyway: chỉ chạy tay trên DB demo, không tự vào production.
--
-- Tạo một tài khoản doanh nghiệp mẫu (tên giả) và các cánh đồng lúa của nông dân trong vùng (hồ sơ ruộng của tài khoản):
--   - 5 cánh đồng quanh trạm Cầu Cả Mới Lớn - GQ - KG (Gò Quao)
--   - 3 cánh đồng quanh trạm Phà Thủy Liễu - GQ - KG (Gò Quao)
-- Vụ Đông Xuân 2026–2027: phần lớn đã gieo trong tháng 11/2026, hai cánh đồng định gieo sau ngày chạy script, để thẻ
-- khuyến nghị có cả "lấy nước vào ruộng", "ngưng bơm nước kênh" và "lùi ngày xuống giống".
-- Giống, số ngày của giống, ngày gieo, diện tích, ao đều là số giả định cho demo. Năng suất và giá để trống: app dùng số
-- mặc định của lúa (có nguồn) trong bảng crops.
-- Mỗi cánh đồng có một theo dõi trạm với ngưỡng giai đoạn đẻ nhánh trong crop_stages, giống như khi khai ruộng trên app;
-- job buổi sáng (StationWatchJob) chuyển sang ngưỡng của giai đoạn hiện tại.
--
-- Chạy lại được: xoá tài khoản mẫu và các cánh đồng của nó rồi tạo lại.
--
-- Cách chạy (Docker local), mật khẩu đăng nhập của tài khoản mẫu truyền qua biến demo_password:
--   docker exec -i aquamekong-postgres psql -U aquamekong -d aquamekong -v ON_ERROR_STOP=1 \
--     -v demo_password='...' < scripts/demo/seed-lua-an-giang.sql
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
DELETE FROM field_profiles WHERE user_id IN (SELECT id FROM users WHERE username = 'dn_lua_mau');
DELETE FROM users WHERE username = 'dn_lua_mau';

\if :only_remove
COMMIT;
\echo 'Đã gỡ dữ liệu mẫu lúa.'
\quit
\endif

-- Băm mật khẩu kiểu BCrypt ($2a$) như BCryptPasswordEncoder của backend
CREATE EXTENSION IF NOT EXISTS pgcrypto;

INSERT INTO users (username, email, password_hash, full_name, status)
VALUES ('dn_lua_mau', 'dn-lua-mau@aquamekong.local', crypt(:'demo_password', gen_salt('bf', 10)),
        'Công ty Lúa gạo Gò Quao (dữ liệu mẫu)', 'ACTIVE');

INSERT INTO user_roles (user_id, role_id)
SELECT u.id, r.id FROM users u, roles r
WHERE u.username = 'dn_lua_mau' AND r.name = 'ROLE_USER';

-- Các cánh đồng trong vùng nguyên liệu. Tên field_profiles tối đa 60 ký tự. planted_on tính theo ngày chạy script
-- (số ngày so với hôm nay), để demo luôn có cánh đồng đang đẻ nhánh và cánh đồng chưa gieo.
CREATE TEMP TABLE demo_fields (name TEXT, station_code TEXT, variety TEXT, variety_days INT, sown_days_ago INT,
                               area_ha DOUBLE PRECISION, pond_m3 DOUBLE PRECISION) ON COMMIT DROP;
INSERT INTO demo_fields VALUES
    -- Cầu Cả Mới Lớn - GQ - KG
    ('Cánh đồng 01 · Định Hòa (mẫu)',  'F0139R1M002N008', 'OM5451', 95,  25, 12.0, NULL),
    ('Cánh đồng 02 · Định Hòa (mẫu)',  'F0139R1M002N008', 'OM18',   100, 20,  8.5, NULL),
    ('Cánh đồng 03 · Định An (mẫu)',   'F0139R1M002N008', 'ST25',   105, 30,  6.0, 1500),
    ('Cánh đồng 04 · Định An (mẫu)',   'F0139R1M002N008', 'OM5451', 95,  18, 10.0, NULL),
    ('Cánh đồng 05 · Định Hòa (mẫu)',  'F0139R1M002N008', 'OM18',   100, -5,  7.0, NULL),
    -- Phà Thủy Liễu - GQ - KG
    ('Cánh đồng 06 · Thủy Liễu (mẫu)', 'F0139R1M006N008', 'OM5451', 95,  22,  9.0, NULL),
    ('Cánh đồng 07 · Thủy Liễu (mẫu)', 'F0139R1M006N008', 'ST25',   105, 28,  5.5, 1200),
    ('Cánh đồng 08 · Thủy Liễu (mẫu)', 'F0139R1M006N008', 'OM18',   100, -4,  8.0, NULL);

-- Báo lỗi rõ nếu thiếu trạm hay cây (DB chưa nạp danh sách trạm)
DO $$
BEGIN
    IF (SELECT COUNT(DISTINCT s.code) FROM stations s WHERE s.code IN ('F0139R1M002N008', 'F0139R1M006N008')) < 2 THEN
        RAISE EXCEPTION 'Chưa có trạm Cầu Cả Mới Lớn (F0139R1M002N008) hoặc Phà Thủy Liễu (F0139R1M006N008) trong bảng stations';
    END IF;
    IF NOT EXISTS (SELECT 1 FROM crops c JOIN crop_stages cs ON cs.crop_id = c.id
                   WHERE c.code = 'lua' AND cs.code = 'de_nhanh' AND cs.max_salinity IS NOT NULL) THEN
        RAISE EXCEPTION 'Chưa có lúa với ngưỡng mặn giai đoạn đẻ nhánh (migration V14)';
    END IF;
END $$;

INSERT INTO field_profiles (user_id, name, station_id, crop_id, variety, variety_days, planted_on, area_ha,
                            has_pond, pond_volume_m3, yield_t_ha, price_vnd_kg)
SELECT u.id, f.name, s.id, c.id, f.variety, f.variety_days, CURRENT_DATE - f.sown_days_ago, f.area_ha,
       f.pond_m3 IS NOT NULL, f.pond_m3, NULL, NULL
FROM demo_fields f
JOIN stations s ON s.code = f.station_code
CROSS JOIN (SELECT id FROM users WHERE username = 'dn_lua_mau') u
CROSS JOIN (SELECT id FROM crops WHERE code = 'lua') c;

-- Theo dõi trạm cho từng cánh đồng, như StationWatchService.syncFieldWatch tạo khi khai ruộng. Các cánh đồng đều trong
-- (hoặc sắp vào) giai đoạn đẻ nhánh, nên lấy ngưỡng giai đoạn đó; job buổi sáng chuyển theo giai đoạn thật.
-- forecast_exceeding ước theo lượt dự báo mới nhất (giống findLatestRunByStationId); job buổi sáng tính lại đầy đủ.
INSERT INTO station_watches (user_id, station_id, threshold, crop, forecast_exceeding, field_profile_id)
SELECT fp.user_id, fp.station_id, cs.max_salinity, c.name,
       COALESCE((SELECT MAX(fc.predicted_salinity) > cs.max_salinity
                 FROM salinity_forecasts fc
                 WHERE fc.station_id = fp.station_id
                   AND fc.run_id = (SELECT MAX(run_id) FROM salinity_forecasts WHERE station_id = fp.station_id)), FALSE),
       fp.id
FROM field_profiles fp
JOIN users u ON u.id = fp.user_id AND u.username = 'dn_lua_mau'
JOIN crops c ON c.id = fp.crop_id
JOIN crop_stages cs ON cs.crop_id = c.id AND cs.code = 'de_nhanh';

COMMIT;

SELECT fp.name AS canh_dong, s.name AS tram, fp.variety AS giong, fp.planted_on AS ngay_gieo, fp.area_ha AS ha,
       w.threshold AS nguong, w.forecast_exceeding AS du_bao_vuot
FROM field_profiles fp
JOIN users u ON u.id = fp.user_id AND u.username = 'dn_lua_mau'
JOIN stations s ON s.id = fp.station_id
JOIN station_watches w ON w.field_profile_id = fp.id
ORDER BY fp.name;
