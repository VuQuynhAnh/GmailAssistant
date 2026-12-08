# Gmail Assistant (PoC)

App Android cá nhân tự kiểm Gmail định kỳ và phát thông báo, cho máy có thông báo Gmail không đáng tin
(OPPO Find X8, ColorOS 15 bản Trung Quốc). Bản này là **PoC đo khả năng chạy nền**: chu kỳ kiểm thực tế,
số lần hệ thống dừng app, pin và dữ liệu. Không máy chủ, chỉ quyền đọc Gmail (`gmail.readonly`), chỉ lấy metadata.

## Build

Mỗi lần push lên `main`, GitHub Actions chạy unit test, build APK và đính vào Releases (`poc-v<số>`).
Cần Secret `ANDROID_KEYSTORE_PASSWORD` (mật khẩu tự đặt). Lần build đầu CI tạo khoá ký `release-key.p12` và commit vào repo.
SHA-1 của khoá in trong log bước "Khoá ký cố định" và trong ghi chú bản phát hành.

## Cấu hình Google Cloud (một lần)

1. Tạo project, bật **Gmail API**.
2. OAuth consent screen: User type **External**, publishing status **In production**. Không để Testing: ở Testing quyền hết hạn sau 7 ngày.
   Tên app đặt trung tính, không chứa "Google"/"Gmail". Khi đăng nhập sẽ có màn "ứng dụng chưa được xác minh": bấm Nâng cao → tiếp tục.
3. Credentials → OAuth client ID loại **Android**: package `app.gmailassistant`, SHA-1 lấy từ CI.

## Cài và chạy đo

1. Cài APK. Mở app → **Thêm tài khoản Gmail** → chọn tài khoản → đồng ý quyền đọc thư.
2. Mục **Quyền hệ thống**: cấp Thông báo, Báo thức chính xác, Bỏ tối ưu pin.
3. Trong cài đặt ColorOS: cho app chạy nền đầy đủ, tự khởi động; khoá app trong màn đa nhiệm.
4. Chọn chế độ đo (A: báo thức chính xác; B: dịch vụ nền ban ngày), bật **Theo dõi**.
5. Dùng máy bình thường 24 giờ cho mỗi chế độ. Mục **Số đo** hiện khoảng cách giữa các lần kiểm theo
   khung giờ / màn hình / Doze, số lần process chết và lý do. **Xuất CSV** để gửi nhật ký đi phân tích.

Nhật ký không ghi địa chỉ email, người gửi, tiêu đề hay token; tài khoản ghi theo số thứ tự (a1, a2).

## Lịch kiểm

- 06:30–22:00: mục tiêu mỗi 1 hoặc 2 phút (chọn trong app).
- 22:00–06:30: mục tiêu mỗi 30 phút.

Đây là mục tiêu. Android/ColorOS quyết định giờ chạy thật; PoC đo xem thực tế giãn tới đâu.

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
