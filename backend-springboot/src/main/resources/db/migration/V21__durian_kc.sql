-- ============================================================
-- AquaMekong — V21: Kc tạm cho sầu riêng, để kế hoạch nước tính được lượng nước trữ
-- ============================================================
-- FAO 56 Table 12 không có sầu riêng, chưa tìm được số của SOFRI. Nghiên cứu chế độ tưới sầu riêng ở ĐBSCL của
-- Viện Nước tưới tiêu và Môi trường (Nguyễn Gia Vượng và cộng sự, Tạp chí KH&CN Thủy lợi số 94, 2026) tính bằng
-- CROPWAT nhưng không công bố Kc. Số duy nhất tìm được là 0,6 cho giai đoạn sinh trưởng thân lá, đọc qua trích dẫn.
-- Hạn chế: mùa mặn (tháng 2 – 4) trùng giai đoạn nuôi quả (tháng 2 – 6 theo Bảng 1 của bài VAWR trên), lúc cây cần
-- nhiều nước hơn thân lá. Lượng nước trữ tính ra có thể thấp hơn nhu cầu thật, khác với các cây khác trong V19 (thiên
-- về trữ dư). Thay bằng số theo giai đoạn khi có nguồn.

UPDATE crop_stages SET
    kc = 0.6,
    kc_source = 'Qua trích dẫn, chưa đọc bản gốc: Wan Fazilah Fazlil Ilahi, Rosdi & Shahemi (2025), "Impact of Data Source on Evapotranspiration Calculation: On-Site Vs. METMalaysia Weather Stations", International Journal of Integrated Engineering 17(5), tr. 290 – 299, mục phương pháp: "Kc = 0.6 for durian trees at the vegetative growth stage", dẫn Hiranpradit, Lee-ungulasatian, Chandraparnik & Jantrajoo (1992), Acta Horticulturae 321, tr. 695 – 704, doi:10.17660/ActaHortic.1992.321.86. Số này cho giai đoạn thân lá. Mùa mặn ở ĐBSCL trùng giai đoạn nuôi quả, cây cần nhiều nước hơn, nên lượng nước trữ app tính ra có thể thấp hơn nhu cầu thật.'
WHERE code = 'ca_nam' AND crop_id = (SELECT id FROM crops WHERE code = 'sau_rieng');
