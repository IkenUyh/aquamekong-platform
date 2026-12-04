-- ============================================================
-- AquaMekong — V22: bảng phân bón theo hoạt chất, nhu cầu dinh dưỡng theo giai đoạn và lịch bón của ruộng
-- ============================================================
-- Mọi con số đều đi kèm nguồn; số nào chưa tìm được nguồn hoặc thay đổi theo sản phẩm/vùng thì để NULL để app
-- bỏ qua phần đó. Nguồn ghi "Qua trích dẫn, chưa đọc bản gốc" khi chưa truy cập được tài liệu gốc lúc tra (12/2026).

-- ------------------------------------------------------------
-- 1. Bảng phân bón theo hoạt chất (không theo thương hiệu)
-- ------------------------------------------------------------
CREATE TABLE fertilizers (
    id                    BIGSERIAL PRIMARY KEY,
    code                  VARCHAR(30)      NOT NULL UNIQUE,
    name                  VARCHAR(60)      NOT NULL UNIQUE,
    -- PRIMARY: phân bón chính (N, P, K); AMENDMENT: chất cải tạo / hỗ trợ (thạch cao, vôi, hữu cơ, humic)
    role                  VARCHAR(20)      NOT NULL CHECK (role IN ('PRIMARY', 'AMENDMENT')),
    sort_order            INT              NOT NULL,
    n_pct                 DOUBLE PRECISION CHECK (n_pct >= 0 AND n_pct <= 100),
    p2o5_pct              DOUBLE PRECISION CHECK (p2o5_pct >= 0 AND p2o5_pct <= 100),
    k2o_pct               DOUBLE PRECISION CHECK (k2o_pct >= 0 AND k2o_pct <= 100),
    ca_pct                DOUBLE PRECISION CHECK (ca_pct >= 0 AND ca_pct <= 100),
    nutrient_source       TEXT,
    has_chloride          BOOLEAN          NOT NULL DEFAULT FALSE,
    -- Chỉ số muối (Salt Index, chuẩn NaNO3 = 100) theo trọng lượng bằng nhau
    salt_index            DOUBLE PRECISION CHECK (salt_index >= 0),
    salt_index_source     TEXT,
    -- Giá tham khảo tại ĐBSCL (đồng/kg), NULL khi chưa có nguồn ổn định; người dùng sửa được theo từng ruộng
    default_price_vnd_kg  DOUBLE PRECISION CHECK (default_price_vnd_kg > 0),
    price_source          TEXT,
    price_as_of           DATE,
    note                  TEXT,
    CHECK ((n_pct IS NULL AND p2o5_pct IS NULL AND k2o_pct IS NULL AND ca_pct IS NULL) = (nutrient_source IS NULL)),
    CHECK ((salt_index IS NULL) = (salt_index_source IS NULL)),
    CHECK ((default_price_vnd_kg IS NULL) = (price_source IS NULL)
           AND (default_price_vnd_kg IS NULL) = (price_as_of IS NULL))
);

INSERT INTO fertilizers (
    code, name, role, sort_order,
    n_pct, p2o5_pct, k2o_pct, ca_pct, nutrient_source,
    has_chloride, salt_index, salt_index_source,
    default_price_vnd_kg, price_source, price_as_of, note
) VALUES
('ure', 'Urê', 'PRIMARY', 10,
 46.0, 0.0, 0.0, 0.0,
 'QCVN 01-189:2019/BNNPTNT (Phụ lục I): phân urê có hàm lượng đạm tổng số N >= 46%. Qua trích dẫn, chưa đọc bản gốc.',
 FALSE, 75.4,
 'Rader, White & Whittaker (1943), Soil Science 55: 201–218 (bảng tổng hợp Mortvedt 2001, Fluid Journal, ghi 74,4). Qua trích dẫn, chưa đọc bản gốc.',
 12200,
 'Đầu thấp của Urê Phú Mỹ 610.000–630.000 đồng/bao 50 kg tại khu vực Tây Nam Bộ (Urê Cà Mau 660.000–690.000 đồng/bao). Qua trích dẫn banggianongsan.com, tra 04/12/2026.',
 DATE '2026-12-04',
 NULL),

('dap', 'DAP', 'PRIMARY', 20,
 18.0, 46.0, 0.0, 0.0,
 'Phân phức hợp DAP thương mại chuẩn 18-46-0 (QCVN 01-189:2019/BNNPTNT nhóm phân vô cơ phức hợp; Mortvedt 2001). Qua trích dẫn, chưa đọc bản gốc.',
 FALSE, 29.9,
 'Rader, White & Whittaker (1943), Soil Science 55: 201–218 (Mortvedt 2001 ghi 29,2). Qua trích dẫn, chưa đọc bản gốc.',
 16800,
 'Đầu thấp của DAP Đình Vũ 840.000–870.000 đồng/bao 50 kg tại Tây Nam Bộ (DAP nhập khẩu Hồng Hà 1.250.000–1.300.000 đồng/bao). Qua trích dẫn vietnambiz.vn, tra 04/12/2026.',
 DATE '2026-12-04',
 NULL),

('kcl', 'KCl (Kali clorua)', 'PRIMARY', 30,
 0.0, 0.0, 60.0, 0.0,
 'QCVN 01-189:2019/BNNPTNT: phân kali clorua (MOP) có K2O hữu hiệu >= 60%. Qua trích dẫn, chưa đọc bản gốc.',
 TRUE, 116.3,
 'Rader, White & Whittaker (1943), Soil Science 55: 201–218 cho KCl 60% K2O (Mortvedt 2001 ghi 116,2). Qua trích dẫn, chưa đọc bản gốc.',
 10000,
 'Đầu thấp của Kali miểng/bột 500.000–530.000 đồng/bao 50 kg tại Tây Nam Bộ. Qua trích dẫn vietnambiz.vn, tra 04/12/2026.',
 DATE '2026-12-04',
 'Chứa gốc clorua (Cl-) và chỉ số muối cao nhất trong nhóm phân đơn.'),

('k2so4', 'K₂SO₄ (Kali sunfat)', 'PRIMARY', 40,
 0.0, 0.0, 50.0, 0.0,
 'QCVN 01-189:2019/BNNPTNT: phân kali sunfat (SOP) có K2O hữu hiệu >= 50%, S >= 17%. Qua trích dẫn, chưa đọc bản gốc.',
 FALSE, 46.1,
 'Rader, White & Whittaker (1943), Soil Science 55: 201–218 (Mortvedt 2001 ghi 42,6). Qua trích dẫn, chưa đọc bản gốc.',
 31600,
 'Đầu thấp của Kali sunfat (SOP) đóng bao 25 kg 790.000–1.150.000 đồng/bao trên thị trường Việt Nam (chưa có bảng giá định kỳ riêng Tây Nam Bộ). Qua trích dẫn chelate.com.vn và 3sfarm.net, tra 04/12/2026.',
 DATE '2026-12-04',
 'Không chứa clo; dùng thay KCl khi mặn cao hoặc cho cây nhạy clo (1 kg KCl 60% tương đương 1,2 kg K2SO4 50%).'),

('sa', 'SA (Sunfat đạm)', 'PRIMARY', 50,
 21.0, 0.0, 0.0, 0.0,
 'Phân amoni sunfat chuẩn thương mại 21-0-0-24S (Rader et al. 1943; QCVN 01-189:2019/BNNPTNT yêu cầu N >= 20%). Qua trích dẫn, chưa đọc bản gốc.',
 FALSE, 69.0,
 'Rader, White & Whittaker (1943), Soil Science 55: 201–218 (Mortvedt 2001 ghi 68,3). Qua trích dẫn, chưa đọc bản gốc.',
 NULL, NULL, NULL,
 'Chưa có bảng giá định kỳ đáng tin tại ĐBSCL, để trống để người dùng tự nhập giá thực tế.'),

('canxi_nitrat', 'Canxi nitrat', 'PRIMARY', 60,
 15.5, 0.0, 0.0, 19.0,
 'Canxi nitrat thương mại 15,5% N và 19% Ca (bảng tổng hợp Mortvedt 2001; QCVN 01-189:2019/BNNPTNT yêu cầu N >= 15%, Ca >= 18,5%). Qua trích dẫn, chưa đọc bản gốc.',
 FALSE, 52.5,
 'Rader, White & Whittaker (1943), Soil Science 55: 201–218 cho Ca(NO3)2.4H2O (Mortvedt 2001 ghi 65,0 cho loại 15,5% N). Qua trích dẫn, chưa đọc bản gốc.',
 NULL, NULL, NULL,
 'Cung cấp đạm nitrat và canxi; giá thị trường thay đổi mạnh theo nguồn nhập khẩu, để trống để người dùng tự nhập.'),

('thach_cao', 'Thạch cao nông nghiệp', 'AMENDMENT', 70,
 0.0, 0.0, 0.0, 23.0,
 'Thạch cao (CaSO4.2H2O) loại thương mại khoảng 23% Ca và 17% S (Rader et al. 1943; bảng Mortvedt 2001). Qua trích dẫn, chưa đọc bản gốc.',
 FALSE, 8.1,
 'Rader, White & Whittaker (1943), Soil Science 55: 201–218. Qua trích dẫn, chưa đọc bản gốc.',
 NULL, NULL, NULL,
 'Bổ sung Ca2+ đẩy Na+ ra khỏi keo đất mà không làm tăng pH đất; giá thay đổi theo vùng và cước vận chuyển nên để trống.'),

('voi', 'Vôi nông nghiệp', 'AMENDMENT', 80,
 0.0, 0.0, 0.0, NULL,
 'Vôi nông nghiệp không chứa N, P2O5, K2O; hàm lượng Ca để trống vì vôi có nhiều dạng (CaCO3, Ca(OH)2, CaO, đôlomit) với tỷ lệ Ca khác nhau.',
 FALSE, 4.7,
 'Rader, White & Whittaker (1943), Soil Science 55: 201–218 cho đá vôi CaCO3 (đôlomit là 0,8). Qua trích dẫn, chưa đọc bản gốc.',
 NULL, NULL, NULL,
 'Phù hợp đất mặn kèm phèn chua cần nâng pH; không dùng cho đất mặn kiềm pH cao.'),

('huu_co', 'Phân hữu cơ', 'AMENDMENT', 90,
 NULL, NULL, NULL, NULL, NULL,
 FALSE, NULL, NULL,
 NULL, NULL, NULL,
 'Hàm lượng dinh dưỡng, chỉ số muối và giá bán khác nhau lớn theo nguồn ủ và chế phẩm nên để trống.'),

('humic', 'Humic', 'AMENDMENT', 100,
 NULL, NULL, NULL, NULL, NULL,
 FALSE, NULL, NULL,
 NULL, NULL, NULL,
 'Axit humic / kali humate không nằm trong bảng Rader (1943) hay Mortvedt (2001) và hàm lượng khác nhau theo chế phẩm nên để trống.');

-- ------------------------------------------------------------
-- 2. Nhu cầu dinh dưỡng theo cây và giai đoạn (nối với crop_stages)
-- ------------------------------------------------------------
CREATE TABLE crop_stage_nutrients (
    crop_stage_id      BIGINT PRIMARY KEY REFERENCES crop_stages(id) ON DELETE CASCADE,
    n_min_kg_ha        DOUBLE PRECISION CHECK (n_min_kg_ha >= 0),
    n_max_kg_ha        DOUBLE PRECISION CHECK (n_max_kg_ha >= 0),
    p2o5_min_kg_ha     DOUBLE PRECISION CHECK (p2o5_min_kg_ha >= 0),
    p2o5_max_kg_ha     DOUBLE PRECISION CHECK (p2o5_max_kg_ha >= 0),
    k2o_min_kg_ha      DOUBLE PRECISION CHECK (k2o_min_kg_ha >= 0),
    k2o_max_kg_ha      DOUBLE PRECISION CHECK (k2o_max_kg_ha >= 0),
    n_share_pct        DOUBLE PRECISION CHECK (n_share_pct >= 0 AND n_share_pct <= 100),
    p2o5_share_pct     DOUBLE PRECISION CHECK (p2o5_share_pct >= 0 AND p2o5_share_pct <= 100),
    k2o_share_pct      DOUBLE PRECISION CHECK (k2o_share_pct >= 0 AND k2o_share_pct <= 100),
    chloride_sensitive BOOLEAN          NOT NULL DEFAULT FALSE,
    chloride_source    TEXT,
    source             TEXT,
    note               TEXT,
    CHECK (n_min_kg_ha IS NULL OR n_max_kg_ha IS NULL OR n_min_kg_ha <= n_max_kg_ha),
    CHECK (p2o5_min_kg_ha IS NULL OR p2o5_max_kg_ha IS NULL OR p2o5_min_kg_ha <= p2o5_max_kg_ha),
    CHECK (k2o_min_kg_ha IS NULL OR k2o_max_kg_ha IS NULL OR k2o_min_kg_ha <= k2o_max_kg_ha),
    CHECK ((n_min_kg_ha IS NULL AND p2o5_min_kg_ha IS NULL AND k2o_min_kg_ha IS NULL
            AND n_share_pct IS NULL AND p2o5_share_pct IS NULL AND k2o_share_pct IS NULL) = (source IS NULL)),
    CHECK (NOT chloride_sensitive OR chloride_source IS NOT NULL)
);

-- Lúa ("1 phải 5 giảm", Quyết định 532/QĐ-TT-CLT, Viện Lúa ĐBSCL, Trung tâm Khuyến nông Quốc gia):
-- Đất phù sa vụ Đông Xuân: 90–100 kg N, 30–40 kg P2O5, 30–40 kg K2O/ha (vụ Hè Thu giảm 15–20% N).
-- Phân chia đợt: bón lót 100% P2O5; thúc 1 (7–10 NSS) 40% N; thúc 2 (18–22 NSS) 40% N + 40% K2O; đón đòng (40–45 NSS) 20% N + 60% K2O.
-- Trong app, giai đoạn mạ hiện gộp vào đẻ nhánh nên đợt thúc 1 (40% N) và bón lót (100% P2O5) gắn cho mạ, thúc 2 gắn cho đẻ nhánh, đón đòng cho làm đòng – trổ.
INSERT INTO crop_stage_nutrients (
    crop_stage_id, n_min_kg_ha, n_max_kg_ha, p2o5_min_kg_ha, p2o5_max_kg_ha, k2o_min_kg_ha, k2o_max_kg_ha,
    n_share_pct, p2o5_share_pct, k2o_share_pct, chloride_sensitive, chloride_source, source, note
)
SELECT cs.id, v.n_min, v.n_max, v.p_min, v.p_max, v.k_min, v.k_max,
       v.n_pct, v.p_pct, v.k_pct, v.cl_sens, v.cl_src, v.src, v.note
FROM (VALUES
    ('lua', 'ma', 36.0, 40.0, 30.0, 40.0, 0.0, 0.0, 40.0, 100.0, 0.0, FALSE, NULL::TEXT,
     'Quy trình "1 phải 5 giảm" (Quyết định 532/QĐ-TT-CLT, Viện Lúa ĐBSCL và Trung tâm Khuyến nông Quốc gia) cho đất phù sa vụ Đông Xuân: tổng vụ 90–100 N, 30–40 P2O5, 30–40 K2O kg/ha; lót 100% P2O5 và thúc 1 (7–10 NSS) 40% N. Qua trích dẫn, chưa đọc bản gốc.',
     'Vụ Hè Thu/Thu Đông giảm 15–20% lượng N. Mạ chưa có mốc ngày riêng nên trong app hiện gộp vào đẻ nhánh.'),
    ('lua', 'de_nhanh', 36.0, 40.0, 0.0, 0.0, 12.0, 16.0, 40.0, 0.0, 40.0, FALSE, NULL,
     'Quy trình "1 phải 5 giảm" (Quyết định 532/QĐ-TT-CLT, Viện Lúa ĐBSCL và Trung tâm Khuyến nông Quốc gia) cho đất phù sa vụ Đông Xuân: thúc 2 (18–22 NSS) 40% N và 40% K2O. Qua trích dẫn, chưa đọc bản gốc.',
     'Vụ Hè Thu/Thu Đông giảm 15–20% lượng N.'),
    ('lua', 'lam_dong_tro', 18.0, 20.0, 0.0, 0.0, 18.0, 24.0, 20.0, 0.0, 60.0, FALSE, NULL,
     'Quy trình "1 phải 5 giảm" (Quyết định 532/QĐ-TT-CLT, Viện Lúa ĐBSCL và Trung tâm Khuyến nông Quốc gia) cho đất phù sa vụ Đông Xuân: đón đòng (40–45 NSS) 20% N và 60% K2O. Qua trích dẫn, chưa đọc bản gốc.',
     'Vụ Hè Thu/Thu Đông giảm 15–20% lượng N.'),
    ('lua', 'chin', 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, FALSE, NULL,
     'Quy trình "1 phải 5 giảm" (Quyết định 532/QĐ-TT-CLT, Viện Lúa ĐBSCL): kết thúc bón gốc sau đợt đón đòng (40–45 NSS). Qua trích dẫn, chưa đọc bản gốc.',
     NULL)
) AS v(crop_code, stage_code, n_min, n_max, p_min, p_max, k_min, k_max, n_pct, p_pct, k_pct, cl_sens, cl_src, src, note)
JOIN crops c ON c.code = v.crop_code
JOIN crop_stages cs ON cs.crop_id = c.id AND cs.code = v.stage_code;

-- Cây ăn trái (SOFRI): định mức bón của SOFRI tính theo g hoặc kg/cây/năm phụ thuộc tuổi vườn, mật độ trồng và
-- năng suất quả; app chưa thu thập các thông số này và cổng sofri.org.vn không truy cập được khi tra trực tiếp,
-- nên để NULL phần kg/ha và giữ khuyến cáo tránh phân chứa Cl- (đọc trực tiếp bài Báo NNVN 13/08/2020 dẫn TS Võ Hữu Thoại).
INSERT INTO crop_stage_nutrients (
    crop_stage_id, n_min_kg_ha, n_max_kg_ha, p2o5_min_kg_ha, p2o5_max_kg_ha, k2o_min_kg_ha, k2o_max_kg_ha,
    n_share_pct, p2o5_share_pct, k2o_share_pct, chloride_sensitive, chloride_source, source, note
)
SELECT cs.id, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, TRUE,
       'TS Võ Hữu Thoại (SOFRI), Báo Nông nghiệp Việt Nam 13/08/2020, "Biện pháp kỹ thuật canh tác cây ăn quả trong điều kiện hạn mặn": không nên bón phân có chứa Natri và Cl vì sẽ tăng độ độc cho cây. https://nongnghiepmoitruong.vn/bien-phap-ky-thuat-canh-tac-cay-an-qua-trong-dieu-kien-han-man-d270864.html',
       NULL,
       'SOFRI khuyến cáo liều theo tuổi cây và sản lượng quả (kg/cây/năm), chưa quy ra kg/ha chung khi chưa có mật độ vườn; trang sofri.org.vn lỗi hết thời gian chờ khi tra 04/12/2026.'
FROM crop_stages cs
JOIN crops c ON c.id = cs.crop_id
WHERE c.code IN ('sau_rieng', 'buoi', 'cam', 'quyt', 'xoai', 'chom_chom', 'mang_cut')
  AND cs.code = 'ca_nam';

-- Dừa, mía, rau màu: chưa có bảng định mức chia giai đoạn cho ĐBSCL được xác minh, để NULL toàn bộ số liệu
INSERT INTO crop_stage_nutrients (crop_stage_id, chloride_sensitive, note)
SELECT cs.id, FALSE,
       'Chưa tìm được định mức dinh dưỡng theo giai đoạn của cơ quan khuyến nông ĐBSCL cho cây này; app chỉ điều chỉnh lịch bón do người dùng tự nhập.'
FROM crop_stages cs
JOIN crops c ON c.id = cs.crop_id
WHERE c.code IN ('dua', 'mia', 'rau_mau');

-- ------------------------------------------------------------
-- 3. Lịch bón phân người dùng nhập cho từng ruộng và giá phân tuỳ chỉnh
-- ------------------------------------------------------------
CREATE TABLE field_fertilizer_schedules (
    id            BIGSERIAL PRIMARY KEY,
    field_id      BIGINT           NOT NULL REFERENCES field_profiles(id) ON DELETE CASCADE,
    fertilizer_id BIGINT           NOT NULL REFERENCES fertilizers(id),
    planned_on    DATE             NOT NULL,
    amount_kg     DOUBLE PRECISION NOT NULL CHECK (amount_kg > 0 AND amount_kg <= 100000),
    created_at    TIMESTAMPTZ      NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_field_fert_sched_field ON field_fertilizer_schedules (field_id, planned_on);

CREATE TABLE field_fertilizer_prices (
    id            BIGSERIAL PRIMARY KEY,
    field_id      BIGINT           NOT NULL REFERENCES field_profiles(id) ON DELETE CASCADE,
    fertilizer_id BIGINT           NOT NULL REFERENCES fertilizers(id),
    price_vnd_kg  DOUBLE PRECISION NOT NULL CHECK (price_vnd_kg > 0 AND price_vnd_kg <= 10000000),
    updated_at    TIMESTAMPTZ      NOT NULL DEFAULT NOW(),
    UNIQUE (field_id, fertilizer_id)
);
