# Trạng thái Tích hợp Frontend & Backend

Tài liệu này liệt kê các tính năng trên Frontend, endpoint Backend tương ứng và quyền cần có.

## Tóm tắt chung
- **Người chưa đăng nhập xem được** các trang dữ liệu (Tổng quan, Bản đồ, Trạm, Dự báo, Cảnh báo, Báo cáo) ở chế độ chỉ đọc, khi backend bật `PUBLIC_READ_ENABLED` (mặc định bật). `/account` và `/admin` luôn cần đăng nhập. Tắt `PUBLIC_READ_ENABLED` thì mọi trang lại yêu cầu đăng nhập như trước.
- Frontend gửi `Authorization: Bearer <token>`. Token hết hạn hoặc sai thì backend trả 401 (kể cả ở API công khai) và frontend đăng xuất.
- Frontend gọi API **cùng origin** qua proxy `/api` (nginx trong Docker, Vite khi chạy dev). Chỉ đặt `VITE_API_BASE_URL` khi API nằm ở domain khác.
- **Mock data chỉ dùng khi dev** (`npm run dev`) hoặc khi đặt `VITE_ENABLE_MOCK_FALLBACK=true`. Ở chế độ đó, nếu API lỗi thì Navbar hiện "Offline Mode". Bản build production không bao giờ dùng mock, và lỗi 401/403 không bao giờ được thay bằng mock.
- Swagger (danh sách endpoint đầy đủ): `http://localhost:8080/swagger-ui.html`

**Quyền:** 🌐 = công khai (không cần đăng nhập, nếu bật `PUBLIC_READ_ENABLED`) · 👤 = mọi user đã đăng nhập (`ROLE_USER` trở lên) · 🛠️ = `ROLE_OPERATOR`/`ROLE_ADMIN` · 🔑 = chỉ `ROLE_ADMIN`

## Chi tiết các tính năng và API

### 1. Đăng nhập, Đăng ký & Tài khoản
- **Trang:** `/login`, `/register`, `/auth/zalo/callback`, `/account` (đổi/đặt mật khẩu, liên kết Zalo/Google). Nút Đăng nhập / Đăng xuất nằm trên Navbar.
- **Trạng thái:** 🟢 Đã liên kết (`api/authApi.ts`, `contexts/AuthContext.tsx`, `components/SocialLogin.tsx`, `auth/zaloOAuth.ts`)
- **Endpoints:**
  - `GET /api/v1/auth/config` (công khai): `publicRead`, `registrationEnabled`, `googleClientId`, `zaloAppId`, `passkeyEnabled`. Frontend dựa vào đây để ẩn/hiện nút Đăng ký, Google, Zalo, passkey.
  - `POST /api/v1/auth/login` (công khai). Sai 5 lần liên tiếp sẽ bị khoá 5 phút (429).
  - `POST /api/v1/auth/register` (công khai, tắt bằng `REGISTRATION_ENABLED=false`): luôn tạo `ROLE_USER`.
  - `POST /api/v1/auth/google` `{idToken}` (công khai): frontend lấy ID token bằng Google Identity Services, backend kiểm tra chữ ký, `aud` = `GOOGLE_CLIENT_ID`. Lần đầu sẽ tạo tài khoản mới (chưa có mật khẩu). Nếu email đã có tài khoản thì trả 409: đăng nhập bằng mật khẩu rồi liên kết Google ở `/account` (không tự gộp theo email để tránh chiếm tài khoản).
  - `POST /api/v1/auth/zalo` `{code, codeVerifier}` (công khai): frontend chuyển sang Zalo (OAuth v4 + PKCE, kiểm tra `state`), Zalo trả `code` về `/auth/zalo/callback`, backend đổi code bằng `ZALO_APP_SECRET` rồi lấy id + tên. Zalo **không trả email**: tài khoản tạo bằng Zalo không có email, tên đăng nhập sinh từ tên Zalo bỏ dấu.
  - `GET /api/v1/auth/me` 👤, `POST /api/v1/auth/logout` 👤, `POST /api/v1/auth/change-password` 👤 (tài khoản tạo bằng Google đặt mật khẩu lần đầu không cần mật khẩu cũ)
  - `GET /api/v1/auth/identities` 👤, `POST /api/v1/auth/identities/google` 👤, `POST /api/v1/auth/identities/zalo` 👤, `DELETE /api/v1/auth/identities/{provider}` 👤 (không cho huỷ liên kết cuối cùng khi chưa có mật khẩu)
  - **Passkey** (`auth/passkey.ts`, `PasskeyService`, thư viện Yubico): `POST /api/v1/auth/passkeys/login/start` + `/login/finish` (công khai, không cần nhập tên: trình duyệt cho chọn passkey đã lưu), `GET /api/v1/auth/passkeys`, `POST /register/start` + `/register/finish`, `DELETE /api/v1/auth/passkeys/{id}` 👤. Bắt buộc xác minh người dùng (vân tay/Face ID/PIN). Mọi tài khoản đều thêm được; trang Tài khoản khuyên dùng cho cán bộ. Cấu hình `WEBAUTHN_RP_ID` (tên miền) + `WEBAUTHN_ORIGINS`.
  - Không gỡ được cách đăng nhập cuối cùng (mật khẩu, Google/Zalo, passkey đều tính).
  - Quản lý người dùng `/api/v1/users/**` 🔑 (giao diện: `/admin`, tab Người dùng)

### 2. Trạm quan trắc (Stations)
- **Trang:** `/` (Tổng quan), `/map`, `/stations`
- **Trạng thái:** 🟢 Đã liên kết
- **Endpoints:**
  - `GET /api/v1/stations` (GeoJSON), `GET /api/v1/stations/list`, `GET /api/v1/stations/{id}`, `GET /api/v1/stations/nearby` 🌐
  - `POST/PUT /api/v1/stations` 🛠️, `DELETE` 🔑 (giao diện: `/admin`)
- Mỗi trạm có `latestSalinity`, `latestWaterLevel`, `latestFlowRate`: là giá trị mới nhất **theo từng chỉ số**.
- **Trạm gần tôi** (Tổng quan, và nút "Chọn trạm gần tôi nhất" ở Trạm theo dõi): tính trên máy từ `GET /api/v1/stations/list`, vị trí người dùng không gửi lên backend. `GET /api/v1/stations/nearby` vẫn có nhưng frontend không dùng.

### 3. Số liệu đo (Measurements) & Realtime
- **Trang:** `/map` (bảng lịch sử, heatmap)
- **Trạng thái:** 🟢 Đã liên kết
- **Endpoints:**
  - `GET /api/v1/measurements/latest`, `GET /api/v1/measurements/station/{id}?metricType=&limit=` (tối đa 5000), `GET /api/v1/measurements/station/{id}/range?from=&to=&metricType=` 🌐
  - Mỗi cảm biến chỉ có 1 số đo tại 1 thời điểm. Gửi trùng sẽ nhận 409.
  - `GET /api/v1/telemetry/stream` (SSE) 🌐. Token gửi qua `?access_token=` vì trình duyệt không gửi header được với EventSource. Server phát event `init`, `telemetry` và heartbeat mỗi 25 giây.
  - `POST /api/v1/measurements/ingest` 🛠️ hoặc thiết bị IoT gửi header `X-API-Key` (`INGEST_API_KEY`)

### 4. Dự báo độ mặn (Forecast)
- **Trang:** `/forecast`, mỗi trạm được chọn có một biểu đồ dự báo thật.
- **Trạng thái:** 🟢 Đã liên kết. Nếu trạm chưa có dự báo, frontend tự gọi `predict`.
- **Endpoints:**
  - `GET /api/v1/forecasts/station/{id}` 🌐: kết quả của **lượt chạy mới nhất**
  - `POST /api/v1/forecasts/predict` `{stationId, daysAhead (1-30)}` 👤: backend gọi ML service rồi lưu kết quả thành `forecast_run`. Người chưa đăng nhập chỉ xem lượt dự báo đã lưu, không tự chạy mô hình.
  - `GET /api/v1/forecasts/runs?limit=` 🌐

### 4b. Độ chính xác dự báo
- **Trang:** `/forecast`, thẻ "Độ chính xác dự báo" và nút "So với thực tế" trên mỗi trạm (`components/ForecastAccuracy.tsx`, `api/accuracyApi.ts`)
- **Trạng thái:** 🟢 Đã liên kết
- **Endpoints:** `GET /api/v1/forecasts/accuracy?days=` 🌐 (backtest: chạy lại mô hình cho từng ngày đã qua, chỉ dùng số đo có tới hôm đó, so với số đo thật và với cách giữ nguyên số mới nhất), `GET /api/v1/forecasts/station/{id}/verification?days=` 🌐 (dự báo đã lưu đặt cạnh số đo thật)

### 4c. Cảnh báo sớm (mô hình rủi ro)
- **Trang:** `/forecast`: đường nét đứt "Có thể lên tới" trên biểu đồ từng trạm, dòng "nguy cơ vượt 4‰" trên thẻ trạm, nhận xét "nên trữ nước ngọt trước", thẻ "Cảnh báo sớm trên các mùa khô đã qua" (`EarlyWarningCard`). `/replay`: cảnh báo sớm trong nhật ký, thẻ "Trạm có cảnh báo sớm", mục "Cảnh báo sớm trong giai đoạn".
- **Trạng thái:** 🟢 Đã liên kết
- **Endpoints:** dự báo có thêm `riskSalinity` (mức có thể lên tới, chỉ mô hình rủi ro điền); `GET /api/v1/forecasts/early-warning` 🌐 (404 khi ML service chưa học xong lần đầu); `GET /api/v1/reports/replay` có thêm sự kiện `WARNED`, `warnedDaysAhead` cho sự kiện `OPENED`, `warningCount` theo ngày và `earlyWarning` (tổng hợp).

### 5. Cảnh báo (Alerts)
- **Trang:** `/alerts`, panel cảnh báo trên bản đồ
- **Trạng thái:** 🟢 Đã liên kết. `api/alertApi.ts` (`toAlertDto`) map dữ liệu backend sang dạng UI hiển thị.
- **Endpoints:**
  - `GET /api/v1/alerts?limit=` (tối đa 1000), `GET /api/v1/alerts/status/ACTIVE`, `GET /api/v1/alerts/station/{id}` 🌐
  - `PUT /api/v1/alerts/{id}/status?status=` 🛠️ (các nút Xác nhận / Đã xử lý / Mở lại trên trang Cảnh báo)
  - `GET/POST/DELETE /api/v1/alerts/rules...` (GET 👤, ghi 🛠️; giao diện: `/admin`)
- Backend tự sinh cảnh báo cho mọi số liệu mới, kể cả dữ liệu do ML pipeline crawl về. Mỗi rule chỉ có tối đa 1 cảnh báo chưa xử lý (ACTIVE hoặc ACKNOWLEDGED) tại một thời điểm.

### 5b. Trạm theo dõi (Watches)
- **Trang:** `/account`, mục "Trạm theo dõi" (`components/StationWatchSettings.tsx`, `api/watchApi.ts`)
- **Trạng thái:** 🟢 Đã liên kết
- **Endpoints:** `GET /api/v1/watches` 👤 (kèm số đo mới nhất và dự báo so với ngưỡng), `POST /api/v1/watches` `{stationId, threshold, minThreshold?, crop}` 👤 (theo dõi, hoặc đổi ngưỡng nếu đã theo dõi; tối đa 20 trạm, tính cả theo dõi của hồ sơ ruộng), `DELETE /api/v1/watches/{id}` 👤 (theo dõi của hồ sơ ruộng thì xoá ruộng)
- Ngưỡng gợi ý lấy từ `GET /api/v1/crops` 🌐 (bảng `crops`, mỗi số có nguồn hiện dưới ô chọn): lúa theo từng giai đoạn, sầu riêng, bưởi, xoài, dừa, mía, rau màu, nước sinh hoạt, nuôi tôm sú/thẻ (khoảng mặn, có cận dưới `minThreshold`); người dùng sửa được.

### 5c. Hồ sơ ruộng (Fields)
- **Trang:** `/fields` "Ruộng của tôi" (`pages/FieldsPage.tsx`, `components/fields/`, `api/fieldApi.ts`); trang Tài khoản chỉ có đường dẫn sang
- **Trạng thái:** 🟢 Đã liên kết
- **Endpoints:** `GET/POST /api/v1/fields`, `PUT/DELETE /api/v1/fields/{id}` 🌐 (dùng chung toàn server, khách cũng thêm/sửa/xoá được; tối đa 1000 ruộng; ruộng do tài khoản khai mới có thông báo đẩy): trạm gần nhất (chọn bằng GPS trên máy, toạ độ không gửi lên), cây và giống kèm số ngày, ngày gieo, diện tích, ao trữ và dung tích ao; trả kèm giai đoạn cây hiện tại.
- Lưu ruộng thì backend tự theo dõi trạm với ngưỡng của giai đoạn hiện tại; sau mỗi lượt dự báo, ngưỡng đổi theo khi cây sang giai đoạn mới.
- Sau mỗi lượt dự báo (backend chạy lại dự báo khi có số đo mới), backend báo khi trạm đổi trạng thái: số đo mới nhất, dự báo hoặc mức có thể lên tới (mô hình rủi ro) của 7 ngày tới bắt đầu vượt ngưỡng, hoặc đã xuống dưới ngưỡng và hết nguy cơ. Đã báo có thể vượt ngày nào thì giữ cảnh báo tới hết ngày đó (`riskUntil`). Không báo lặp mỗi ngày.
- Tài khoản đã theo dõi ít nhất một trạm thì chỉ nhận cảnh báo đo được (mục 5) của các trạm đó; chưa theo dõi trạm nào thì nhận mọi trạm. Quản trị/Vận hành luôn nhận mọi trạm.
- **Mức mặn cây đã chịu:** `GET /api/v1/fields/{id}/exposure` 🌐 (204 khi không tính được: nuôi thuỷ sản, nước sinh hoạt, chưa gieo, không có trạm). Hiện ở thẻ ruộng (`FieldCard`) và ở panel trạm trên bản đồ (`RightPanel`, tối đa 3 ruộng của trạm đó), qua `components/fields/ExposureBlock.tsx` và `utils/exposure.ts`: số ngày vượt ngưỡng, mặn cao nhất, lần vượt gần nhất, mức mặn tích lũy và "Nếu tưới nước này, năng suất lúa có thể giảm khoảng X%".
- **Kế hoạch nước 7 ngày tới:** `GET /api/v1/fields/{id}/water-plan` 🌐 (204 khi ruộng không có trạm hoặc giai đoạn cây không có ngưỡng). Hiện ở thẻ ruộng dưới khối mức mặn đã chịu (`components/fields/WaterPlanBlock.tsx`, lời và màu trong `utils/waterPlan.ts`): 8 ô ngày (lấy được nước sông / có thể mặn / mặn / chưa biết), hạn chót lấy nước vào ao, tỷ lệ pha nước ao – nước sông của ngày mặn nhất (coi nước ao là 0‰) và ao đủ cho mấy ngày mặn (chỉ cây trồng có Kc và đã nhập diện tích).
- **Việc cần làm tuần này:** `GET /api/v1/fields/{id}/plan` 🌐 (204 như water-plan). Hiện ở thẻ ruộng trên khối kế hoạch nước (`components/fields/ActionPlanBlock.tsx`, `utils/actionPlan.ts`): câu trả lời "Tuần này lấy nước được không?" với chấm màu (đỏ: hôm nay mặn, vàng: sắp mặn, xanh: cả tuần lấy được, xám: chưa biết) và các việc có ngày (trữ đầy ao trước ngày..., pha 2/3 nước ao từ ... tới ..., không lấy nước sông, đo mặn tại cống, ao có thể cạn, lúa vào giai đoạn có ngưỡng chặt hơn), gom theo ngày. Ruộng của tài khoản đã đăng nhập: backend báo đẩy khi việc quan trọng của kế hoạch đổi ("Kế hoạch nước đổi: Ruộng A"), không báo chỉ vì cửa sổ 7 ngày trượt.
- **Chế độ Nông dân:** `GET /api/v1/plan/quick?stationId=&cropCode=&plantedOn=&varietyDays=` 🌐 (204 khi không lập được; 400 khi lúa thiếu ngày gieo/số ngày giống). Trang `/nong-dan` (`pages/FarmerPage.tsx`, công khai, bố cục riêng chữ lớn, không bản đồ/biểu đồ): chọn trạm gần tôi (GPS trên máy) hoặc trong danh sách, chọn cây bằng ô ảnh, lúa thì thêm ngày gieo + số ngày giống; tài khoản có ruộng tự khai chọn được "Dùng ruộng đã khai" (dùng `/fields/{id}/plan`). Kế hoạch tra nhanh không tạo ruộng (không ao, không diện tích). Thẻ trả lời lớn (Lấy nước được / Cẩn thận / Không lấy nước sông / Chưa có số mới, có chữ và biểu tượng), việc cần làm theo ngày, 8 ô ngày, nút "Đọc to" (giọng tiếng Việt của máy, Web Speech API). Bật/tắt ở thanh trên ("Chế độ Nông dân") hoặc mục "Thêm" trên điện thoại; khi bật, `/` chuyển tới `/nong-dan` và ẩn Báo cáo, Phát lại, Quản trị.
- **Lịch xuống giống né mặn:** `GET /api/v1/sowing-calendar?stationId=&cropCode=&varietyDays=` 🌐 và `GET /api/v1/fields/{id}/sowing-calendar` 🌐 (204 khi cây không chia giai đoạn; chỉ lúa có). Thử từng ngày gieo 01/09 → 28/02 (cách 5 ngày) trên từng mùa khô đã qua của trạm: mấy năm giai đoạn làm đòng – trổ gặp mặn trên ngưỡng, năng suất có thể giảm bao nhiêu (FAO 29), khoảng nên gieo và nên tránh; dưới 3 mùa khô đủ số đo thì không gợi ý. Hiện ở form khai ruộng (dải màu cạnh ô ngày gieo, bấm ô để chọn ngày; ruộng mới thì xem ở bước chọn trạm) và ở thẻ ruộng khi chưa gieo hoặc đã quá số ngày của giống (`components/fields/SowingCalendarBlock.tsx`, `utils/sowingCalendar.ts`). `GET /api/v1/stations/{id}/salinity-climatology` 🌐 (đọc trạm công khai): trung vị và P90 độ mặn cao nhất trong ngày theo tuần, biểu đồ "Mùa mặn thường gặp" ở panel trạm trên bản đồ (không hiện trong chế độ Nông dân).
- **Thiệt hại ước tính ra tiền:** cùng endpoint, trường `damage`: diện tích × % giảm × năng suất bình thường × giá bán, mỗi 1% năng suất đáng bao nhiêu, giá trị cả vụ. Năng suất và giá mặc định từ `GET /api/v1/crops` (`economics`, có nguồn, giá có ngày lấy; hiện chỉ lúa có), người dùng sửa ở form ruộng (`yieldTHa`, `priceVndKg` trong `POST/PUT /fields`). Giao diện luôn ghi là số ước tính.
- **Khuyến nghị phân bón khi nhiễm mặn:** `GET /api/v1/fertilizers` 🌐 (10 phân bón theo hoạt chất kèm hàm lượng, clo, chỉ số muối, giá tham khảo), `GET /api/v1/fields/{id}/fertilizer-plan` 🌐 (204 khi không phải cây trồng), `POST/PUT/DELETE /api/v1/fields/{id}/fertilizer-schedules`, `PUT/DELETE /api/v1/fields/{id}/fertilizer-prices/{code}` 🌐. Khối `FertilizerBlock` nằm dưới `WaterPlanBlock` trên thẻ ruộng: người dùng tự nhập lịch bón của ruộng, app hoãn bón khi gặp ngày mặn sang sau ngày rửa mặn, đổi KCl sang K₂SO₄ giữ nguyên K₂O theo diện tích, chia nhỏ liều đạm, gợi ý bổ sung thạch cao/hữu cơ/humic theo mức mặn tích luỹ và tính chênh lệch chi phí (giá phân sửa được theo từng ruộng). Việc bón phân tự hiện trong `ActionPlanBlock`, khuyến nghị theo ruộng và báo đẩy khi ngày hoãn đổi (`station_watches.plan_digest`). Chế độ Nông dân tra nhanh không có lịch bón nên không sinh việc bón phân. Giao diện luôn ghi rõ đây là gợi ý theo mặn nước sông, không thay cho phân tích đất.

### 5d. Bản tin HTX
- **Trang:** `/ban-tin` 👤 (`pages/BulletinPage.tsx`, link ở Tài khoản và menu điều hướng) và `/ban-tin/:token` 🌐 (`pages/PublicBulletinPage.tsx`, chỉ đọc, không cần đăng nhập kể cả khi tắt `PUBLIC_READ_ENABLED`).
- **Trạng thái:** 🟢 Đã liên kết (`api/bulletinApi.ts`, `hooks/useBulletin.ts`, `components/bulletin/BulletinView.tsx`, `utils/bulletinImage.ts`, `utils/bulletinShare.ts`).
- **Endpoints:**
  - `GET /api/v1/bulletin?showFieldNames=` 👤: tổng hợp 7 ngày từ `station_watches` của tài khoản (cả theo dõi đặt tay và theo dõi từ ruộng), gom theo trạm và mỗi cây một dòng, đọc phần bón phân từ các việc có `source = "FERTILIZER"`.
  - `GET /api/v1/bulletin/share`, `POST /api/v1/bulletin/share`, `PATCH /api/v1/bulletin/share`, `DELETE /api/v1/bulletin/share` 👤: tạo, cập nhật tuỳ chọn hiện tên ruộng và thu hồi link chia sẻ (chỉ lưu bản băm SHA-256 trong `bulletin_shares`, mỗi tài khoản tối đa 1 link bật).
  - `GET /api/v1/bulletin/public/{token}` 🌐: tính lại bản tin lúc mở từ các theo dõi hiện tại và ghi giờ cập nhật (`Cache-Control: no-store`), trả 410 nếu link đã thu hồi, không lộ tên đăng nhập, email hay vị trí ruộng.
- **Xuất ảnh gửi Zalo:** vẽ ảnh PNG dọc bằng Canvas 2D API kèm tên trạm, ngày lập, lời nhắc `Disclaimer` và link chia sẻ. Trình duyệt hỗ trợ Web Share API chia sẻ file sẽ chia sẻ thẳng, trình duyệt thường tải ảnh về, app Android (Capacitor) hiện dòng nhắc mở trình duyệt web. Giao diện dùng chữ từ 18px, nút cao tối thiểu 48px, không biểu đồ hay bản đồ. Zalo ZNS để sau.

### 6. Khuyến nghị (Recommendations)
- **Trang:** `/` (Tổng quan), panel trên bản đồ
- **Trạng thái:** 🟢 Đã liên kết
- **Endpoint:** `GET /api/v1/recommendations` 🌐: trạm đang vượt 4‰ (hạn chế lấy nước), trạm chưa vượt nhưng dự báo hoặc mức có thể lên tới vượt 4‰ trong 7 ngày (trữ nước ngọt trước ngày đó), chỉ dùng số đo không cũ hơn 3 ngày. Đã đăng nhập và có ruộng tự khai: thay bằng việc cần làm của từng ruộng ("Ruộng A (lúa): Trữ đầy ao trước hết ngày 16/11"), có thêm `fieldId`, `fieldName`, `from`, `until`; tiêu đề đổi thành "Việc cần làm cho ruộng của bạn". Query key `['recommendations', username]` (`hooks/useRecommendations`).

### 7. Báo cáo & Thống kê (Reports)
- **Trang:** `/reports` (chọn kỳ 7/30/90 ngày), thẻ "Thông số tổng hợp (24 giờ qua)" trên bản đồ
- **Trạng thái:** 🟢 Đã liên kết. Mỗi số liệu so sánh kỳ hiện tại với kỳ liền trước có cùng độ dài.
- **Endpoints** (`days` từ 1 đến 90) 🌐:
  - `GET /api/v1/reports/overview?days=`: độ mặn, mực nước, lưu lượng trung bình; số trạm vượt 4‰; phân bố trạm theo mức độ mặn
  - `GET /api/v1/reports/trend?days=`: độ mặn trung bình toàn vùng theo từng ngày
  - `GET /api/v1/reports/top-stations?days=&limit=`: các trạm có độ mặn trung bình cao nhất
  - `GET /api/v1/reports/data-freshness`: dữ liệu có về đúng hạn không (sau 12:00 phải có số đo của hôm qua, vì lịch GitHub Actions có thể trễ vài giờ). Trang Tổng quan hiện dải cảnh báo khi `stale`; lúc 09:00 backend báo cho Quản trị/Vận hành.
- Hệ thống chưa có cảm biến đo **lượng mưa**, nên không có số liệu lượng mưa.

---

### 8. Quản trị
- **Trang:** `/admin` (🛠️). Tab "Người dùng" chỉ hiện với 🔑.
- **Trạng thái:** 🟢 Đã liên kết
- **Rule cảnh báo:** `GET/POST/DELETE /api/v1/alerts/rules` (POST có `id` là sửa). Backend validate trạm, chỉ số, toán tử và ngưỡng. Hệ thống **chỉ sinh cảnh báo khi có rule đang bật**.
- **Trạm:** `POST/PUT /api/v1/stations` 🛠️; `DELETE` 🔑, thao tác này xoá dây chuyền số đo và cảnh báo của trạm. Muốn tạm dừng trạm thì dùng trạng thái "Ngừng hoạt động".
- **Người dùng:** `GET/POST /api/v1/users`, `PUT /users/{id}/status`, `POST/DELETE /users/{id}/roles` 🔑. ADMIN không thể tự khoá hoặc tự gỡ quyền của mình, và hệ thống không cho gỡ ADMIN cuối cùng.
- **API đối tác:** Tab "API đối tác" trong `/admin` (chỉ 🔑) gọi `/api/v1/admin/partner-keys/**` để cấp khoá `amk_` (chỉ hiện một lần), thu hồi khoá, chỉnh gói và hạn mức, xem lượt dùng 14 ngày và quản lý webhook HMAC-SHA256.

---

### 9. API cho doanh nghiệp và dự án (Partner API)
- **Trang hướng dẫn:** `/developers` 🌐 (`pages/DevelopersPage.tsx`, đọc cấu hình công khai `GET /api/v1/developers/config`), có ví dụ `curl` theo trạm, hướng dẫn xác thực chữ ký webhook HMAC-SHA256 và liên kết tới Swagger UI nhóm Partner (`/swagger-ui/index.html?urls.primaryName=Partner%20API%20(v1)`).
- **Endpoints đối tác** (`/api/partner/v1/**`, chỉ `GET`, xác thực qua `X-API-Key` với role riêng `ROLE_PARTNER`):
  - `GET /api/partner/v1/stations` (kèm độ mặn trung bình ngày mới nhất)
  - `GET /api/partner/v1/forecasts/station/{stationId}` và `/forecasts/station/{stationId}/range`
  - `GET /api/partner/v1/measurements/station/{stationId}/daily` (trung bình theo ngày, luôn mở)
  - `GET /api/partner/v1/measurements/station/{stationId}/raw` (mặc định trả 403 cho tới khi bật cờ `PARTNER_RAW_MEASUREMENTS_ENABLED=true` sau văn bản đồng ý của RYNAN)
  - `GET /api/partner/v1/exports/measurements.csv` và `/exports/forecasts.csv` (dấu phẩy, UTF-8 có BOM, giới hạn tối đa 90 ngày)
- Giới hạn lượt gọi theo phút trong bộ nhớ và hạn mức ngày ghi gộp định kỳ về `partner_api_usage_daily`, vượt hạn mức trả HTTP 429 kèm `Retry-After`. Webhook kiểm tra HTTPS và chặn IP nội bộ sau khi phân giải DNS.

---

## Còn thiếu
- Màn hình quản lý thiết bị và cảm biến (`/api/v1/devices`, `/api/v1/sensors`). `deviceApi`/`sensorApi` đã có sẵn trong `api/client.ts`.
- User bị khoá vẫn dùng được token đã cấp cho tới khi token hết hạn (`JWT_EXPIRATION`, mặc định 8 giờ). (Đăng nhập Google mới thì bị chặn ngay.)
- Challenge passkey lưu trong bộ nhớ backend (5 phút): chạy nhiều instance backend thì cần chuyển sang Redis.
- Chưa bắt buộc passkey cho OPERATOR/ADMIN (hiện chỉ khuyến khích).
- Lấy số điện thoại Zalo (cần xin quyền riêng từ Zalo) để gửi cảnh báo qua Zalo OA.
- Đăng ký chưa xác minh email và chưa giới hạn số lượt theo IP (backend chưa đọc `X-Forwarded-For` sau nginx).
