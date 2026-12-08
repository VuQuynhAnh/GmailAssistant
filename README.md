# Gmail Assistant (PoC)

App Android cá nhân tự kiểm Gmail định kỳ và phát thông báo, cho máy có thông báo Gmail không đáng tin
(OPPO Find X8, ColorOS 15 bản Trung Quốc). Bản này là **PoC đo khả năng chạy nền**: chu kỳ kiểm thực tế,
số lần hệ thống dừng app, pin và dữ liệu. Không máy chủ, chỉ quyền đọc Gmail (`gmail.readonly`), chỉ lấy metadata.

## Hướng dẫn cài đặt từng bước

**(PC)** làm trên trình duyệt máy tính, **(ĐT)** làm trên điện thoại.

### Bước 1 – Đặt mật khẩu khoá ký (PC, một lần)

1. Mở repo trên GitHub → **Settings** (góc trên bên phải repo).
2. Menu trái: **Secrets and variables → Actions**.
3. **New repository secret**:
   - Name: `ANDROID_KEYSTORE_PASSWORD`
   - Secret: một mật khẩu tự nghĩ (vd 16 ký tự ngẫu nhiên). **Cất ở chỗ an toàn**: mất thì phải tạo khoá mới và cấu hình lại Google Cloud.
4. **Add secret**.

### Bước 2 – Build APK (PC)

1. Tab **Actions** → chọn workflow **Android** bên trái → **Run workflow → Run workflow**.
   Sau này mỗi lần push lên `main` cũng tự build.
2. Chờ khoảng 5–10 phút:
   - ✅ xanh: sang bước 3.
   - ❌ đỏ: bấm vào lần chạy → bấm bước bị đỏ → chép các dòng lỗi để sửa.

Lần build đầu CI tự tạo khoá ký `release-key.p12` và commit vào repo; các lần sau dùng lại, không tạo lại.

### Bước 3 – Lấy SHA-1 và cấu hình Google Cloud (PC, một lần)

**Lấy SHA-1:** vào **Releases** của repo (cột bên phải) → bản `poc-v…`. Phần ghi chú có dòng
`SHA-1 khoá ký: AB:CD:…`; chép chuỗi đó. SHA-1 cũng in trong log bước "Khoá ký cố định" của CI.

**Cấu hình Google Cloud:**

1. Vào https://console.cloud.google.com, đăng nhập tài khoản Google **cá nhân**, tạo project mới (vd `mail-notifier`).
2. Ô tìm kiếm trên cùng gõ **Gmail API** → **Enable**.
3. Vào **Google Auth Platform** (tên cũ là "OAuth consent screen") → **Get started**:
   - App name: tên trung tính, vd `Mail Notifier`. **Không** chứa chữ Google hay Gmail.
   - Support email: email của bạn
   - Audience: **External**
   - Contact email: email của bạn → đồng ý → **Create**
4. Mục **Audience** → bấm **Publish app** để trạng thái thành **In production**.
   Không để Testing: ở Testing quyền hết hạn sau 7 ngày, phải đăng nhập lại.
5. Mục **Clients → Create client**:
   - Application type: **Android**
   - Package name: `app.gmailassistant`
   - SHA-1: dán chuỗi vừa chép
   - **Create**

Mục Data Access không cần thêm scope: app tự xin quyền đọc thư lúc đăng nhập.

### Bước 4 – Cài APK lên điện thoại (ĐT)

1. Tải `gmailassistant.apk`. Repo private nên chọn một trong hai cách:
   - mở GitHub bằng trình duyệt trên điện thoại (đã đăng nhập) → Releases → bấm file APK; hoặc
   - tải về PC rồi chuyển sang điện thoại (cáp, gửi Zalo cho chính mình…).
2. Mở file APK để cài. ColorOS có thể chặn:
   - Hiện cảnh báo nguồn không xác định: cho phép app bạn dùng để mở file.
   - ColorOS bản Trung Quốc thường có chế độ "thuần khiết / bảo vệ cài đặt" chặn APK ngoài cửa hàng:
     có thể phải tạm tắt trong phần bảo mật hoặc cài đặt ứng dụng. Tên menu chưa được kiểm trên ColorOS 15 bản Trung Quốc.

### Bước 5 – Thiết lập app (ĐT)

1. Mở **Gmail Assistant** → **Thêm tài khoản Gmail** → chọn tài khoản.
2. Google báo "Google chưa xác minh ứng dụng này": bấm **Nâng cao → Đi tới Mail Notifier (không an toàn)** → cho phép quyền đọc thư.
   Đây là app bạn tự build nên an toàn.
3. Mục **Quyền hệ thống**: bấm **Cấp** ở từng dòng còn "CHƯA CÓ":
   - Thông báo
   - Báo thức chính xác
   - Bỏ tối ưu pin
4. Bấm **Mở cài đặt app** → trong ColorOS cho phép: chạy nền, tự khởi động, không tối ưu pin.
5. Mở màn đa nhiệm → **khoá** thẻ Gmail Assistant (kéo thẻ xuống hoặc bấm biểu tượng khoá) để không bị giết khi dọn app.
6. Chọn **chế độ A**, bật **Theo dõi**, bấm **Kiểm ngay** một lần và xem mục Số đo có ghi lần kiểm.
7. Gửi thử một thư cho chính mình từ tài khoản khác, xem có thông báo không.

### Bước 6 – Chạy đo

1. Dùng máy bình thường **một ngày ở chế độ A**, rồi **một ngày ở chế độ B**. Trong ngày có lúc để máy nằm yên trên bàn ≥ 2 giờ.
2. Chen vào: đổi Wi-Fi ↔ 4G/5G, bật chế độ máy bay 10 phút, khởi động lại máy một lần.
3. Ghi pin % đầu và cuối mỗi ngày, chụp màn dùng pin và dữ liệu của app trong cài đặt.
4. Cuối cùng bấm **Xuất CSV** để lấy nhật ký.

Mục **Số đo** hiện khoảng cách giữa các lần kiểm theo khung giờ / màn hình / Doze, số lần process chết và lý do.
Nhật ký không ghi địa chỉ email, người gửi, tiêu đề hay token; tài khoản ghi theo số thứ tự (a1, a2).

## Lịch kiểm

- 06:30–22:00: mục tiêu mỗi 1 hoặc 2 phút (chọn trong app).
- 22:00–06:30: mục tiêu mỗi 30 phút.

Đây là mục tiêu. Android/ColorOS quyết định giờ chạy thật; PoC đo xem thực tế giãn tới đâu.

## Build (cho người sửa code)

GitHub Actions (`.github/workflows/android.yml`): Java 17, Gradle 8.11.1.

| Việc | Lệnh (gốc repo) |
|---|---|
| Unit test | `gradle --no-daemon testReleaseUnitTest` |
| Build APK | `gradle --no-daemon assembleRelease` (cần khoá ký và Secret `ANDROID_KEYSTORE_PASSWORD`) |

## Mã nguồn chính (`app/src/main/java/app/gmailassistant/`)

| File | Việc |
|---|---|
| `CheckWindow.kt` | Lịch kiểm theo khung giờ |
| `AlarmScheduler.kt`, `CheckReceiver.kt` | Chuỗi báo thức chính xác (chế độ A) |
| `DayService.kt` | Dịch vụ nền ban ngày (chế độ B) |
| `RecoveryReceiver.kt`, `WatchdogWorker.kt` | Đặt lại lịch sau khởi động lại, cập nhật, chuỗi đứt |
| `CheckRunner.kt` | Một lần kiểm mọi tài khoản, ghi nhật ký |
| `GoogleAuth.kt`, `GmailApi.kt` | Quyền đọc Gmail qua Google Play services, gọi Gmail REST API |
| `MailFilter.kt`, `SeenIds.kt`, `Notifier.kt` | Lọc thư, chống báo trùng, phát thông báo |
| `RunLog.kt`, `Stats.kt`, `DeviceState.kt` | Nhật ký đo và thống kê |
| `MainActivity.kt` | Màn hình duy nhất |
