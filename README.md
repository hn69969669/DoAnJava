# Góc Tin

Ứng dụng Java để đọc tin và xem video từ các nguồn bạn chọn. Góc Tin gộp bài trùng, lọc theo từ khóa, lưu bài để đọc sau và tạo phiên đọc từ 1 đến 20 bài, chọn nguồn, đặt từ khóa riêng và xem trước. **Lịch sử** giúp quay lại nội dung đã mở và tiếp tục từ vị trí đã lưu.

## Mở trên Windows

Sau khi build, mở một trong các tệp tại thư mục chứa `pom.xml`. Trình duyệt mở Bản tin khi ứng dụng sẵn sàng. Khi cần mở lại hướng dẫn đầu tiên, chọn **Thiết lập** ngay cạnh tiêu đề Bản tin. Nhấn Ctrl+C trong cửa sổ chạy để dừng.

| Lối mở | Thư viện |
| --- | --- |
| [chay-goc-tin.cmd](chay-goc-tin.cmd) | Dùng lại thư viện Windows cũ trong `%LOCALAPPDATA%\GocTin-Portable\normal\data`, cổng 8080 |
| [CHAY_THUONG.cmd](CHAY_THUONG.cmd) | Hồ sơ thường mặc định, cổng 8080 |
| [MO_GOC_TIN_CA_NHAN.cmd](MO_GOC_TIN_CA_NHAN.cmd) | Hồ sơ cá nhân `youtube-ca-nhan`, cổng 8096 |
| [CHAY_HO_SO.cmd](CHAY_HO_SO.cmd) | Chọn chế độ và đặt tên hồ sơ |
| [CHAY_DEMO.cmd](CHAY_DEMO.cmd) | Demo ngoại tuyến. Dùng `chay-demo.cmd` để mở lại demo portable cũ |

Các hồ sơ mới nằm trong `%USERPROFILE%\GocTin\v2`. Mỗi hồ sơ có H2 và tùy chọn đọc riêng. Chế độ thường và cá nhân dùng chung kết nối Google chỉ đọc của tài khoản Windows để xem các kênh đã đăng ký. Demo chạy ngoại tuyến, không dùng kết nối Google.

Đặt `APP_OPEN_BROWSER=false` để tự mở trình duyệt. Các tệp CMD ưu tiên Java 21 đã cài. Khi dùng runtime đi kèm trên máy khác, chọn đường dẫn không dấu nếu JVM không nạp được DLL.

## Chạy từ mã nguồn

Cài **JDK 21**. Không cần cài Maven hoặc H2 riêng; Maven Wrapper tải Maven và các thư viện ở lần build đầu. Chạy lệnh tại thư mục có `pom.xml`.

**Windows (PowerShell)**

```powershell
.\mvnw.cmd -v
.\mvnw.cmd verify
java -jar target/goc-tin-0.1.0-SNAPSHOT.jar --app.sync.scheduled-enabled=true
```

**Linux / macOS**

```sh
sh ./mvnw -v
sh ./mvnw verify
java -jar target/goc-tin-0.1.0-SNAPSHOT.jar --app.sync.scheduled-enabled=true
```

Mở [http://127.0.0.1:8080](http://127.0.0.1:8080), rồi chọn **Hướng dẫn** trong ứng dụng. Nếu dòng `Java version` của Wrapper không phải 21, đặt `JAVA_HOME` và đưa thư mục `bin` của JDK 21 lên đầu `PATH` ở terminal đang dùng.

GitHub chỉ chứa mã nguồn và tài liệu. Trước khi mở các tệp CMD trên máy mới, hãy chạy Maven Wrapper với JDK 21. Xem [hướng dẫn chi tiết](docs/chay-goc-tin.md).

## Dùng nội dung thật

1. **Bản tin:** chọn **Theo dõi 4 báo và tải tin** để thử VnExpress, Thanh Niên, Dân trí và Nhân Dân. Sau đó bấm **Cập nhật RSS ngay** để làm mới các báo đang theo dõi. Vào **Nguồn** để chọn báo và đổi chu kỳ tự động hoặc tắt. Lịch chỉ chạy khi ứng dụng đang mở. Người mới có thể chọn chủ đề gợi ý ngay trên Bản tin hoặc bỏ qua. Trong **Bộ lọc**, chọn áp dụng cho **Bài báo RSS**, **Video YouTube** hoặc **Cả hai** rồi lưu. Danh sách đã lưu hiển thị riêng với phần đang chỉnh.
2. **Video** mở **Kênh đã đăng ký** và [kết nối Google chỉ đọc](docs/chay-goc-tin.md#3-youtube). Danh sách tự tải từ tài khoản Google. Chỉ cần tệp JSON cấu hình ứng dụng khi thiết lập lần đầu. Khi quyền hết hạn, bấm **Kết nối lại** để dùng cấu hình đã lưu.
3. **Lịch sử:** mở lại bài và video theo ngày trên cùng trình duyệt, địa chỉ/cổng, chế độ và thư viện. Lịch sử không nằm trong gói sao lưu H2. Dùng nút **Giao diện** để chọn sáng, tối, giấy ấm hoặc theo hệ thống.

Nguồn Internet có thể lỗi, giới hạn quota hoặc không cho phát nhúng. Lao Động, Reddit và X không nằm trong phạm vi hiện tại. Chế độ mẫu dùng dữ liệu riêng, không phải chế độ mặc định.

Tin quốc tế: theo dõi RSS tiếng Anh trong **Nguồn**, mở bài để đọc nguyên văn, bản dịch Việt hoặc song ngữ, và nghe bằng giọng trên thiết bị. Dịch tiêu đề và đoạn tóm tắt cần [bật dịch vụ dịch](docs/chay-goc-tin.md#đọc-báo-tiếng-anh-dịch-và-nghe).

## Đọc và phát triển

| Nội dung | Vị trí |
| --- | --- |
| Hướng dẫn thao tác, khóa API và chế độ mẫu | [docs/chay-goc-tin.md](docs/chay-goc-tin.md) |
| Bản đồ nút bấm, giao diện và luồng code | [docs/doc-ma-nguon.md](docs/doc-ma-nguon.md) |
| Logic Java theo chức năng | [src/main/java/vn/goctin](src/main/java/vn/goctin) |
| Giao diện và migration Flyway | [src/main/resources](src/main/resources) |
| Kiểm thử Java và JavaScript | [Java](src/test/java), [Python](Others/tests/python), [JavaScript](src/test/js) |
| Tài liệu thành viên và hướng dẫn cho AI | [Others](Others) |

Công nghệ chính: Java 21, Spring Boot MVC, Thymeleaf, Spring Data JPA, H2, Flyway, ROME và YouTube Data API. Ứng dụng chạy cục bộ ở `127.0.0.1`, không có đăng nhập nhiều người.

## Kiểm tra

Dùng `python Others/automation/verify.py --offline` sau khi tải đủ dependency. Lệnh kiểm tra JAR với H2 tạm, nguồn mẫu, thao tác lưu, phiên đọc và khởi động lại. Dùng `python Others/automation/verify_libraries.py` để kiểm tra tách hồ sơ. CI cũng chạy kiểm thử JavaScript, Java và Python. Xem [thiết kế](docs/THIET_KE_KY_THUAT.md) và [tiến độ](TIEN_DO.md).

## Nghiệm thu bản V10

[Bản chỉ dùng kênh đã đăng ký](Others/kiem-thu/goal/subscriptions/checks.txt) đã được kiểm tra với H2 tạm, Google mô phỏng và cả ba lối mở Windows. Chưa kiểm tra lại tài khoản thật trên bản này.

Xem [biên bản bản 7c trước khi đổi phạm vi YouTube](Others/kiem-thu/goal/7c/NGHIEM_THU.md), [kịch bản 5 phút và Q1–Q7](docs/BAO_VE_GOAL.md) và [cách dùng](docs/chay-goc-tin.md#đọc-và-đánh-dấu-ở-bản-v10). Từ checkout có pom.xml, các CMD dùng `target/goc-tin-0.1.0-SNAPSHOT.jar`. Để đối chiếu bản đã kiểm tra, chạy `Get-FileHash .\target\goc-tin-0.1.0-SNAPSHOT.jar` trước khi dựng lại. JAR mới có thể có mã băm khác.

Tắt JavaScript vẫn mở bài, lọc, dùng Đọc sau, xử lý phiên và lưu hoặc ẩn video đăng ký khi xác định được chủ. Phiên chốt tối đa 1–20 bài RSS chưa đọc. Video không nằm trong phiên. H2 tự sao lưu trước khi nâng cấp dữ liệu đã có. Giữ riêng bản sao này.
