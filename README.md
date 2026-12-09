# Gmail Assistant (PoC)

App Android cá nhân tự kiểm Gmail định kỳ và phát thông báo, cho máy có thông báo Gmail không đáng tin
(OPPO Find X8, ColorOS 15 bản Trung Quốc). Bản này là **PoC đo khả năng chạy nền**: chu kỳ kiểm thực tế,
số lần hệ thống dừng app, pin và dữ liệu. Không máy chủ, chỉ quyền đọc Gmail (`gmail.readonly`), chỉ lấy metadata.

<!-- BUILD:START -->
## Bản mới nhất

*(CI tự cập nhật mục này sau mỗi lần build, đừng sửa tay.)*

- Phiên bản: **0.1.11** (build #11, commit `e68efb8`, 2026-12-09 11:09 (giờ VN))
- Tải APK: [gmailassistant.apk](https://github.com/VuQuynhAnh/GmailAssistant/releases/latest/download/gmailassistant.apk) (repo private, cần đăng nhập GitHub; chưa có bản công khai vì chưa đặt Secret RELEASES_TOKEN)
- Thay đổi: xem [Releases](https://github.com/VuQuynhAnh/GmailAssistant/releases)
- SHA-1 khoá ký (OAuth client Android): `FF:A4:2C:DC:0E:3E:6B:B1:CF:C9:A8:67:91:52:67:6C:93:C9:C2:35`
<!-- BUILD:END -->

## Tự động build và phát hành (CI/CD)

Mỗi lần push code lên nhánh `main`, GitHub Actions (`.github/workflows/android.yml`) tự chạy:

1. Unit test. Sai thì dừng, không phát hành.
2. Build APK, ký bằng khoá cố định `release-key.p12` (lần đầu CI tự tạo và commit vào repo).
3. Tạo bản phát hành `poc-v<số build>` trên GitHub, đính `gmailassistant.apk`, ghi chú kèm SHA-1 và danh sách thay đổi.
4. Cập nhật mục **Bản mới nhất** ở trên (commit tự động có `[skip ci]` nên không build lặp).

Chỉ sửa file `.md` thì không build lại. Muốn build tay: tab **Actions** → workflow **Android** → **Run workflow**.
Điện thoại đã cài app thì tải APK mới và cài đè lên, dữ liệu giữ nguyên.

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

1. Push code lên `main` là tự build. Lần đầu (hoặc muốn build lại) thì vào tab **Actions** → chọn workflow **Android** bên trái → **Run workflow → Run workflow**.
2. Chờ khoảng 5–10 phút:
   - ✅ xanh: sang bước 3.
   - ❌ đỏ: bấm vào lần chạy → bấm bước bị đỏ → chép các dòng lỗi để sửa.

Lần build đầu CI tự tạo khoá ký `release-key.p12` và commit vào repo; các lần sau dùng lại, không tạo lại.

### Bước 3 – Lấy SHA-1 và cấu hình Google Cloud (PC, một lần)

**Lấy SHA-1:** xem mục **Bản mới nhất** ở đầu README, hoặc ghi chú của bản phát hành trong **Releases**
(dòng `SHA-1 khoá ký: AB:CD:…`). SHA-1 cũng in trong log bước "Khoá ký cố định" của CI. Khoá không đổi nên SHA-1 không đổi giữa các bản.

**Cấu hình Google Cloud:**

1. Vào https://console.cloud.google.com, đăng nhập tài khoản Google **cá nhân**, tạo project mới (vd `mail-notifier`).
2. Ô tìm kiếm trên cùng gõ **Gmail API** → **Enable**.
3. Vào **Google Auth Platform** (tên cũ là "OAuth consent screen") → **Get started**:
   - App name: tên trung tính, vd `Mail Notifier`. **Không** chứa chữ Google hay Gmail.
   - Support email: email của bạn
   - Audience: **External**
   - Contact email: email của bạn → đồng ý → **Create**
4. Mục **Audience**:
   - **Test users → Add users**: thêm mọi địa chỉ Gmail sẽ dùng trong app → **Save**. Ở trạng thái Testing, tài khoản không có trong danh sách này bị Google từ chối.
   - (Tuỳ chọn) **Publish app** để thành **In production**, khi đó quyền không hết hạn.
     Đã gặp (2026-12-09): nút Publish bị khoá với câu "must complete your configuration on the Branding page", dù Branding đã đủ các ô bắt buộc. Nhiều khả năng Google cần thêm trang chủ và chính sách bảo mật công khai.
     Tạm thời để Testing: quyền hết hạn sau 7 ngày, app báo "Cần cấp lại quyền", bấm **Cấp lại** ở tab Tài khoản.
5. Mục **Clients → Create client**:
   - Application type: **Android**
   - Package name: `app.gmailassistant`
   - SHA-1: dán chuỗi vừa chép
   - **Create**

Mục Data Access không cần thêm scope: app tự xin quyền đọc thư lúc đăng nhập.

**Google Chat (chỉ tài khoản công ty Workspace, tuỳ chọn):**

6. Ô tìm kiếm gõ **Google Chat API** → **Enable**.
7. Trong trang Google Chat API → tab **Configuration**: App name (vd `Mail Notifier`), Avatar URL (ảnh bất kỳ, vd `https://www.gstatic.com/images/branding/product/2x/chat_48dp.png`), Description; **bỏ chọn** các tính năng tương tác (Interactive features) → **Save**. Chat API trả 404 cho mọi lời gọi nếu chưa có bước này.
8. Trên điện thoại: tab **Tài khoản** → **Cấp quyền Chat** ở tài khoản công ty. Lần kiểm đầu chỉ lấy mốc; từ lần sau báo tin mới.

App chỉ đọc: danh sách phòng, tin, mình là thành viên nào, cài đặt thông báo và mốc đã đọc của từng phòng. IT công ty có thể chặn Chat riêng với Gmail; khi đó app báo và ngừng tự kiểm Chat của tài khoản đó.

### Bước 4 – Cài APK lên điện thoại (ĐT)

1. Tải `gmailassistant.apk`. Repo private nên phải đăng nhập GitHub; chọn một trong hai cách:
   - mở GitHub bằng trình duyệt trên điện thoại (đã đăng nhập) → bấm link **Tải APK** trong mục **Bản mới nhất**
     (hoặc Releases → bản mới nhất → Assets → `gmailassistant.apk`); hoặc
   - tải về PC rồi chuyển sang điện thoại (cáp, gửi Zalo cho chính mình…).
2. Mở file APK để cài. ColorOS có thể chặn:
   - Hiện cảnh báo nguồn không xác định: cho phép app bạn dùng để mở file.
   - ColorOS bản Trung Quốc thường có chế độ "thuần khiết / bảo vệ cài đặt" chặn APK ngoài cửa hàng:
     có thể phải tạm tắt trong phần bảo mật hoặc cài đặt ứng dụng. Tên menu chưa được kiểm trên ColorOS 15 bản Trung Quốc.

### Bước 5 – Thiết lập app (ĐT)

Mở **Gmail Assistant**. Lần đầu app vào thẳng tab **Hướng dẫn**: làm lần lượt từng bước, bước xong tự có dấu ✓.

1. **Google Cloud:** bước 1 của tab Hướng dẫn có nút mở thẳng từng trang cần làm. Package `app.gmailassistant` và SHA-1 lấy ở Bước 3 (app không hiện các giá trị này).
2. **Thêm tài khoản:** chọn tài khoản → Google báo "Google chưa xác minh ứng dụng này" → **Nâng cao → Đi tới Mail Notifier (không an toàn)** → cho phép quyền đọc thư. Đây là app bạn tự build nên an toàn.
   Lỗi thì app hiện mã và cách xử lý (bảng dưới).
3. Cấp quyền: thông báo, báo thức chính xác, bỏ tối ưu pin (mỗi dòng có nút Cấp).
4. **Mở cài đặt app** → trong ColorOS cho phép chạy nền và tự khởi động; khoá thẻ Gmail Assistant ở màn đa nhiệm.
5. Bật thông báo nổi / màn khoá của kênh **Thư mới** (ColorOS hay tắt sẵn) → **Gửi thử**.
6. **Bật theo dõi**. Chỉnh giờ thông báo ở tab **Tài khoản** nếu cần. Tuỳ chọn: thêm tiện ích.

| Mã lỗi khi thêm tài khoản | Nghĩa | Xử lý |
|---|---|---|
| 10 | Google không nhận ra app | Bước 3: OAuth client Android đúng package `app.gmailassistant` và đúng SHA-1; đã bật Gmail API |
| Màn Google báo "access_denied" / đóng không kết quả | App đang ở Testing mà tài khoản chưa là test user | Audience → Test users → thêm địa chỉ đó |
| 16 / 12501 | Đã huỷ ở màn Google | Thêm lại, bấm Cho phép |
| 7 | Không có mạng | Kiểm kết nối |
| HTTP 403 khi thêm | Gmail API chưa bật | Bật Gmail API trong project |
| "Bị IT công ty chặn" (tài khoản công ty) | Quản trị viên Workspace chặn app đọc Gmail | Chỉ IT mở được. App báo một lần rồi ngừng tự kiểm tài khoản đó; bấm Kiểm ngay hoặc Cấp lại quyền để thử lại |

### Màn hình app

| Tab | Nội dung |
|---|---|
| Tổng quan | Bật/tắt theo dõi, đang trong hay ngoài giờ thông báo, việc cần xử lý, **lần kiểm gần nhất**, lần kế tiếp, Kiểm ngay, phiên bản + **Cập nhật** |
| Tài khoản | Tài khoản (Gmail + Chat, Cấp lại quyền, Cấp quyền Chat, Xoá, Thêm), **giờ thông báo**, chu kỳ và chế độ A/B, quyền và thông báo thử, Xuất CSV nhật ký |
| Hướng dẫn | Các bước thiết lập quan trọng kèm nút mở thẳng trang cần làm, tự đánh dấu bước đã xong |

Giao diện theo Material You: Android 12+ lấy màu theo hình nền, cả trong app và tiện ích.

**Tiện ích màn hình chính:** tab Hướng dẫn → **Thêm tiện ích**. Launcher không hỗ trợ thì thêm tay: giữ tay lên chỗ trống ở màn hình chính → Tiện ích → Gmail Assistant.
Tiện ích hiện trạng thái, giờ kiểm gần nhất, số thư đã báo, giờ kiểm kế tiếp; nút ↻ kiểm ngay. Nó chỉ cập nhật sau mỗi lần kiểm, không tự đánh thức máy.

### Cập nhật ngay trong app

Trong app không phải nhập gì: tab **Tổng quan** → **Kiểm tra bản mới → Cập nhật ngay** (mở app cũng tự hỏi, tối đa 6 giờ một lần).
App tải APK từ repo **công khai** `VuQuynhAnh/GmailAssistant-releases`, repo này chỉ chứa APK; mã nguồn và khoá ký vẫn ở repo private này.
Lần đầu Android bắt cho phép app "cài ứng dụng không rõ nguồn"; hệ thống có thể hỏi xác nhận khi cài. Dữ liệu giữ nguyên.

Thiết lập một lần trên PC để CI đẩy được APK sang repo công khai:

1. GitHub → **New repository** → tên `GmailAssistant-releases`, chọn **Public**, tích **Add a README file** (repo trống thì không tạo được bản phát hành).
2. **Settings → Developer settings → Personal access tokens → Fine-grained tokens → Generate new token**: Repository access **Only select repositories** → `GmailAssistant-releases`; Permissions → **Contents: Read and write**. Đặt hạn tuỳ ý, hết hạn thì tạo token mới và dán lại ở bước 3.
3. Repo `GmailAssistant` (private) → **Settings → Secrets and variables → Actions → New repository secret**: tên `RELEASES_TOKEN`, giá trị là token vừa tạo.
4. Tab **Actions** → workflow **Android** → **Run workflow** để có bản công khai đầu tiên.

Chưa đặt Secret thì CI vẫn build và phát hành ở repo private, chỉ bỏ qua bước công khai (có cảnh báo). Ghi chú bản phát hành công khai gồm cách cài, SHA-1 khoá ký (không bí mật) và tiêu đề các commit.

### Bước 6 – Chạy đo

1. Dùng máy bình thường **một ngày ở chế độ A**, rồi **một ngày ở chế độ B**. Trong ngày có lúc để máy nằm yên trên bàn ≥ 2 giờ.
2. Chen vào: đổi Wi-Fi ↔ 4G/5G, bật chế độ máy bay 10 phút, khởi động lại máy một lần.
3. Ghi pin % đầu và cuối mỗi ngày, chụp màn dùng pin và dữ liệu của app trong cài đặt.
4. Cuối cùng vào tab **Tài khoản** → **Nhật ký đo → Xuất CSV** rồi phân tích trên máy tính (cột `trigger` để loại lần bấm tay).

App không có màn số đo, chỉ ghi file nhật ký và tự xoá bản ghi quá 7 ngày, nên không nặng máy.
Nhật ký không ghi địa chỉ email, người gửi, tiêu đề hay token; tài khoản ghi theo số thứ tự (a1, a2).

## Giờ thông báo

- Một hay nhiều khung giờ, dùng chung cho mọi ngày (tab Tài khoản). Mặc định 06:30–22:00.
- Trong khung: mục tiêu kiểm mỗi 1 hoặc 2 phút (chọn trong app).
- Ngoài khung: không kiểm, không báo. Đầu khung kế tiếp app kiểm ngay và báo gộp thư chưa đọc, chỉ kêu một lần.

Đây là mục tiêu. Android/ColorOS quyết định giờ chạy thật; PoC đo xem thực tế giãn tới đâu.

## Build (cho người sửa code)

GitHub Actions (`.github/workflows/android.yml`): Java 17, Gradle 8.11.1.

| Việc | Lệnh (gốc repo) |
|---|---|
| Unit test | `gradle --no-daemon testReleaseUnitTest` |
| Build APK | `gradle --no-daemon assembleRelease` (cần khoá ký và Secret `ANDROID_KEYSTORE_PASSWORD`) |

Khi sửa workflow hoặc README: giữ hai dòng chú thích ẩn BUILD:START / BUILD:END bao quanh mục Bản mới nhất, CI dựa vào đó để ghi bản mới nhất.

Bẫy giao diện (Compose, Kotlin 2.x bật strong skipping):
- Mỗi tab đọc `a.tick.intValue` rồi tính **mọi** giá trị lấy từ Prefs hay hệ thống thành biến cục bộ, **trước** các lambda nội dung (`SectionCard { … }`).
- Lambda chỉ bắt `MainActivity` được ghi nhớ và bị bỏ qua khi vẽ lại, nên đọc Prefs bên trong nó sẽ hiện dữ liệu cũ.

## Mã nguồn chính (`app/src/main/java/app/gmailassistant/`)

| File | Việc |
|---|---|
| `NotifySchedule.kt` | Giờ thông báo, lần kiểm kế tiếp |
| `AlarmScheduler.kt`, `CheckReceiver.kt` | Chuỗi báo thức chính xác (chế độ A) |
| `DayService.kt` | Dịch vụ nền trong giờ thông báo (chế độ B) |
| `RecoveryReceiver.kt`, `WatchdogWorker.kt` | Đặt lại lịch sau khởi động lại, cập nhật, chuỗi đứt |
| `CheckRunner.kt` | Một lần kiểm mọi tài khoản, ghi nhật ký |
| `GoogleAuth.kt`, `GmailApi.kt` | Quyền đọc Gmail qua Google Play services, gọi Gmail REST API |
| `ChatApi.kt`, `ChatFilter.kt` | Đọc Google Chat (tài khoản Workspace), lọc tin theo cài đặt thông báo từng phòng |
| `MailFilter.kt`, `SeenIds.kt`, `Notifier.kt`, `MailText.kt` | Lọc thư, chống báo trùng, phát thông báo (tên người gửi, đoạn trích, gom theo tài khoản) |
| `RunLog.kt`, `DeviceState.kt` | Nhật ký đo (xuất CSV, giữ 7 ngày) |
| `RunSummary.kt` | Tóm tắt lần kiểm gần nhất và lời hiển thị cho mã kết quả |
| `StatusWidget.kt` | Tiện ích màn hình chính |
| `AuthError.kt` | Giải thích lỗi thêm tài khoản |
| `Updater.kt`, `UpdateVersion.kt`, `InstallReceiver.kt` | Cập nhật trong app từ repo phát hành công khai |
| `MainActivity.kt`, `ui/` | Màn hình 3 tab (`ui/*Tab.kt`, theme Material You `ui/Theme.kt`); Activity giữ trạng thái và hành động |
