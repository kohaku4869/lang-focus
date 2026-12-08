# Lặng

Ứng dụng Windows chặn các trang web gây xao nhãng, giúp bạn thoát khỏi doom scrolling.

- **Nhẹ:** lõi viết bằng Rust, chạy nền cả ngày ở khay hệ thống, tốn rất ít RAM và gần như không dùng CPU. Cửa sổ giao diện (React) chỉ được tạo khi bạn mở và bị huỷ khi đóng.
- **Chặn trên mọi trình duyệt:** dùng file `hosts` của Windows, nên có hiệu lực với Chrome, Edge, Firefox, Cốc Cốc…
- **Không cần tài khoản, không gửi dữ liệu đi đâu.** Mọi cấu hình nằm trên máy bạn. Ngoại lệ duy nhất: favicon trong danh sách chặn được lấy qua dịch vụ icon của DuckDuckGo.

## Tải về

Vào mục [Releases](../../releases) và tải:

- `Lang_x.y.z_x64-setup.exe`: bộ cài, tạo shortcut trong Start Menu.
- `lang.exe`: bản chạy trực tiếp, không cần cài.

Khi Windows hỏi quyền Administrator (UAC), bấm **Yes**: app cần quyền này để sửa file `hosts`.

> Windows SmartScreen có thể cảnh báo vì file chưa được ký số. Chọn **More info → Run anyway**.

## Tính năng

| | |
|---|---|
| **Phiên tập trung** | Chọn thời lượng và nhóm trang cần chặn, bấm Bắt đầu. Có thể dừng hoặc thêm 15 phút. |
| **Chế độ nghiêm ngặt** | Phiên nghiêm ngặt không thể dừng sớm. Không thể bớt trang khỏi danh sách chặn cho tới khi hết giờ. |
| **Lịch chặn** | Tự chặn theo khung giờ và ngày trong tuần, hỗ trợ lịch qua đêm (vd 23:00 → 06:30). Có sẵn 4 lịch: Giờ làm việc, Giờ ngủ, Buổi sáng không mạng xã hội, Buổi tối học tập (mặc định tắt). Mọi lịch đều sửa, tắt, xoá được, trừ **lịch nghiêm ngặt trong lúc nó đang chạy**. |
| **Danh sách chặn** | Chia theo nhóm (Mạng xã hội, Video, Tin tức…), có favicon. Dán cả đường link cũng được, app tự lấy tên miền. |
| **Thống kê** | Thời gian tập trung hôm nay, biểu đồ 7 ngày, chuỗi ngày liên tiếp, số phiên hoàn thành. |
| **Chống lách** | Cứ 3 giây app kiểm tra lại file `hosts` và tự phục hồi nếu bị sửa tay. |

## Cách dùng

- Bật **Thống kê → Khởi động cùng Windows**: app sẽ tự chạy ngầm mỗi lần đăng nhập, có quyền admin mà không hỏi UAC (nhờ Task Scheduler).
- Bấm **X** để ẩn cửa sổ, app vẫn chạy ở khay hệ thống. Bấm icon ở khay để mở lại.
- Muốn tắt hẳn: chuột phải icon ở khay → **Thoát**. Các trang đang bị chặn sẽ *vẫn bị chặn* cho tới khi app chạy lại và thấy phiên đã hết giờ.

## Phát triển

Yêu cầu: Node 20+, Rust (stable, MSVC) và Visual Studio C++ Build Tools.

```bash
npm install
npm run tauri dev      # chạy thử, hot reload giao diện
npm run tauri build    # build exe + bộ cài
cd src-tauri && cargo test
```

- Bản debug **không** đòi quyền admin, để `tauri dev` chạy được từ terminal thường. Khi đó app sẽ báo thiếu quyền ghi hosts.
- Chỉ xem giao diện thì chạy `npm run dev` rồi mở http://localhost:1420 trên trình duyệt. Khi không có Tauri, app dùng backend giả trong `src/mock.ts` (không có trong bản build).
- Thử chức năng chặn mà không đụng file hosts thật: đặt `LANGFOCUS_HOSTS_FILE=D:\tmp\hosts` và `LANGFOCUS_HOME=D:\tmp\lang`.

### Cấu trúc

```
src/                  Giao diện React + TypeScript (Vite, lucide icons)
  pages/              Focus · Schedules · Blocklist · Stats
  mock.ts             Backend giả cho chế độ xem trước trên trình duyệt
src-tauri/src/
  main.rs             Khay hệ thống, cửa sổ, lệnh cho UI, luồng chạy nền
  engine.rs           Luật chặn: phiên, lịch, khoá, chuẩn hoá tên miền
  hosts.rs            Ghi/xoá khối `# >>> lang-focus-block` trong file hosts
  config.rs           %ProgramData%\lang-focus\config.json
  system.rs           Tự khởi động (schtasks), chạy lệnh ẩn
```

## Giới hạn

- File hosts không hỗ trợ wildcard, nên app chặn tên miền chính cùng các subdomain phổ biến (`www.`, `m.`, `mobile.`, `web.`).
- Tab đã mở từ trước có thể còn dùng kết nối cũ thêm một lúc. Hãy đóng tab đó hoặc khởi động lại trình duyệt.
- Lặng tạo ra ma sát chứ không phải nhà tù: người có quyền admin vẫn có thể gỡ nó.
