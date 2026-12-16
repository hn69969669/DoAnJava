# Góc Tin

Ứng dụng Java để đọc tin và xem video từ các nguồn bạn chọn. Góc Tin gộp bài trùng, lọc theo từ khóa, lưu bài để đọc sau và tạo phiên đọc 5, 10 hoặc 20 bài. **Lịch sử** giúp quay lại nội dung đã mở và tiếp tục từ vị trí đã lưu.

## Chạy từ mã nguồn

Cài **JDK 21**. Không cần cài Maven hoặc H2 riêng; Maven Wrapper tải Maven và các thư viện ở lần build đầu. Chạy lệnh tại thư mục có `pom.xml`.

**Windows (PowerShell)**

```powershell
.\mvnw.cmd -v
.\mvnw.cmd verify
java -jar target/goc-tin-0.1.0-SNAPSHOT.jar --app.sync.scheduled-enabled=true --app.youtube.public-sync-enabled=true
```

**Linux / macOS**

```sh
sh ./mvnw -v
sh ./mvnw verify
java -jar target/goc-tin-0.1.0-SNAPSHOT.jar --app.sync.scheduled-enabled=true --app.youtube.public-sync-enabled=true
```

Mở [http://127.0.0.1:8080](http://127.0.0.1:8080), rồi chọn **Hướng dẫn** trong ứng dụng. Nếu dòng `Java version` của Wrapper không phải 21, đặt `JAVA_HOME` và đưa thư mục `bin` của JDK 21 lên đầu `PATH` ở terminal đang dùng.

GitHub chứa mã nguồn, không kèm JDK, JAR đã build hay thư viện dữ liệu cá nhân. Nếu đang dùng bộ chạy Windows x64 được cung cấp riêng, có thể mở `chay-goc-tin.cmd` trong **bộ chạy** đó. Bộ chạy và bản build từ nguồn có thư mục dữ liệu riêng.

## Dùng nội dung thật

1. **Bản tin:** chọn **Theo dõi 4 báo và tải tin** để thử VnExpress, Thanh Niên, Dân trí và Nhân Dân. Sau đó bấm **Cập nhật RSS ngay** để làm mới các báo đang theo dõi. Vào **Nguồn** để chọn báo và đổi chu kỳ tự động hoặc tắt. Lịch chỉ chạy khi ứng dụng đang mở. Trong **Bộ lọc**, danh sách từ khóa đã lưu hiển thị riêng, không lẫn với phần đang chỉnh.
2. **Video:** chọn **Khóa API YouTube** để lưu khóa của dự án đã bật YouTube Data API v3, rồi thêm Channel ID công khai bắt đầu bằng `UC`. Muốn đồng bộ danh sách kênh đã đăng ký trong tài khoản Google cần thiết lập OAuth chỉ đọc riêng; API key không cấp quyền đó.
3. **Lịch sử:** mở lại bài và video theo ngày trên cùng trình duyệt, địa chỉ/cổng, chế độ và thư viện. Lịch sử không nằm trong gói sao lưu H2. Dùng nút **Giao diện** để chọn sáng, tối, giấy ấm hoặc theo hệ thống.

Nguồn Internet có thể lỗi, giới hạn quota hoặc không cho phát nhúng. Lao Động, Reddit và X không nằm trong phạm vi hiện tại. Chế độ mẫu dùng dữ liệu riêng, không phải chế độ mặc định.

## Đọc và phát triển

| Nội dung | Vị trí |
| --- | --- |
| Hướng dẫn thao tác, khóa API và chế độ mẫu | [docs/chay-goc-tin.md](docs/chay-goc-tin.md) |
| Bản đồ nút bấm, giao diện và luồng code | [docs/doc-ma-nguon.md](docs/doc-ma-nguon.md) |
| Logic Java theo chức năng | [src/main/java/goctin](src/main/java/goctin) |
| Giao diện và migration Flyway | [src/main/resources](src/main/resources) |
| Kiểm thử Java và JavaScript | [src/test](src/test) |
| Tài liệu thành viên và hướng dẫn cho AI | [Others](Others) |

Công nghệ chính: Java 21, Spring Boot MVC, Thymeleaf, Spring Data JPA, H2, Flyway, ROME và YouTube Data API. Ứng dụng chạy cục bộ ở `127.0.0.1`, không có đăng nhập nhiều người.
