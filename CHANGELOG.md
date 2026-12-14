# Nhật ký thay đổi

Các thay đổi đáng chú ý của AquaMekong, mới nhất ở trên. Phiên bản theo [Semantic Versioning](https://semver.org/lang/vi/).

## [Chưa phát hành]

### Thêm mới
- `ml-service/scripts/backtest_long_horizon.py`: chấm trung vị của mô hình rủi ro ở mốc 1–14 ngày, đặt cạnh cách giữ nguyên số mới nhất, chạy lại từng mùa khô như khi học thật. Chạy với dữ liệu tới 13/12/2026, ở trạm đủ 2 năm: mốc 4–7 sai ít hơn giữ nguyên 10–11% ở mùa khô 2024–25 và 6–8% ở mùa khô 2025–26, còn mùa khô 2023–24 thì không hơn (kém 6% tới ngang bằng). Số của bản 0.6.0 (15–19% và 0,5–9%) đo khi hệ thống còn ít trạm và ít số đo hơn. Ở mốc 8–14, mô hình vẫn sai ít hơn 6–10% trong hai mùa 2024–25 và 2025–26, nhưng app vẫn chỉ dự báo tới 7 ngày.

### Thay đổi
- Nạp dữ liệu RYNAN hằng ngày tạo luôn các trạm RYNAN có đo mặn chưa có trong hệ thống: từ 40 lên khoảng 100 trạm. Trạm mới có lịch sử từ các file RYNAN đã nạp (từ 12/2024); trạm có dưới 2 năm số đo thì dự báo giữ nguyên số đo mới nhất.
- Loại 45 trạm có dữ liệu kém cho việc train mô hình: 38 trạm chỉ đo mực nước, và các trạm ngừng gửi số liệu, ngừng đo mặn hoặc có khoảng trống dài (Cống Vĩnh Phong 18, Gò Quao, Hỏa Tiến, Kênh Cấp 10, Minh Hòa, Phước An, Trà Quýt). Trạm và số đo của chúng bị xoá ở lần nạp dữ liệu kế tiếp, danh sách và lý do nằm trong `ml-service/app/ingest/excluded_stations.csv`. An Hiệp có khoảng trống 70 ngày nhưng được giữ vì thuộc đồ thị ST-GNN. Cầu Rạch Chùa - Kênh Gia Vàm ngừng gửi số liệu từ 30/09 nhưng cũng được giữ (đang ở trạng thái ngừng hoạt động), vì nhóm đang chờ RYNAN xác nhận thiết bị và xoá trạm sẽ mất cả lịch sử số đo của nó.

### Sửa lỗi
- Đồng bộ Google Drive không còn tải dồn cả nghìn file một lúc. Lần lấy bù RYNAN từ 2021 (khoảng 1.500 file) khiến Google chặn IP và trả 403 cho mọi file hàng giờ liền, kể cả file của ngày hôm qua. Giờ mỗi lượt tải tối đa 200 file, mới nhất trước, nghỉ 2 giây giữa hai file, và dừng ngay khi Google từ chối để thử lại ở lượt sau. Log lỗi tải không còn in URL có API key.

## [0.7.1] - 2026-10-17

### Sửa lỗi
- Trang Cảnh báo không còn ẩn cảnh báo đang mở bắt đầu trước khoảng thời gian đã chọn (cảnh báo Kênh Trường Sơn từ 09/10 biến khỏi bộ lọc "Trong 7 ngày" dù vẫn được đếm là 1 nguy hiểm). Bộ lọc thời gian giờ giữ mọi cảnh báo còn diễn ra trong khoảng đó.

## [0.7.0] - 2026-10-17

### Thêm mới
- **ST-GNN chạy thật ở 17 trạm**: mô hình đồ thị không gian – thời gian của nhóm AI, train lại chỉ với số đo RYNAN hằng ngày (độ mặn, mực nước) nên chạy được mỗi ngày. Ở 17 trạm này, ngày 1–3 dùng số của ST-GNN, ngày 4–7 dùng trung bình ST-GNN và mô hình rủi ro. Chấm trên số đo thật: mùa khô 2024–25 và 2025–26 (mỗi mùa chỉ học dữ liệu trước 01/12) sai ít hơn mô hình rủi ro 3–15% ở ngày 1–3 và 2–7% ở ngày 4–7; trên số đo sau khi train (01/09–16/10/2026) bằng hoặc tốt hơn 0–4% ở mọi ngày. Mức có thể lên tới, cảnh báo sớm và 23 trạm còn lại vẫn dùng mô hình rủi ro.
- Mục "Độ tin cậy" có bảng điểm ST-GNN theo từng giai đoạn, đặt cạnh mô hình rủi ro.

## [0.6.2] - 2026-10-15

### Sửa lỗi
- Trang đăng nhập không còn mất nút Google và nút đăng ký khi mở đúng lúc backend khởi động lại: trang tự thử lấy lại cấu hình mỗi 15 giây, không cần tải lại.
- Thanh menu chỉ ghi vai trò cao nhất của tài khoản ("Quản trị" thay vì "Người dùng, Quản trị" bị xuống hàng).

## [0.6.1] - 2026-10-15

### Sửa lỗi
- Dự báo tự chạy lại khi mô hình rủi ro học lại xong (sau khi có số đo mới, hoặc sau mỗi lần deploy). Trước đây sau deploy phải bấm "Chạy lại dự báo" bằng tay, và lượt dự báo buổi sáng có thể dùng mô hình học trên số liệu hôm trước.

### Thay đổi
- GitHub Actions dùng các action chạy trên Node 24 (checkout v5, setup-python v6, setup-java v5, setup-node v5, các action Docker v4/v7), hết cảnh báo Node 20 sắp ngừng hỗ trợ.

## [0.6.0] - 2026-10-15

### Thêm mới
- **Dự báo của mô hình ở trạm đủ lịch sử**: trạm có số đo từ 2 năm trở lên dùng số dự báo của mô hình (trung vị gradient boosting) cho ngày thứ 4 tới 7, thay vì giữ nguyên số mới nhất. Chạy lại các mùa khô 2023–2026 và mùa mưa 2026, mỗi mùa mô hình chỉ học số đo trước mùa đó: ở các trạm này sai ít hơn giữ nguyên 15–19% ở mùa khô 2024–25 và 2025–26, 0,5–9% ở mùa khô 2023–24 và mùa mưa 2026. Ngày thứ 1–3 và trạm mới lắp (phần lớn là trạm mặn ven biển lắp năm 2024–2025) vẫn giữ nguyên số mới nhất, vì ở đó mô hình chưa hơn được cách này.
- Lưới dự báo ghi mức có thể lên tới của từng ngày dưới số dự báo, và ghi nhãn "Trạm mới lắp" cho trạm chưa đủ 2 năm số đo. Mục "Độ tin cậy" có thêm bảng điểm dự báo của mô hình theo từng mùa khô.

## [0.5.2] - 2026-10-14

### Sửa lỗi
- Trạm mất tín hiệu (không có số đo mới trong 3 ngày) không còn được dự báo bằng số đo cũ. Trước đây trạm Cầu Rạch Chùa - Kênh Gia Vàm ngừng gửi số đo từ 30/09 mà app vẫn dự báo 0,1‰ cho tuần sau. Giờ ml-service từ chối dự báo trạm đó, trang Dự báo và khung dự báo trên trang Bản đồ ghi "Mất tín hiệu, số đo cuối ngày 30/09", và trạm theo dõi không còn dựa vào lượt dự báo cũ của trạm này.
- Deploy bản 0.5.1 hỏng ở bước phân quyền thư mục dữ liệu: `chmod -R` gặp file kho feature do ml-service tạo (chủ uid 10001) nên dừng trước khi kéo image mới; server vẫn chạy bản 0.5.0. Giờ chỉ chỉnh quyền thư mục, và GitHub Actions checkout commit mới trước khi chạy `deploy.sh` để bản sửa script có hiệu lực ngay lần deploy đó.

## [0.5.1] - 2026-10-14

### Thay đổi
- Mỗi lượt lấy dữ liệu RYNAN hằng ngày lấy lại 3 ngày gần nhất thay vì chỉ hôm qua: ngày nào cả hai lượt đều hỏng (GitHub lỗi, RYNAN sập buổi sáng) sẽ được lượt hôm sau lấy bù. Số lần gọi API RYNAN không đổi, ml-service bỏ qua số đo đã có.
- GitHub Actions chạy trên `ubuntu-26.04`, cùng bản Ubuntu với server, thay cho `ubuntu-latest` (GitHub chuyển `ubuntu-latest` từ 24.04 sang 26.04 trong khoảng 19/10–19/11/2026).

### Sửa lỗi
- Deploy chờ mọi service healthy (tối đa 5 phút) rồi mới báo thành công. Trước đây chỉ chờ backend, nên ml-service hoặc frontend lỗi healthcheck mà job deploy vẫn xanh. Mục production trên GitHub có nút mở thẳng trang web.

## [0.5.0] - 2026-10-11

### Thêm mới
- **Chạy production trên AWS EC2** tại `aquamekong.kienhuy-dev.name.vn`: GitHub Actions build image và đẩy lên GHCR mỗi khi `main` có bản release, rồi SSH vào server để kéo image mới và khởi động lại. Server không tự build. Caddy lo HTTPS (Let's Encrypt), chỉ cổng 80/443 mở ra ngoài. Hướng dẫn cài và vận hành ở `deploy/README.md`.

## [0.4.0] - 2026-10-11

### Thêm mới
- **Cảnh báo sớm bằng mô hình rủi ro**: mỗi ngày dự báo có thêm mức độ mặn có thể lên tới (phân vị 80%, gradient boosting học trên 5 năm số đo). Mức này vượt ngưỡng thì trạm theo dõi báo "có thể vượt từ ngày ..., nên trữ nước ngọt trước ngày này", khuyến nghị vận hành nêu trạm cần trữ nước trước ngày nào, trang Dự báo vẽ đường "Có thể lên tới" và nêu trạm có nguy cơ. ml-service tự học lại khi có số đo mới.
- **Chấm cảnh báo sớm trên các mùa khô đã qua**: mỗi mùa một mô hình chỉ học số đo trước mùa đó, rồi mô phỏng từng sáng như app thật. Trang Dự báo có bảng theo mùa và theo ngưỡng (4‰ và ngưỡng theo cây trồng): số lần trạm bắt đầu vượt, số lần app đã cảnh báo từ trước, số lần báo sớm đúng. Mùa khô 2025–2026, ngưỡng 4‰: 52/70 lần vượt app đã cảnh báo từ trước (giữ nguyên số mới nhất: 0), 12/14 lần báo sớm đúng.
- **Phát lại kèm cảnh báo sớm**: trong các mùa khô đã chạy lại, nhật ký có cảnh báo sớm app lẽ ra đã gửi (và kết quả khi tới ngày rõ), lần vượt ngưỡng ghi "đã báo trước N ngày", biểu đồ có số trạm đang có cảnh báo sớm, và mục tổng hợp của giai đoạn.
- **Tình hình hôm nay** ở đầu trang Tổng quan: nêu tên từng trạm đang vượt ngưỡng 4‰, độ mặn, gấp mấy lần ngưỡng, vượt từ ngày nào và số đo lúc đó, trước mọi số trung bình. Các trạm còn lại tóm tắt bằng trung vị và mức cao nhất.
- **Lưới dự báo** trên trang Dự báo: mỗi trạm một dòng theo 7 ngày, thay cho 40 biểu đồ gần như phẳng. Trạm mặn nhất lên đầu, ngày có thể vượt ngưỡng được viền đỏ. Bấm tên trạm để xem biểu đồ; cột "Sai số" mở dự báo đặt cạnh số đo thật. Nhận xét chung lên đầu trang kèm độ chính xác toàn vùng; bảng độ chính xác và cảnh báo sớm các mùa khô gập vào mục "Độ tin cậy".
- **Diễn biến theo ngày** trên trang Báo cáo: số trạm vượt ngưỡng mỗi ngày, độ mặn cao nhất và trung vị các trạm, thay cho đường trung bình toàn vùng gần như đứng yên.
- Trang Cảnh báo hiện mỗi cảnh báo thành một thẻ: số đo lúc cảnh báo và hiện tại, gấp mấy lần ngưỡng, đã kéo dài bao nhiêu ngày.

### Thay đổi
- Trạm theo dõi chỉ xét 7 ngày tới, và đã báo có thể vượt ngày nào thì giữ cảnh báo tới hết ngày đó, để app không báo "đã giảm" ngay trước khi mặn vượt thật.
- Khuyến nghị vận hành bỏ qua số đo cũ hơn 3 ngày (trạm mất tín hiệu).
- Độ mặn luôn có 2 chữ số thập phân và ngày luôn dạng dd/MM ở mọi màn hình (trước đây có chỗ "1,9" cạnh "1,87", ngày lúc "10-10" lúc "7/10/2026"). Số đo theo ngày không còn kèm giờ "00:00".
- Cảnh báo trên trang Bản đồ và trang Cảnh báo hiện số đo hiện tại cạnh số đo lúc cảnh báo.
- Dự báo bên phải trang Bản đồ ghi tên trạm đang chọn, thay cho chữ "THẤP" to dễ hiểu nhầm là cả vùng. Trang Dự báo gọi mức 1–4‰ là "Trung bình"; chữ "Cảnh báo" chỉ dành cho cảnh báo thật.
- Biểu đồ trung bình toàn vùng luôn có đường ngưỡng 4‰.

### Sửa lỗi
- Bản đồ trang Dự báo có lúc mở ra ở mức zoom cả Đông Nam Á.
- Trên điện thoại, các trang ba cột (Cảnh báo, Trạm, Dự báo) có khoảng trống lớn giữa danh sách và phần chi tiết; bảng 5 trạm mặn nhất trên trang Báo cáo tràn ngang.

### Hạn chế đã biết
- Mô hình rủi ro bắt được nhiều lần vượt hơn cách "giữ cảnh báo thêm vài ngày sau lần vượt cuối", nhưng cũng cảnh báo nhiều buổi sáng hơn; tỉ lệ buổi sáng cảnh báo có ích của hai cách gần bằng nhau. Dữ liệu RYNAN hằng ngày chưa có lưu lượng thượng nguồn và thủy triều để mô hình học thêm.
- Mức có thể lên tới đặt ở phân vị 80% nhưng trên các mùa đã qua, số thật vượt mức này 17–37% số ngày (lý thuyết 20%).

## [0.3.0] - 2026-10-10

### Thêm mới
- **Trạm theo dõi theo loại cây**: người dùng đã đăng nhập chọn trạm gần nơi canh tác và ngưỡng mặn riêng (gợi ý: sầu riêng 0,5‰, cây ăn trái 1‰, lúa và rau màu 2‰). Khi số đo mới nhất hoặc dự báo 7 ngày tới bắt đầu vượt ngưỡng, app báo kèm ngày vượt đầu tiên để kịp trữ nước; khi độ mặn giảm xuống dưới ngưỡng, app báo có thể lấy nước. Chỉ báo khi tình hình thay đổi, không lặp mỗi ngày.
- **Cảnh báo theo trạm**: tài khoản đã theo dõi trạm chỉ nhận cảnh báo của các trạm đó. Tài khoản chưa theo dõi trạm nào vẫn nhận mọi trạm; Quản trị và Vận hành luôn nhận tất cả.
- **Trạm gần tôi**: trang Tổng quan tìm 3 trạm gần người dùng nhất, kèm khoảng cách và độ mặn mới nhất. Vị trí chỉ dùng trên máy, không gửi lên máy chủ. Form Trạm theo dõi có nút chọn trạm gần nhất.
- **Độ chính xác dự báo**: trang Dự báo cho biết dự báo trước 1, 3, 7 ngày thường sai bao nhiêu và đoán đúng mức mặn bao nhiêu phần trăm, tính bằng cách chạy lại mô hình trên 180 ngày đã qua (chỉ dùng số đo có tới từng ngày). Mỗi trạm có biểu đồ dự báo đặt cạnh số đo thật, và bảng các dự báo đã lưu so với số đo về sau.
- **Báo khi dữ liệu ngừng về**: sau 12:00 mà chưa có số đo của hôm qua, trang Tổng quan hiện cảnh báo và Quản trị/Vận hành nhận thông báo.
- Nút **Xem toàn vùng** trên bản đồ (trang Bản đồ và Tổng quan) để thoát khỏi trạm đang chọn.

### Thay đổi
- Dự báo dự phòng (khi trạm không có mô hình riêng) giữ nguyên số đo mới nhất, thay cho kéo dài xu hướng gần đây: chạy lại trên 360 ngày đã qua, cách cũ sai nhiều hơn ở mọi số ngày dự báo trước (dự báo trước 1 ngày: 0,69‰ so với 0,51‰).
- Dự báo, báo cho trạm theo dõi và lấy dữ liệu chạy khi có số liệu mới thay vì giờ cố định: lịch GitHub Actions có hôm trễ vài giờ, máy chủ có thể bật muộn. Lấy dữ liệu RYNAN lúc 05:41 và chạy lại lúc 10:41; ml-service kiểm tra Google Drive mỗi 20 phút; dự báo chạy lại trong vòng 30 phút sau khi có số đo mới.
- Lấy dữ liệu RYNAN báo lỗi Google Drive rõ ràng (vd. Client ID/secret sai) và kiểm tra quyền Drive trước khi lấy dữ liệu.

### Sửa lỗi
- Dự báo chạy lại sau khi số liệu về trễ vẫn trả kết quả tính trên số đo cũ.
- Biểu đồ dự báo của từng trạm cao hơn khung chứa, che các nút bên dưới.

### Hạn chế đã biết
- Dự báo dự phòng là đường thẳng (giữ nguyên số mới nhất), nên chưa báo trước được đợt mặn tăng ở các trạm không có mô hình riêng. Mô hình mới phải vượt được mức này mới được dùng.
- ST-GNN vẫn chưa dùng được với dữ liệu RYNAN hằng ngày (thiếu mưa, lưu lượng, thuỷ triều).
- App Android cần build lại để có các tính năng mới; thông báo trên app cần cấu hình Firebase.

## [0.2.1] - 2026-10-09

### Sửa lỗi
- Nạp dữ liệu RYNAN hằng ngày không còn tự thêm hơn 90 trạm ngoài 40 trạm hệ thống theo dõi.
- Trang Dự báo không còn hiện dự báo ST-GNN cho các ngày đã qua (01/09, 07/09): khi dữ liệu của ST-GNN cũ hơn 7 ngày, hệ thống dùng mô hình khác, dự báo từ ngày mai.
- Trạm thiếu số đo không còn nhận dự báo "mô phỏng" (số bịa quanh 3‰).
- Dự báo xu hướng thống kê tính theo giờ Việt Nam, bám số đo 14 ngày gần nhất và không kéo độ mặn về 0 sau vài ngày.
- Trạm không còn bị báo "mất tín hiệu" trước mỗi lần lấy dữ liệu sáng (ngưỡng 72 giờ cho số liệu theo ngày).
- Độ mặn trung bình trên Tổng quan và bản đồ tính theo 7 ngày thay vì 24 giờ (thường trống); biểu đồ lịch sử mặc định 30 ngày.
- Số đo theo ngày hiện theo ngày ("ngày 07-10") thay vì "00:00"; bản đồ so sánh với lần đo trước thay vì 24 giờ trước.
- Ẩn lưu lượng (dữ liệu RYNAN không đo), sông "Chưa phân loại" và thẻ điểm ST-GNN khi không có dữ liệu tương ứng.

## [0.2.0] - 2026-10-09

### Thêm mới
- **Dữ liệu RYNAN tự động mỗi ngày**: GitHub Actions lúc 06:00 lấy độ mặn và mực nước cao nhất theo ngày của các trạm từ app MEKONG RYNAN, lưu CSV lên Google Drive; ml-service kiểm tra thư mục Drive mỗi giờ và tự nạp file mới. Có thể lấy bù nhiều ngày (`--from`/`--to`). Cần cài đặt một lần, xem README.
- **Dự báo ST-GNN** của nhóm trên trang Dự báo, kèm sai số trên tập kiểm tra so với cách giữ nguyên giá trị cũ.
- **Dự báo tự chạy mỗi sáng** (07:30) cho mọi trạm, nên người chưa đăng nhập cũng xem được dự báo trong ngày.
- **Thanh tab dưới cùng trên điện thoại** (app và web): Tổng quan, Bản đồ, Dự báo, Cảnh báo (kèm số cảnh báo đang mở) và mục Thêm.
- Trạm tự được gán tỉnh/thành theo toạ độ (6 tỉnh ĐBSCL sau sáp nhập), bộ lọc tỉnh dùng được.

### Thay đổi
- Bản đồ dùng ranh giới tỉnh và sông, kênh thật; tô màu trạm theo một chỉ số thay cho lớp nhiệt.
- Khuyến nghị vận hành liệt kê trạm mặn nhất trước.
- Nhãn trạm đè nhau trên bản đồ: mức mặn cao hơn nằm trên.

### Sửa lỗi
- Bản đồ trang Dự báo trống (khung cao hơn 5000px) và thanh chọn ngày bị bóp dẹt.
- Vệt trắng giữa các ô bản đồ.
- Tỷ lệ trên trang Báo cáo cộng ra 101%.
- Trang Trạm và Cảnh báo báo "không có dữ liệu" khi thực ra không kết nối được máy chủ.
- Nhãn ô số liệu bị cắt trên điện thoại.

### Hạn chế đã biết
- ST-GNN chỉ dùng cho các trạm trong dữ liệu huấn luyện mà nó dự báo tốt hơn cách giữ nguyên giá trị cũ (hiện 12/17), và chỉ có mốc +1 và +7 ngày; các trạm khác dùng mô hình khác. Dữ liệu RYNAN hằng ngày chưa có lượng mưa, lưu lượng, thuỷ triều nên chưa cập nhật đầu vào của ST-GNN.
- Cảnh báo và khuyến nghị vẫn dựa trên số đo mới nhất, chưa dựa trên dự báo.

## [0.1.0] - 2026-10-06

Bản phát hành đầu tiên.

### Thêm mới
- **Giám sát độ mặn**: trang Tổng quan, bản đồ độ mặn (Leaflet, lớp nhiệt), danh sách trạm, số đo realtime qua SSE.
- **Dữ liệu thật**: 40 trạm RYNAN, khoảng 5 năm số đo theo ngày (độ mặn, mực nước, lưu lượng). Có công cụ nạp file (`python -m app.ingest`), thư mục `data/inbox/` tự nạp file hằng ngày, và `SEED_DATA_URL` để máy mới tự tải dữ liệu từ Google Drive.
- **Cảnh báo**: rule theo ngưỡng (mặc định độ mặn > 4‰), trang Cảnh báo, thông báo đẩy trên trình duyệt (Web Push) và app điện thoại (FCM).
- **Phát lại lịch sử**: xem lại từng mùa khô theo ngày, gồm bản đồ, chỉ số, nhật ký cảnh báo và biểu đồ số trạm vượt ngưỡng.
- **Dự báo** độ mặn theo trạm qua ML service (Prophet, Hybrid ARIMA-CNN, xu hướng thống kê).
- **Báo cáo** so sánh kỳ hiện tại với kỳ trước, và khuyến nghị vận hành theo quy tắc.
- **Tài khoản**: đăng nhập mật khẩu, Google, Zalo, passkey; tự đăng ký; xem dữ liệu không cần đăng nhập; trang Quản trị (trạm, rule cảnh báo, người dùng).
- **App Android** đóng gói bằng Capacitor từ cùng mã nguồn web.

### Hạn chế đã biết
- Mô hình ST-GNN đã huấn luyện nhưng chưa được dùng trong trang Dự báo.
- Cảnh báo và khuyến nghị dựa trên số đo mới nhất, chưa dựa trên dự báo.
- Dữ liệu RYNAN hiện có đến 31/08/2026; trạm hiện "mất tín hiệu" tới khi nạp dữ liệu mới.

[0.7.1]: https://github.com/IkenUyh/aquamekong-platform/compare/v0.7.0...v0.7.1
[0.7.0]: https://github.com/IkenUyh/aquamekong-platform/compare/v0.6.2...v0.7.0
[0.6.2]: https://github.com/IkenUyh/aquamekong-platform/compare/v0.6.1...v0.6.2
[0.6.1]: https://github.com/IkenUyh/aquamekong-platform/compare/v0.6.0...v0.6.1
[0.6.0]: https://github.com/IkenUyh/aquamekong-platform/compare/v0.5.2...v0.6.0
[0.5.2]: https://github.com/IkenUyh/aquamekong-platform/compare/v0.5.1...v0.5.2
[0.5.1]: https://github.com/IkenUyh/aquamekong-platform/compare/v0.5.0...v0.5.1
[0.5.0]: https://github.com/IkenUyh/aquamekong-platform/compare/v0.4.0...v0.5.0
[0.4.0]: https://github.com/IkenUyh/aquamekong-platform/compare/v0.3.0...v0.4.0
[0.3.0]: https://github.com/IkenUyh/aquamekong-platform/compare/v0.2.1...v0.3.0
[0.2.1]: https://github.com/IkenUyh/aquamekong-platform/compare/v0.2.0...v0.2.1
[0.2.0]: https://github.com/IkenUyh/aquamekong-platform/compare/v0.1.0...v0.2.0
[0.1.0]: https://github.com/IkenUyh/aquamekong-platform/releases/tag/v0.1.0
