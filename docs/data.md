# Dữ liệu quan trắc

Tài liệu này tóm tắt dữ liệu AquaMekong đang dùng: lấy từ đâu, lấy thế nào, chọn trạm theo quy tắc nào, và mỗi trạm có số liệu từ khi nào. Cách chạy lệnh nạp xem mục *Nạp dữ liệu RYNAN* trong [README](../README.md).

Số liệu thô (file CSV) không nằm trong git vì repo public mà dữ liệu chưa được phép công khai. File nằm trong folder Google Drive của nhóm, ai cần thì hỏi nhóm để được cấp quyền.

## Nguồn

Toàn bộ số đo đến từ **app RYNAN MEKONG**, hệ thống trạm quan trắc mặn tự động của RYNAN ở ĐBSCL. Có 2 loại file:

| File | Nội dung | Dùng cho |
|---|---|---|
| `rynan_YYYY-MM-DD.csv` | Mỗi dòng là một số đo: `station_code, recorded_at, metric, value`. Mỗi trạm, mỗi ngày có độ mặn cao nhất (‰) và mực nước cao nhất (cm; DB lưu theo m). | Bảng `measurements`: biểu đồ, cảnh báo, dự báo, mô hình rủi ro, ST-GNN daily |
| `AquaMekong_CLEAN_FEATURES_FINAL.csv` | Bộ dữ liệu nhóm AI đã làm sạch, mỗi dòng là một trạm một ngày, có thêm mưa, lưu lượng thượng nguồn, thủy triều. | Kho feature của mô hình ST-GNN cũ (`data/features/`) và dữ liệu ban đầu khi cài máy mới (`SEED_DATA_URL`) |

File `rynan_*` không có mưa, lưu lượng và thủy triều nên không vào kho feature ST-GNN.

## Cách lấy hằng ngày

1. Workflow GitHub `.github/workflows/rynan-daily.yml` chạy `ml-service/scripts/rynan_fetch.py` lúc 05:41 và chạy lại lúc 10:41 (giờ VN). GitHub có thể chạy trễ lịch vài giờ.
2. Script đăng nhập bằng tài khoản app RYNAN, giống app (`/api/LoginCustomer`), rồi đọc biểu đồ tab "Tháng" của từng trạm (`GetChartAverageOfMonth`, `GetListDataChartAWDByMonth`). Mỗi trạm mỗi tháng là một lần gọi API. Lấy **giá trị cao nhất trong ngày**: `MaxSalinity` và `MaxWaterLevel`, khớp với `salinity_max` / `water_level_max` của file features. API theo giờ chỉ cho tài khoản thường lấy 14 ngày gần nhất, nên không dùng.
3. Script ghi số đo của hôm qua ra `rynan_YYYY-MM-DD.csv` rồi tải lên folder Google Drive của nhóm. Nếu repo có secret `DEPLOY_SSH_KEY`, workflow chép luôn file vào `data/inbox/` trên server EC2 qua SSH.
4. ml-service cứ 20 phút tải file mới từ Drive về `data/inbox/`, mỗi lượt tối đa 200 file, nghỉ 2 giây giữa hai file, dừng ngay khi Google trả 403. Cứ 15 phút ml-service nạp các file trong inbox vào DB. Nạp lại một file không tạo số đo trùng (`ON CONFLICT DO NOTHING`).
5. Backend thấy số đo mới thì chạy lại dự báo (kiểm tra mỗi 30 phút, 06:00–22:30) và báo cho người theo dõi trạm. Số đo cũ hơn 3 ngày không tạo cảnh báo, nên nạp dữ liệu lịch sử không gửi thông báo hàng loạt.

**Lấy bù nhiều ngày:** GitHub → Actions → *RYNAN daily fetch* → *Run workflow*, điền `from_date` và `to_date`. Một lượt 12 tháng mất khoảng 90 phút (giới hạn 120 phút), nên mỗi lần chỉ chạy tối đa 12 tháng. Phải đợi lượt trước xong mới chạy lượt sau, vì workflow chỉ giữ một lượt chờ. Toàn bộ lịch sử từ **31/08/2021** đã được lấy bù theo cách này vào 12/2026; RYNAN không có số liệu sớm hơn.

## Quy tắc chọn trạm

Khi nạp file `rynan_*`, ml-service tự tạo trạm RYNAN chưa có trong DB, kèm toạ độ, tỉnh (theo ranh giới tỉnh) và rule cảnh báo độ mặn > 4‰. Riêng các trạm sau thì không tạo:

- **Trạm không đo mặn** (chỉ đo mực nước). Mô hình dự báo mặn không học được gì từ các trạm này.
- **Trạm có dữ liệu kém cho việc train mô hình**, liệt kê trong [`ml-service/app/ingest/excluded_stations.csv`](../ml-service/app/ingest/excluded_stations.csv) kèm lý do từng trạm. Tiêu chí loại:
  - ngừng gửi số liệu, hoặc ngừng đo mặn nhưng vẫn gửi mực nước;
  - có khoảng trống liền nhau **trên 30 ngày** không có số đo mặn;
  - độ phủ **dưới 80%**, tính trên các ngày có file RYNAN.

Trạm trong danh sách loại không được tạo lại, và nếu đang có trong DB thì bị xoá (kèm số đo, cảnh báo, dự báo) ở lần nạp kế tiếp. Muốn dùng lại một trạm thì xoá dòng của nó trong file.

Danh sách hiện có 45 trạm: 38 trạm chỉ đo mực nước và 7 trạm dữ liệu kém (Hỏa Tiến, Kênh Cấp 10, Minh Hòa, Cống Vĩnh Phong 18, Gò Quao, Trà Quýt, Phước An).

Ngoại lệ được giữ lại dù vi phạm tiêu chí:
- **An Hiệp - Bình Điền**: trống 70 ngày, nhưng là một trong 17 trạm của đồ thị ST-GNN daily (`ml-service/app/stgnn/daily/meta.json`). Bỏ trạm này thì phải train lại ST-GNN.
- **Cầu Rạch Chùa - Kênh Gia Vàm**: ngừng gửi số liệu từ 30/09/2026, đang ở trạng thái ngừng hoạt động. Nhóm đang chờ RYNAN xác nhận thiết bị, mà xoá trạm thì mất cả lịch sử số đo.

## Độ phủ dữ liệu

Tính đến 07/12/2026, chỉ tính số đo độ mặn, gồm **97 trạm** và 125.664 ngày-trạm có số đo. Bảng chưa có Cầu Rạch Chùa (xem mục trên). Trạm RYNAN lắp mới được tạo tự động khi xuất hiện trong file, ví dụ Âu Thuyền - Cái Bé (J0286P1M004N004) có số đo từ 08/12/2026, sau ngày chốt bảng.

| Năm bắt đầu có số liệu | Số trạm |
|---|---|
| 2021 | 51 |
| 2022 | 2 |
| 2023 | 1 |
| 2024 | 14 |
| 2025 | 23 |
| 2026 | 6 |

Trạm bắt đầu sau 2021 là trạm lắp sau, RYNAN không có số liệu trước ngày lắp. 87/97 trạm không có khoảng trống nào quá 3 ngày.

Mô hình rủi ro chỉ dùng giá trị dự báo của mô hình cho trạm có từ **2 năm** số đo trở lên (`MATURE_DAYS`). Trạm mới hơn thì dự báo giữ nguyên số đo mới nhất, và trang Dự báo ghi nhãn "Trạm mới lắp".

Cột *Độ phủ* là số ngày có số đo chia cho số ngày từ ngày đầu đến ngày cuối. Cột *Trống dài nhất* là số ngày liền nhau không có số đo mặn.

| Mã trạm | Tên | Từ ngày | Đến ngày | Số ngày | Độ phủ | Trống dài nhất |
|---|---|---|---|---|---|---|
| B2118R1M001N003 | Trong Cống Cần Chông - TC - TV | 31/08/2021 | 07/12/2026 | 1.925 | 100% | 0 |
| C1128P1M001F001 | Cầu Láng Chim - DH - TV | 31/08/2021 | 07/12/2026 | 1.925 | 100% | 0 |
| C3108P1M001N001 | Kênh Cầu Tre - TC - TV | 31/08/2021 | 07/12/2026 | 1.925 | 100% | 0 |
| D0261P1M001N001 | Phú Hữu - CT - HG | 31/08/2021 | 07/12/2026 | 1.925 | 100% | 0 |
| F0139R1M001N008 | Cầu Cả Mới Nhỏ - GQ - KG | 31/08/2021 | 07/12/2026 | 1.925 | 100% | 0 |
| F0139R1M002N008 | Cầu Cả Mới Lớn - GQ - KG | 31/08/2021 | 07/12/2026 | 1.925 | 100% | 0 |
| F0139R1M003N008 | Mương Khâm - HĐ - KG | 31/08/2021 | 07/12/2026 | 1.925 | 100% | 0 |
| F0139R1M004N008 | Cây Dương - HĐ - KG | 31/08/2021 | 07/12/2026 | 1.925 | 100% | 0 |
| F0139R1M005N008 | Kênh Năm Dần - GQ - KG | 31/08/2021 | 02/12/2026 | 1.920 | 100% | 0 |
| F0139R1M006N008 | Phà Thủy Liễu - GQ - KG | 31/08/2021 | 07/12/2026 | 1.925 | 100% | 0 |
| F0139R1M007N008 | Kênh Hòn Sóc - HĐ - KG | 31/08/2021 | 07/12/2026 | 1.925 | 100% | 0 |
| F0139R1M008N008 | Kênh 285 - HĐ - KG | 31/08/2021 | 07/12/2026 | 1.925 | 100% | 0 |
| G1118P1M001N001 | Vàm Bon Bót - CK - TV | 31/08/2021 | 07/12/2026 | 1.925 | 100% | 0 |
| H0129R1M004N006 | Kênh Lô 8 - BL | 31/08/2021 | 07/12/2026 | 1.925 | 100% | 0 |
| H0129R1M005N006 | Kênh Cấp 13 - BL | 31/08/2021 | 07/12/2026 | 1.912 | 99% | 13 |
| H0129R1M006N006 | Kênh Trường Sơn - BL | 31/08/2021 | 07/12/2026 | 1.925 | 100% | 0 |
| H0129R2M002N004 | Cầu Cồn Thăng - BL | 31/08/2021 | 07/12/2026 | 1.908 | 99% | 17 |
| H0129R2M003N004 | Cầu Chiên Túp 2 - BL | 31/08/2021 | 07/12/2026 | 1.912 | 99% | 12 |
| H0129R2M004N004 | Cầu Chiên Túp 1 - BL | 31/08/2021 | 07/12/2026 | 1.925 | 100% | 0 |
| H1168R3M001N003 | Cầu Trà Mẹt - CK - TV | 31/08/2021 | 07/12/2026 | 1.925 | 100% | 0 |
| H1168R3M002N003 | Cầu 2 tháng 9 - CL - TV | 31/08/2021 | 07/12/2026 | 1.925 | 100% | 0 |
| H1168R4M001N001 | Cầu Phong Phú - CK - TV | 31/08/2021 | 07/12/2026 | 1.925 | 100% | 0 |
| I0159R1M001N001 | Ngoài Cống Cần Chông - TC - TV | 31/08/2021 | 07/12/2026 | 1.925 | 100% | 0 |
| J0119P1M001N001 | Vàm Đôn Châu - DH - TV | 31/08/2021 | 07/12/2026 | 1.925 | 100% | 0 |
| J0129R1M001N001 | Cầu Xoài Xiêm - TC - TV | 31/08/2021 | 07/12/2026 | 1.923 | 100% | 2 |
| J1169R1M001N003 | Cầu Long Vĩnh - DH - TV | 31/08/2021 | 07/12/2026 | 1.925 | 100% | 0 |
| J1169R1M002N003 | Cầu Thống Nhất - CN - TV | 31/08/2021 | 07/12/2026 | 1.922 | 100% | 2 |
| J1169R1M003N003 | Cầu Số 10 - CN - TV | 31/08/2021 | 07/12/2026 | 1.925 | 100% | 0 |
| K0149R1M001N001 | Long Phú - ST | 31/08/2021 | 07/12/2026 | 1.925 | 100% | 0 |
| K0220R1M001N001 | An Hiệp - Bình Điền | 31/08/2021 | 07/12/2026 | 1.855 | 96% | 70 |
| K0250R1M001N001 | Kênh 20 - Bình Điền | 31/08/2021 | 07/12/2026 | 1.925 | 100% | 0 |
| K0250R2M001N002 | Kênh Bình Tốt - Bình Điền | 31/08/2021 | 07/12/2026 | 1.925 | 100% | 0 |
| K0250R2M002N002 | Cầu Hòa Bình - Bình Điền | 31/08/2021 | 04/12/2026 | 1.922 | 100% | 0 |
| K1261P1M001N001 | Hòa Minh - CT - TV | 31/08/2021 | 07/12/2026 | 1.888 | 98% | 24 |
| K2240R1M001N005 | Giao Long - Bình Điền | 31/08/2021 | 07/12/2026 | 1.925 | 100% | 0 |
| K2240R1M002N005 | Mỹ An - Bình Điền | 31/08/2021 | 07/12/2026 | 1.925 | 100% | 0 |
| K2240R1M003N005 | Cái Nhum - Bình Điền | 31/08/2021 | 07/12/2026 | 1.925 | 100% | 0 |
| K2240R1M004N005 | Cầu Cả Dứa - Bình Điền | 31/08/2021 | 07/12/2026 | 1.910 | 99% | 10 |
| L1119R1M001N001 | Villa Long Trị - TV | 31/08/2021 | 07/12/2026 | 1.925 | 100% | 0 |
| L1119R2M001N001 | Phà Cổ Chiên - MCN - BT | 31/08/2021 | 07/12/2026 | 1.925 | 100% | 0 |
| L1119R3M001N001 | Cầu Ấp Leng - TC - TV | 31/08/2021 | 07/12/2026 | 1.925 | 100% | 0 |
| L1200R1M002N003 | Thọ Hòa Đông A - CT - ST | 31/08/2021 | 07/12/2026 | 1.925 | 100% | 0 |
| L1250R1M001N001 | Thành Thành Công - GT - BT | 31/08/2021 | 07/12/2026 | 1.925 | 100% | 0 |
| L2177R1M001F001 | Vàm Trà Vinh - TV | 31/08/2021 | 07/12/2026 | 1.924 | 100% | 1 |
| J2251P1M001N001 | Nhơn Phước - NT - ĐN | 01/12/2021 | 07/12/2026 | 1.833 | 100% | 0 |
| K0281P1M001N001 | Cống Cầu Chợ - CT - BT | 12/12/2021 | 07/12/2026 | 1.822 | 100% | 0 |
| J2251P3M001N001 | Cống Tre Bông - CT - BT | 18/12/2021 | 07/12/2026 | 1.816 | 100% | 0 |
| J2251P4M001N004 | Cầu Tuyên Nhơn - Bình Điền | 20/12/2021 | 07/12/2026 | 1.814 | 100% | 0 |
| J2251P4M002N004 | Cống Rạch Cá - Bình Điền | 20/12/2021 | 07/12/2026 | 1.814 | 100% | 0 |
| J2251P4M003N004 | Cống Rạch Ráng - Bình Điền | 21/12/2021 | 07/12/2026 | 1.813 | 100% | 0 |
| J2251P4M004N004 | Trạm KN Thới Bình - Bình Điền | 21/12/2021 | 07/12/2026 | 1.813 | 100% | 0 |
| B1272P1M001N001 | Lương Hòa - GT - BT | 01/03/2022 | 07/12/2026 | 1.743 | 100% | 0 |
| F0262P1M001N001 | Cống Bà Xẩm - LP - ST | 23/06/2022 | 07/12/2026 | 1.629 | 100% | 0 |
| A0293P1M001N001 | Cống Cả Quảng - CT - BT | 09/03/2023 | 07/12/2026 | 1.365 | 100% | 5 |
| K2293P1M001N002 | Lương Tâm - LM - HG | 04/01/2024 | 07/12/2026 | 1.069 | 100% | 0 |
| K2293P1M002N002 | Lương Nghĩa - LM - HG | 16/01/2024 | 07/12/2026 | 1.057 | 100% | 0 |
| C2254P1M002N003 | Thanh Thủy - LM - HG | 15/04/2024 | 07/12/2026 | 967 | 100% | 0 |
| C2254P1M003N003 | Mười Thước - LM - HG | 15/04/2024 | 07/12/2026 | 966 | 100% | 1 |
| D2254P1M001N001 | Cống Xuân Hòa - CG - TG | 29/04/2024 | 07/12/2026 | 953 | 100% | 0 |
| E2214P1M001N001 | Bình Sơn - HĐ - KG | 03/06/2024 | 07/12/2026 | 918 | 100% | 0 |
| F1204P1M003N003 | Thuận Hòa - LM - HG | 20/06/2024 | 07/12/2026 | 901 | 100% | 0 |
| F1204P1M002N003 | Xà Phiên - LM - HG | 21/06/2024 | 07/12/2026 | 900 | 100% | 0 |
| F1204P1M001N003 | Vĩnh Viễn - LM - HG | 22/06/2024 | 07/12/2026 | 897 | 100% | 1 |
| K0264P1M001N001 | Tân Nhuận Đông - CT - ĐT | 14/11/2024 | 07/12/2026 | 754 | 100% | 0 |
| J2253P1M002N002 | Cầu liên ấp An Thuận - Kênh Ngã Tháp | 05/12/2024 | 07/12/2026 | 733 | 100% | 0 |
| K2254P2M001N001 | Định Yên - LV - ĐT | 05/12/2024 | 07/12/2026 | 733 | 100% | 0 |
| L1274P2M001N001 | Mỹ Xương - CL - ĐT | 29/12/2024 | 07/12/2026 | 709 | 100% | 0 |
| L2234P1M001N001 | Bình Thạnh - CL - ĐT | 29/12/2024 | 07/12/2026 | 709 | 100% | 0 |
| A1245R1M002N004 | KCVH - Trâm Bầu | 20/01/2025 | 07/12/2026 | 687 | 100% | 0 |
| A1245R1M003N004 | KCVH - Xẻo Quao | 21/01/2025 | 07/12/2026 | 686 | 100% | 0 |
| A1245R1M004N004 | KCVH - Kim Quy | 21/01/2025 | 07/12/2026 | 686 | 100% | 0 |
| A1245R1M001N004 | KCVH - Cầu Cái Tư | 22/01/2025 | 07/12/2026 | 685 | 100% | 0 |
| L3214R1M001N001 | GSMT - Bắc Hồng Dân | 23/01/2025 | 07/12/2026 | 684 | 100% | 0 |
| D2215P1M001N001 | Sông Nước Đục - Vĩnh Thuận Đông - CT | 04/06/2025 | 07/12/2026 | 552 | 100% | 0 |
| D2215P2M001N001 | Hồ Nước Ngọt - Vĩnh Tường - CT | 06/06/2025 | 07/12/2026 | 550 | 100% | 0 |
| F0235P1M001N001 | Tân Bình - CT - ĐT | 09/06/2025 | 07/12/2026 | 547 | 100% | 0 |
| E1245P1M001N001 | Cầu Trà Ban - TX. LM - HG | 11/06/2025 | 07/12/2026 | 545 | 100% | 0 |
| C1215P1M006N008 | KCVH - HL - Cái Lớn | 26/08/2025 | 07/12/2026 | 469 | 100% | 0 |
| C1215P1M007N008 | GSMT - TL - Cái Bé | 26/08/2025 | 07/12/2026 | 469 | 100% | 0 |
| C1215P1M008N008 | Âu Thuyền - HL - Xẻo Rô | 27/08/2025 | 07/12/2026 | 354 | 76% | 30 |
| I3205P1M002N003 | Kênh 3000 - PL - CM | 18/11/2025 | 07/12/2026 | 385 | 100% | 0 |
| I3205P1M003N003 | Cống Đá Bạc - ĐB - CM | 19/11/2025 | 07/12/2026 | 384 | 100% | 0 |
| L0255P1M007N007 | Âu Thuyền - TL - Xẻo Rô | 23/12/2025 | 07/12/2026 | 350 | 100% | 0 |
| L0255P1M005N007 | Âu Thuyền - HL - Cái Lớn | 24/12/2025 | 07/12/2026 | 348 | 100% | 1 |
| L0255P1M006N007 | Âu Thuyền - TL - Cái Lớn | 24/12/2025 | 07/12/2026 | 336 | 96% | 12 |
| C1215P1M005N008 | GSMT - Làng T7 - Xẻo Cạn | 26/12/2025 | 07/12/2026 | 347 | 100% | 0 |
| C1215P1M001N008 | GSMT - Vĩnh Thuận | 28/12/2025 | 07/12/2026 | 345 | 100% | 0 |
| C1215P1M004N008 | GSMT - Ngã 3 Chắc Băng Cán Gáo | 28/12/2025 | 07/12/2026 | 345 | 100% | 0 |
| L0255P1M004N007 | GSMT - Tiểu Dừa | 29/12/2025 | 07/12/2026 | 343 | 100% | 1 |
| C1215P1M003N008 | Âu Thuyền - HL - Ninh Quới | 31/12/2025 | 07/12/2026 | 340 | 99% | 2 |
| L0255P1M003N007 | Âu Thuyền - TL - Ninh Quới | 31/12/2025 | 07/12/2026 | 325 | 95% | 9 |
| L0255P1M001N007 | GSMT - Ngã Ba Đình | 31/03/2026 | 07/12/2026 | 252 | 100% | 0 |
| F0226P1M001N001 | Vàm Trà Vinh - AI | 06/06/2026 | 07/12/2026 | 185 | 100% | 0 |
| F2246P1M001N001 | Cầu Le Le | 21/07/2026 | 07/12/2026 | 140 | 100% | 0 |
| J0266P1M002N005 | Phà Tam Hiệp | 10/11/2026 | 07/12/2026 | 28 | 100% | 0 |
| J0266P1M001N005 | Cầu Bờ Dâu | 11/11/2026 | 07/12/2026 | 27 | 100% | 0 |
| J0286P1M001N004 | GSMT - TL - Cái Lớn | 17/11/2026 | 07/12/2026 | 21 | 100% | 0 |

## Cập nhật tài liệu này

Bảng độ phủ được tính từ DB bằng truy vấn dưới đây. Chạy lại khi thêm hoặc loại trạm, hoặc sau một đợt lấy bù:

```sql
WITH d AS (
  SELECT s.code, s.name, (m.recorded_at AT TIME ZONE 'Asia/Ho_Chi_Minh')::date AS day
  FROM measurements m
  JOIN sensors se ON se.id = m.sensor_id
  JOIN stations s ON s.id = m.station_id
  WHERE se.metric_type = 'salinity'
  GROUP BY 1, 2, 3),
g AS (SELECT code, name, day, day - lag(day) OVER (PARTITION BY code ORDER BY day) AS gap FROM d)
SELECT code, name, min(day) AS first_day, max(day) AS last_day, count(*) AS days,
       floor(100.0 * count(*) / (max(day) - min(day) + 1)) AS coverage_pct,
       greatest(coalesce(max(gap), 1) - 1, 0) AS longest_gap_days
FROM g GROUP BY 1, 2 ORDER BY first_day, code;
```
