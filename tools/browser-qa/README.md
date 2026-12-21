# Kiểm thử trình duyệt Góc Tin

Công cụ tùy chọn dùng Java 21, Maven và Playwright Java để mở Edge headless với dữ liệu tạm. Không tham gia JAR ứng dụng và không cần cài để chạy Góc Tin.

Tại gốc checkout:

```powershell
.\mvnw.cmd -DskipTests package
.\mvnw.cmd -f tools/browser-qa/pom.xml "-Dgoctin.root=$PWD" test
```

Lần đầu cần tải Playwright và cần Edge đã cài. Các ca hiện có dùng thư viện H2 tạm và chỉ gọi loopback:

- **TranslationBrowserTest:** dịch đoạn tin tiếng Anh mẫu bằng dịch vụ giả, kiểm tra song ngữ và nút gọi giọng Việt qua Web Speech giả.
- **FilterRecoveryBrowserTest:** tắt JS, kiểm tra bộ lọc RSS/YouTube, phân biệt Java với JavaScript, rồi mô phỏng mất phiên và thử đường về trang Bộ lọc. Biểu mẫu cũ không sửa dữ liệu đã lưu.

- **WindowsLauncherTest:** mở bốn lối chạy Windows, kiểm tra cổng bận, bốn kích thước màn hình, bộ giao diện và mở lại dữ liệu mẫu.

- **ReadingSessionBrowserTest:** hai tab có và không có JS, giữ tiến độ sau mở lại, kết thúc sớm và thử thao tác ở mức phóng 2×.

Các lượt thử trình duyệt khác và kết nối thật vẫn cần kiểm tra riêng. Không dùng tài khoản thật trong CI.
