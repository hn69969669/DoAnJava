# Hướng dẫn thành viên

## Lần đầu: clone, build, mở ứng dụng

1. Clone hoặc tải **repo mã nguồn** vào một thư mục riêng. Mở terminal tại thư mục có `pom.xml`. Repo này không chứa JAR hoặc Java đóng sẵn.
2. Cài **JDK 21** và kiểm tra `java -version`. Nếu Maven báo 17 hoặc một phiên bản khác, đặt `JAVA_HOME` trỏ đúng thư mục JDK 21 rồi thêm thư mục `bin` của JDK vào đầu `PATH` trong terminal. Không cần cài Maven riêng.
3. Chạy theo hệ điều hành. Lần đầu cần Internet để Wrapper tải Maven và dependency.

**Windows PowerShell**

```powershell
.\mvnw.cmd -v
.\mvnw.cmd verify
java -jar "target/goc-tin-0.1.0-SNAPSHOT.jar" --app.sync.scheduled-enabled=true --app.youtube.public-sync-enabled=true
```

**Linux/macOS**

```sh
sh ./mvnw -v
sh ./mvnw verify
java -jar target/goc-tin-0.1.0-SNAPSHOT.jar --app.sync.scheduled-enabled=true --app.youtube.public-sync-enabled=true
```

Mở [http://127.0.0.1:8080](http://127.0.0.1:8080). Nếu cổng bận, thêm `--server.port=8081` và mở cổng 8081. Dừng bằng Ctrl+C. Khi chạy trực tiếp, H2 lưu ở thư mục `data/` tính từ nơi khởi chạy; thử dữ liệu trắng bằng thư mục làm việc khác và đường dẫn tuyệt đối đến JAR. Không xóa DB của người đang dùng.

## Kiểm tra từ góc nhìn người dùng

- **Tin thật:** chọn **Theo dõi 4 báo và tải tin** nếu chưa theo dõi, hoặc chọn từng báo trong **Nguồn**. Thử **Cập nhật RSS ngay** trên **Bản tin** và đổi chu kỳ tự động trong **Nguồn**. Lịch chỉ chạy khi ứng dụng mở và cờ RSS trong lệnh chạy được bật. Mở một bài, thử lưu từ khóa trong **Bộ lọc** rồi kiểm tra danh sách đã lưu, **Đọc sau** và **Phiên đọc**.
- **Video công khai:** khi cần đồng bộ kênh, dùng API key hợp lệ của dự án Google Cloud đã bật **YouTube Data API v3**. Nhập trong **Video → Khóa API YouTube**, rồi chọn đúng **Channel ID công khai**. Có thể dùng liên kết video mà không nhập khóa, nhưng YouTube quyết định video nào cho nhúng. OAuth chỉ đọc kênh đã đăng ký là cấu hình riêng, không bắt buộc và không thay bằng API key.
- **Lịch sử:** mở bài trong Góc Tin hoặc phát video nhúng rồi vào **Lịch sử** để kiểm tra vị trí lưu được. Tiến độ chỉ nằm trong trình duyệt, theo địa chỉ/cổng, chế độ và thư viện; không đi kèm H2, Git hay tệp sao lưu. Trình duyệt chặn lưu hoặc YouTube không báo tiến độ thì không có vị trí để tiếp tục.
- **Chế độ mẫu:** để kiểm tra không gọi nguồn thật, chạy JAR bằng `--spring.profiles.active=demo --server.port=8081` thay hai cờ lịch. Mở cổng 8081, đồng bộ hai nguồn mẫu, kiểm tra bốn bài và nhập lại không tạo bài trùng. Sau đó thử bộ lọc, lưu bài và nạp video mô phỏng. Chế độ mẫu dùng DB riêng; đạt ca này không chứng minh dịch vụ ngoài hoạt động.

## Gửi thay đổi cho nhóm

- Nhận một đầu việc có kết quả mong đợi. Tạo nhánh riêng từ phiên bản nhóm đã thống nhất; không chỉnh thẳng nhánh chung. Đọc [luồng mã](../docs/doc-ma-nguon.md) để biết lớp nào nhận yêu cầu, xử lý nghiệp vụ và lưu dữ liệu.
- Chạy `mvnw verify` theo lệnh ở trên. Nếu sửa lịch sử hoặc trình phát, dùng **Node.js 22** để chạy thêm:
  
  ```sh
  node --test src/test/js/reading-history-store.test.cjs src/test/js/youtube-playback-history.test.mjs
  ```
- Trong yêu cầu hợp nhất (PR), ghi **phần đã sửa, cách thử, kết quả quan sát và phần chưa thử**. Tách kết quả dữ liệu mẫu, API giả lập và dữ liệu thật. Để một thành viên khác đọc thay đổi và chạy lại ca chính trước khi hợp nhất.
- Kiểm tra danh sách tệp trước khi commit. Không đưa `target/`, `data/`, cache, khóa API, JSON OAuth, token, ảnh lịch sử hoặc gói sao lưu cá nhân lên repo. Không chạy live bằng tài khoản và quota người khác nếu chưa được phép.
