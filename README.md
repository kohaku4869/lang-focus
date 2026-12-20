# Lặng

Chặn các trang web và ứng dụng gây xao nhãng, giúp bạn thoát khỏi doom scrolling. Có bản **Windows** và **Android**.

| | Windows | Android |
|---|---|---|
| **Chặn gì** | Trang web, trên mọi trình duyệt | Ứng dụng (bị cắt mạng) và trang web (trong trình duyệt) |
| **Cơ chế** | File `hosts` của Windows | VPN nội bộ chỉ áp lên app bị chặn và trình duyệt |
| **Quyền cần** | Administrator | Quyền VPN. **Không** cần Trợ năng (Accessibility) |
| **Công nghệ** | Rust + Tauri + React | Kotlin + Jetpack Compose |
| **Mã nguồn** | [`desktop/`](desktop) | [`android/`](android) |

Cả hai bản có chung các tính năng: phiên tập trung, **chế độ nghiêm ngặt**, **lịch chặn** theo giờ (có sẵn Giờ làm việc, Giờ ngủ…), nhóm chặn và thống kê. Không cần tài khoản, mọi dữ liệu nằm trên máy bạn.

## Tải về

Vào mục [Releases](../../releases):

- **Windows:** `Lang_x.y.z_x64-setup.exe` (bộ cài) hoặc `lang.exe` (chạy trực tiếp).
- **Android:** `Lang-android-x.y.z.apk`.

## Windows

- Khi Windows hỏi quyền Administrator (UAC), bấm **Yes**: app cần quyền này để sửa file `hosts`.
- SmartScreen có thể cảnh báo vì file chưa được ký số. Chọn **More info → Run anyway**.
- Bật **Thống kê → Khởi động cùng Windows** để app tự chạy ngầm khi đăng nhập, không phải bấm UAC.
- Bấm **X** chỉ ẩn cửa sổ, app vẫn chạy ở khay hệ thống. Muốn tắt hẳn: chuột phải icon ở khay → **Thoát**.
- Cứ 3 giây app kiểm tra lại file `hosts` và tự phục hồi nếu bị sửa tay.
- **Chế độ "Chỉ cho phép" (thử nghiệm):** trong phiên hoặc lịch ở chế độ này, chỉ dùng được các ứng dụng và trang web trong **Danh sách cho phép**.
  - App khác bị thu nhỏ, và bạn được đưa về app được phép gần nhất.
  - Tab trình duyệt được giới hạn bằng tiện ích trong thư mục `desktop/extension`, hỗ trợ Chrome, Edge, Cốc Cốc, Brave. Cài bằng "Tải tiện ích đã giải nén".
  - Trình duyệt chưa có tiện ích bị coi là không được phép.
- Favicon trong danh sách chặn được lấy qua dịch vụ icon của DuckDuckGo. Đây là lúc duy nhất bản Windows gửi dữ liệu (tên miền) ra ngoài.

## Android

Các app chặn kiểu Opal thường cần quyền **Trợ năng (Accessibility)**, khiến nhiều app ngân hàng từ chối chạy. Lặng dùng cách khác:

- Nó tạo một **VPN nội bộ** chỉ áp lên các app bị chặn (TikTok, Facebook, YouTube…) rồi bỏ hết gói tin của chúng. Các app đó vẫn mở được nhưng không tải được nội dung.
- App ngân hàng và mọi app khác **hoàn toàn không đi qua VPN** này.

**Chặn trang web:** khi có trang web cần chặn, các trình duyệt (Chrome, Mi Browser, Edge…) được đưa vào VPN kèm một **proxy chạy ngay trong máy**.
- Proxy chỉ đọc tên trang. Trang bị chặn thì từ chối, trang khác thì cho qua.
- Nội dung HTTPS vẫn được mã hoá đầu cuối, Lặng không đọc được.
- Chặn cả tên miền con.
- Trình duyệt không tuân theo proxy hệ thống sẽ mất mạng trong lúc chặn.
- Cần Android 10 trở lên.

**Tự cập nhật:** Lặng kiểm tra GitHub Releases mỗi ngày và khi mở app; có bản mới thì tự tải và cài.
- Lần đầu cần cho phép "Cài ứng dụng không rõ nguồn" cho Lặng.
- Từ lần thứ hai, trên Android 12 trở lên, có thể cài thẳng không cần bấm.
- Android chỉ cài đè khi file được ký cùng khoá, nên không ai giả mạo bản cập nhật được.
- Tắt được trong **Thống kê → Tự động cập nhật**.

**Lặng dùng mạng cho:**
- Kiểm tra và tải bản cập nhật từ GitHub.
- Lấy favicon trang web từ DuckDuckGo.
- Chuyển tiếp kết nối trình duyệt tới các trang không bị chặn.

Lặng không gửi dữ liệu nào khác ra ngoài.

**Cài đặt:** tải file `.apk` rồi mở để cài. Nếu ROM chặn cài app ngoài (ví dụ "chế độ thuần tuý" trên HyperOS), hãy tắt chế độ đó trong Cài đặt.

**ROM nội địa Trung Quốc (HyperOS, ColorOS…):** hệ điều hành hay tắt app chạy nền. Vào **Thống kê → Thiết lập cho HyperOS** và làm đủ các bước:
1. Cấp quyền VPN.
2. Bật thông báo.
3. Bật tự khởi động (自启动).
4. Đặt tiết kiệm pin thành "Không hạn chế".
5. Khoá Lặng trong đa nhiệm.

**Lưu ý:**
- Android chỉ chạy được **một VPN mỗi lúc**. Khi bạn bật VPN khác, Lặng tạm ngưng chặn và sẽ nhắc bạn bật lại.
- Với phiên hoặc lịch nghiêm ngặt, nếu bạn ngắt VPN của Lặng trong Cài đặt, nó sẽ tự kết nối lại. Nhưng bật một VPN khác thì vẫn thoát chặn được.
- Với trang HTTPS bị chặn, trình duyệt hiện lỗi của chính nó (vd `ERR_TUNNEL_CONNECTION_FAILED`) thay vì trang thông báo của Lặng.

## Phát triển

### Windows (`desktop/`)

Yêu cầu: Node 20+, Rust (stable, MSVC), Visual Studio C++ Build Tools.

```bash
cd desktop
npm install
npm run tauri dev      # chạy thử
npm run tauri build    # build exe + bộ cài
cd src-tauri && cargo test
```

- Chỉ xem giao diện thì chạy `npm run dev` rồi mở http://localhost:1420. Khi không có Tauri, app dùng backend giả trong `src/mock.ts`.
- Thử chặn mà không đụng file hosts thật: đặt `LANGFOCUS_HOSTS_FILE=D:\tmp\hosts` và `LANGFOCUS_HOME=D:\tmp\lang`.
- Theo chuẩn của Tauri: `src/` là giao diện React, `src-tauri/` là lõi Rust (file hosts, lịch, khay hệ thống).

### Android (`android/`)

Yêu cầu: JDK 17+ và Android SDK (platform 37.2, build-tools 36.1). Ghi đường dẫn SDK vào `android/local.properties` (`sdk.dir=...`).

```bash
cd android
./gradlew testDebugUnitTest   # test luật chặn
./gradlew assembleDebug       # APK debug
./gradlew assembleRelease     # APK release (ký bằng keystore.properties nếu có)
```

Ký bản release: tạo `android/keystore.properties` (không commit) gồm `storeFile`, `storePassword`, `keyAlias`, `keyPassword`.

Phát hành bản mới:
1. Tăng `versionCode` và `versionName` trong `android/app/build.gradle.kts`.
2. Tạo release trên GitHub với tag `android-vX.Y.Z`, đính kèm file `.apk`.

App đã cài sẽ tự nhận bản mới.

```
android/app/src/main/java/vn/langfocus/
  model/   Engine.kt (luật chặn, giống desktop/src-tauri/src/engine.rs), Store.kt, Model.kt
  block/   BlockVpnService.kt (VPN nuốt gói tin), WebProxy.kt (proxy lọc web), Blocker.kt (đồng bộ + hẹn giờ)
  update/  Updater.kt (tự cập nhật từ GitHub Releases, tag android-vX.Y.Z)
  ui/      Màn hình Compose: Tập trung, Lịch, Ứng dụng, Thống kê
```

## Giới hạn

- **Windows:** file `hosts` không hỗ trợ wildcard, nên chỉ chặn tên miền chính và các subdomain phổ biến (`www.`, `m.`, `mobile.`, `web.`). Tab đã mở trước có thể còn dùng kết nối cũ một lúc.
- **Cả hai bản:** Lặng tạo ra ma sát chứ không phải nhà tù. Người có quyền admin (Windows) hoặc gỡ được app (Android) vẫn thoát được.
