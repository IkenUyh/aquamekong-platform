# Bảng quy tắc và số liệu khuyến nghị phân bón khi nhiễm mặn

Tài liệu này liệt kê toàn bộ số liệu nền, nguồn tham chiếu và quy tắc điều chỉnh lịch bón phân trong AquaMekong (migration V22, lớp tính toán `FertilizerPlan`). Nội dung được trình bày để cán bộ khuyến nông hoặc giảng viên nông học rà soát, sửa đổi và xác nhận trước khi đưa vào sử dụng rộng rãi.

## 1. Phạm vi và giới hạn

- App chỉ điều chỉnh lịch bón do người nông dân tự nhập cho từng ruộng (ngày dự kiến, loại phân theo hoạt chất, tổng số kg).
- App không tự kê liều bón từ đầu vì lượng phân còn phụ thuộc đặc tính đất tại ruộng mà hệ thống không đo. Ruộng chưa nhập lịch thì không hiện bất kỳ việc bón phân nào.
- Bảng phân bón phân loại theo hoạt chất, không gợi ý tên thương mại hay nhãn hiệu.
- Giao diện luôn hiển thị dòng nhắc: "Đây là gợi ý điều chỉnh dựa trên mặn nước sông, không thay cho phân tích đất."
- Chế độ Nông dân tra nhanh theo trạm và cây (`/api/v1/plan/quick`) không có lịch bón nên không chạy phần khuyến nghị phân bón.

## 2. Bảng phân bón theo hoạt chất

Hàm lượng dinh dưỡng lấy theo QCVN 01-189:2019/BNNPTNT (Quy chuẩn kỹ thuật quốc gia về chất lượng phân bón) và tiêu chuẩn thương mại phổ biến. Chỉ số muối (Salt Index, lấy NaNO3 = 100 theo trọng lượng bằng nhau) lấy từ Rader, White và Whittaker (1943, Soil Science 55: 201–218) và bảng tổng hợp của Mortvedt (2001, Fluid Journal). Giá tham khảo tại khu vực Tây Nam Bộ lấy ở đầu thấp của khoảng giá bán lẻ công bố ngày 04/12/2026 để người dùng sửa lại theo giá thực tế tại đại lý.

Các mục ghi "qua trích dẫn" là số liệu tra từ tài liệu thứ cấp do không truy cập được văn bản gốc tại thời điểm đối chiếu (04/12/2026). Các ô để trống là nội dung chưa có nguồn ổn định hoặc thay đổi lớn theo chế phẩm, hệ thống giữ giá trị `NULL` để không tự đoán.

| Mã | Tên hiển thị | Nhóm | N (%) | P2O5 (%) | K2O (%) | Ca (%) | Có Cl- | Chỉ số muối | Giá mặc định (đ/kg) | Ngày lấy giá | Ghi chú nguồn |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| `ure` | Urê | Chính | 46 | 0 | 0 | 0 | Không | 75,4 | 12.200 | 04/12/2026 | Hàm lượng theo QCVN 01-189:2019 (qua trích dẫn). Chỉ số muối theo Rader 1943 (Mortvedt 2001 ghi 74,4, qua trích dẫn). Giá đầu thấp Urê Phú Mỹ 610.000–630.000 đ/bao 50 kg tại Tây Nam Bộ (banggianongsan.com, qua trích dẫn). |
| `dap` | DAP | Chính | 18 | 46 | 0 | 0 | Không | 29,9 | 16.800 | 04/12/2026 | Chuẩn thương mại 18-46-0 (qua trích dẫn). Chỉ số muối theo Rader 1943 (Mortvedt 2001 ghi 29,2, qua trích dẫn). Giá đầu thấp DAP Đình Vũ 840.000–870.000 đ/bao 50 kg tại Tây Nam Bộ (vietnambiz.vn, qua trích dẫn). |
| `kcl` | KCl (Kali clorua) | Chính | 0 | 0 | 60 | 0 | Có | 116,3 | 10.000 | 04/12/2026 | Hàm lượng theo QCVN 01-189:2019 (qua trích dẫn). Chỉ số muối theo Rader 1943 (Mortvedt 2001 ghi 116,2, qua trích dẫn). Giá đầu thấp Kali miểng/bột 500.000–530.000 đ/bao 50 kg tại Tây Nam Bộ (vietnambiz.vn, qua trích dẫn). |
| `k2so4` | K2SO4 (Kali sunfat) | Chính | 0 | 0 | 50 | 0 | Không | 46,1 | 31.600 | 04/12/2026 | Hàm lượng theo QCVN 01-189:2019 (K2O >= 50%, S >= 17%, qua trích dẫn). Chỉ số muối theo Rader 1943 (Mortvedt 2001 ghi 42,6, qua trích dẫn). Giá đầu thấp SOP bao 25 kg 790.000–1.150.000 đ/bao trên thị trường Việt Nam (chelate.com.vn, 3sfarm.net, qua trích dẫn). |
| `sa` | SA (Sunfat đạm) | Chính | 21 | 0 | 0 | 0 | Không | 69,0 | NULL | NULL | Chuẩn thương mại 21-0-0-24S (QCVN yêu cầu N >= 20%, qua trích dẫn). Chỉ số muối theo Rader 1943 (Mortvedt 2001 ghi 68,3, qua trích dẫn). Giá chưa có nguồn định kỳ đáng tin tại ĐBSCL. |
| `canxi_nitrat` | Canxi nitrat | Chính | 15,5 | 0 | 0 | 19 | Không | 52,5 | NULL | NULL | Chuẩn thương mại 15,5% N, 19% Ca (QCVN yêu cầu N >= 15%, Ca >= 18,5%, qua trích dẫn). Chỉ số muối theo Rader 1943 cho Ca(NO3)2.4H2O (Mortvedt 2001 ghi 65,0, qua trích dẫn). Giá để trống vì biến động mạnh theo nguồn nhập khẩu. |
| `thach_cao` | Thạch cao nông nghiệp | Cải tạo | 0 | 0 | 0 | 23 | Không | 8,1 | NULL | NULL | CaSO4.2H2O thương mại khoảng 23% Ca và 17% S (Rader 1943, Mortvedt 2001, qua trích dẫn). Giá để trống vì phụ thuộc độ mịn và cước vận chuyển. |
| `voi` | Vôi nông nghiệp | Cải tạo | 0 | 0 | 0 | NULL | Không | 4,7 | NULL | NULL | Không chứa NPK. Hàm lượng Ca để trống vì vôi có nhiều dạng (CaCO3, Ca(OH)2, CaO, đôlomit). Chỉ số muối 4,7 theo Rader 1943 cho CaCO3 (đôlomit là 0,8, qua trích dẫn). Giá để trống. |
| `huu_co` | Phân hữu cơ | Cải tạo | NULL | NULL | NULL | NULL | Không | NULL | NULL | NULL | Thành phần dinh dưỡng, chỉ số muối và giá bán khác nhau lớn theo nguồn ủ và chế phẩm. |
| `humic` | Humic | Cải tạo | NULL | NULL | NULL | NULL | Không | NULL | NULL | NULL | Không nằm trong bảng Rader (1943) hay Mortvedt (2001), hàm lượng và giá thay đổi theo chế phẩm. |

## 3. Bảng nhu cầu dinh dưỡng tham khảo theo cây và giai đoạn

Bảng `crop_stage_nutrients` nối 1-1 với bảng `crop_stages` đã có từ V14.

### 3.1. Lúa theo quy trình "1 phải 5 giảm"

Nguồn: quy trình kỹ thuật "1 phải 5 giảm" (Quyết định 532/QĐ-TT-CLT của Cục Trồng trọt, Viện Lúa ĐBSCL và Trung tâm Khuyến nông Quốc gia), áp dụng tham khảo cho đất phù sa vụ Đông Xuân (tổng vụ 90–100 kg N, 30–40 kg P2O5, 30–40 kg K2O trên 1 ha, vụ Hè Thu và Thu Đông giảm 15–20% lượng N). Chưa đọc trực tiếp văn bản gốc Quyết định 532/QĐ-TT-CLT nên toàn bộ phần định lượng ghi là qua trích dẫn.

| Mã giai đoạn | Tên giai đoạn | N (kg/ha) | P2O5 (kg/ha) | K2O (kg/ha) | Tỷ lệ đợt bón | Ghi chú áp dụng trong app |
| --- | --- | --- | --- | --- | --- | --- |
| `ma` | Mạ | 36–40 | 30–40 | 0 | 40% N (thúc 1, 7–10 NSS), 100% P2O5 (bón lót) | Giai đoạn mạ chưa có mốc ngày riêng trong V14 nên hiện gộp vào đẻ nhánh. |
| `de_nhanh` | Đẻ nhánh | 36–40 | 0 | 12–16 | 40% N và 40% K2O (thúc 2, 18–22 NSS) | Mức Đông Xuân trên đất phù sa. |
| `lam_dong_tro` | Làm đòng và trổ | 18–20 | 0 | 18–24 | 20% N và 60% K2O (đón đòng, 40–45 NSS) | Kết thúc bón gốc cho lúa ở giai đoạn này. |
| `chin` | Chín | 0 | 0 | 0 | 0% | Không còn đợt bón gốc. |

### 3.2. Cây ăn trái theo khuyến cáo của SOFRI

Các cây sầu riêng, bưởi, cam, quýt, xoài, chôm chôm, măng cụt gắn cờ nhạy cảm với ion clo (`chloride_sensitive = TRUE`) dựa trên khuyến cáo đọc trực tiếp từ bài viết của TS Võ Hữu Thoại (Phó Viện trưởng Viện Cây ăn quả miền Nam, SOFRI) trên Báo Nông nghiệp Việt Nam ngày 13/08/2020: không bón phân có chứa natri và clo trong điều kiện hạn mặn vì sẽ làm tăng độc tính cho cây.

Định mức NPK (kg/ha) cho cây ăn trái được để `NULL` vì hai lý do. Thứ nhất, quy trình bón của SOFRI tính theo gam hoặc kg mỗi cây mỗi năm, phụ thuộc tuổi vườn, mật độ trồng và sản lượng trái mà hồ sơ ruộng hiện chưa thu thập. Thứ hai, cổng thông tin `sofri.org.vn` hết thời gian chờ kết nối lúc tra cứu ngày 04/12/2026 nên chưa đọc trực tiếp được bản gốc bảng liều lượng theo từng loại cây.

### 3.3. Dừa, mía, rau màu

Chưa tìm được bảng định mức chia theo giai đoạn của cơ quan khuyến nông ĐBSCL cho dừa, mía và rau màu, nên để `NULL` toàn bộ cột định lượng. App vẫn điều chỉnh lịch bón do người dùng tự nhập cho các cây này.

## 4. Các quy tắc điều chỉnh lịch bón và ngưỡng kích hoạt

Mỗi đợt bón thuộc nhóm phân chính (`PRIMARY`) nằm trong cửa sổ dự báo 7 ngày tới của ruộng được kiểm tra theo 4 quy tắc dưới đây.

### 4.1. Hoãn bón khi gặp ngày mặn

- Điều kiện kích hoạt: ngày dự kiến bón có trạng thái `EXCEED` hoặc `RISK` trong kế hoạch nước của ruộng (`WaterPlan`), dựa theo ngưỡng độ mặn của giai đoạn cây vào đúng ngày đó.
- Cách tính ngày gợi ý mới: tìm đợt ngày an toàn (`SAFE`) đầu tiên sau ngày dự kiến bón làm ngày rửa mặn, cộng thêm số ngày chờ `flush-days-after-salinity` (mặc định 1 ngày). Nếu một ngày `SAFE` nằm sát cuối cửa sổ 7 ngày, hệ thống vẫn gợi ý ngày dự kiến kèm ghi chú tạm tính theo cuối dự báo. Nếu cả phần còn lại của cửa sổ 7 ngày không có ngày `SAFE`, hệ thống khuyên hoãn và nêu rõ chưa thấy ngày nước ngọt trong 7 ngày tới.
- Thông báo đẩy: chỉ riêng việc hoãn bón (`FERT_DELAY`) được đưa vào dấu vân tay kế hoạch (`station_watches.plan_digest`). Khi ngày bón được gợi ý hoãn sang đổi sang ngày khác, hệ thống gửi một thông báo đẩy cho chủ ruộng. Nếu cả kế hoạch nước và lịch bón cùng đổi trong một lượt chạy, vẫn chỉ gửi một thông báo gộp.

### 4.2. Đổi KCl sang phân kali ít muối, không chứa clo

- Điều kiện kích hoạt: phân người dùng nhập có chứa clo (`KCl`), và ngày bón rơi vào `EXCEED` hoặc `RISK`, hoặc độ mặn cao nhất tuần (tính cả mức `risk_salinity`) đạt từ ngưỡng kích hoạt trở lên, hoặc mức mặn tích luỹ mùa đạt từ ngưỡng bổ sung thạch cao trở lên. Ngưỡng độ mặn để đổi lấy giá trị nhỏ hơn giữa ngưỡng giai đoạn của cây và `swap-kcl-salinity-ppt` (mặc định 1,0‰, ví dụ sầu riêng ngưỡng 0,5‰ sẽ đổi ngay từ 0,5‰).
- Công thức quy đổi giữ nguyên lượng dinh dưỡng K2O: số kg mới = số kg KCl nhân với (60 / 50), làm tròn 1 chữ số thập phân. Ví dụ 1 kg KCl (60% K2O) đổi thành khoảng 1,2 kg K2SO4 (50% K2O). Khi ruộng có diện tích, app hiển thị cả liều quy đổi theo kg/ha.
- Giới hạn có chủ ý cho phân đạm: app không tự đổi 1-1 từ Urê (46% N, chỉ số muối 75,4) sang Canxi nitrat (15,5% N, chỉ số muối 52,5) vì muốn giữ nguyên lượng N thì phải tăng khối lượng phân bón lên gần gấp 3 lần (khoảng 2,97 kg Canxi nitrat cho 1 kg Urê), làm tổng chỉ số muối trên đơn vị đạm tăng cao hơn và tăng chi phí đột biến. Thay vào đó, phân đạm được điều chỉnh bằng quy tắc chia nhỏ liều.

### 4.3. Chia nhỏ liều đạm và bổ sung theo mức mặn tích luỹ

Lấy mức mặn tích luỹ mùa vụ từ `SalinityExposureService` (tính bằng tổng phần độ mặn vượt ngưỡng nhân với hệ số nhạy của từng giai đoạn, đơn vị ‰·ngày).

- Chia nhỏ liều đạm (`FERT_SPLIT_N`): áp dụng cho các phân chính chứa đạm (`ure`, `sa`, `dap`, `canxi_nitrat`) khi tuần có ngày `EXCEED` hoặc `RISK`, hoặc khi mặn tích luỹ từ `split-n-cumulative-threshold` trở lên. App chia tổng lượng phân thành `split-n-parts` lần (mặc định 2 lần), cách nhau `split-n-gap-days` ngày (mặc định 7 ngày).
- Bổ sung thạch cao hoặc canxi (`FERT_SUPPLEMENT`): áp dụng khi ruộng đã có lịch bón và mặn tích luỹ đạt từ `gypsum-cumulative-threshold` trở lên, đồng thời trong các đợt bón sắp tới người dùng chưa nhập sẵn `thach_cao`, `voi` hoặc `canxi_nitrat`. Liều tham khảo hiển thị là 300–500 kg/ha (nhân với diện tích ruộng nếu có), kèm nhắc tưới rửa mặn bằng nước ngọt sau khi rải.
- Bổ sung phân hữu cơ hoặc humic (`FERT_SUPPLEMENT`): áp dụng khi ruộng đã có lịch bón và mặn tích luỹ đạt từ `organic-cumulative-threshold` trở lên, đồng thời người dùng chưa nhập sẵn `huu_co` hoặc `humic`, nhằm giúp phục hồi bộ rễ và cải tạo đất.

### 4.4. Tính chênh lệch chi phí

Chi phí từng đợt trong cửa sổ 7 ngày bằng số kg nhân với đơn giá (làm tròn tới nghìn đồng). Giá người dùng nhập riêng cho ruộng (`field_fertilizer_prices`) được ưu tiên trước giá mặc định trong bảng `fertilizers`. Nếu có đợt trong tuần dùng loại phân chưa có giá (`SA`, `canxi_nitrat`, `thach_cao`, `voi`, `huu_co`, `humic`) và người dùng chưa tự nhập, hệ thống giữ nguyên trạng thái thiếu giá (`incomplete = true`) và thông báo để người dùng nhập giá đại lý địa phương.

## 5. Tổng hợp các con số chưa có nguồn đầy đủ và các giả định của nhóm

Phần này liệt kê toàn bộ khoảng trống dữ liệu để cán bộ khuyến nông xem xét và bổ sung trước khi công bố rộng rãi.

### 5.1. Số liệu còn thiếu hoặc mới đọc qua trích dẫn

- Toàn bộ giá trị chỉ số muối (Rader et al. 1943, Mortvedt 2001) và hàm lượng chuẩn theo QCVN 01-189:2019/BNNPTNT mới đối chiếu qua tài liệu tổng hợp và trích dẫn thứ cấp.
- Giá mặc định mới có cho 4 loại (`ure`, `dap`, `kcl`, `k2so4`) qua trang tổng hợp giá thị trường ngày 04/12/2026, chưa có bảng giá chính thức hằng tuần từ Sở Nông nghiệp và Môi trường các tỉnh ĐBSCL. Giá của `k2so4` đang lấy theo bao 25 kg trên toàn quốc do thiếu số liệu riêng Tây Nam Bộ.
- Giá mặc định của `sa`, `canxi_nitrat`, `thach_cao`, `voi`, `huu_co`, `humic` đang để `NULL`.
- Định mức lúa "1 phải 5 giảm" cho giai đoạn `ma` đang gộp lịch thúc 1 với bón lót do V14 chưa tách ngày kết thúc giai đoạn mạ, và toàn bộ định mức lúa mới đọc qua trích dẫn.
- Định mức NPK theo kg/ha cho cây ăn trái (SOFRI), dừa, mía và rau màu đang để `NULL`.

### 5.2. Ngưỡng kích hoạt giả định của nhóm

Các ngưỡng dưới đây được khai báo trong `application.yml` dưới khóa `app.fertilizer.*` vì chưa tìm thấy tài liệu khuyến nông ĐBSCL ấn định một con số cố định duy nhất.

| Khóa cấu hình | Giá trị mặc định | Ý nghĩa và cơ sở tạm chọn |
| --- | --- | --- |
| `flush-days-after-salinity` | `1` ngày | Số ngày nước sông liên tiếp đạt `SAFE` cần để rửa mặn trước ngày gợi ý bón lại. |
| `swap-kcl-salinity-ppt` | `1,0` ‰ | Ngưỡng độ mặn nước sông để đổi `KCl` sang `K2SO4` (lấy giá trị nhỏ hơn với ngưỡng giai đoạn cây nếu cây nhạy hơn, như sầu riêng 0,5‰). |
| `split-n-cumulative-threshold` | `5,0` ‰·ngày | Mức mặn tích luỹ mùa để khuyên chia nhỏ liều đạm ngay cả khi tuần hiện tại nước đã ngọt. |
| `split-n-parts` | `2` lần | Số lần chia nhỏ một đợt bón đạm khi có mặn. |
| `split-n-gap-days` | `7` ngày | Khoảng cách ngày khuyến nghị giữa hai lần bón đạm đã chia nhỏ. |
| `gypsum-cumulative-threshold` | `10,0` ‰·ngày | Mức mặn tích luỹ mùa để khuyên bổ sung thạch cao nông nghiệp hoặc canxi rồi rửa mặn. |
| `gypsum-min-kg-ha`, `gypsum-max-kg-ha` | `300` và `500` kg/ha | Khoảng liều thạch cao tham khảo cho đất mặn nhẹ đến trung bình tại ĐBSCL (qua trích dẫn tài liệu kỹ thuật cải tạo đất mặn). |
| `organic-cumulative-threshold` | `5,0` ‰·ngày | Mức mặn tích luỹ mùa để khuyên tăng phân hữu cơ hoai mục hoặc humic phục hồi rễ. |

## 6. Phần dành cho chuyên gia rà soát

- Người rà soát (họ tên, đơn vị công tác, chuyên ngành): để trống chờ điền khi thẩm định.
- Ngày rà soát: để trống chờ điền khi thẩm định.
- Các điểm cần chỉnh sửa hoặc thay bằng tài liệu gốc (nếu có): để trống chờ ghi nhận ý kiến phản biện.
