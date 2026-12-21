# Góc Tin

Ứng dụng Java chạy trên máy cá nhân để đọc báo và xem video từ các nguồn bạn chủ động theo dõi. Góc Tin lọc nội dung, gộp bài trùng và tạo phiên đọc tối đa 20 bài. Lịch sử trên trình duyệt giúp mở lại bài hoặc video đang xem dở.

## Bắt đầu

Cần **JDK 21**. Dùng Maven Wrapper đi kèm; không cần cài thêm Maven hoặc máy chủ H2. Lần build đầu cần mạng để tải phụ thuộc. Kiểm tra dòng `Java version` của Wrapper trước khi build.

| Việc cần làm | Windows (PowerShell) | Linux / macOS |
| --- | --- | --- |
| Xem Java và Maven đang dùng | `.\mvnw.cmd -v` | `./mvnw -v` |
| Build và kiểm thử | `.\mvnw.cmd verify` | `./mvnw verify` |
| Mở bản chạy | `.\CHAY_HO_SO.cmd` | `java -jar target/goc-tin-0.1.0-SNAPSHOT.jar --app.sync.scheduled-enabled=true` |

Mở [http://127.0.0.1:8080](http://127.0.0.1:8080) với cấu hình mặc định. Trên Windows, `CHAY_HO_SO.cmd` cho chọn thư viện thường, cá nhân hoặc mẫu; nếu đã có kho portable cũ, xem [cách mở lại](docs/chay-goc-tin.md). Không chạy hai tiến trình cùng ghi một thư viện.

- **Tin thật:** chọn báo trong **Nguồn** rồi bấm **Cập nhật RSS ngay**. Bộ lọc có phạm vi RSS, YouTube hoặc cả hai.
- **YouTube:** chọn **Kết nối Google** để đọc các kênh đã đăng ký. Không nhập ID từng kênh. Thiết lập mới có thể cần tệp cấu hình OAuth của ứng dụng.
- **Thử không mạng:** chọn hồ sơ mẫu. App dùng dữ liệu mẫu riêng, không gọi nguồn thật.
- **Lịch sử:** giữ theo trình duyệt, địa chỉ/cổng và hồ sơ; không được sao lưu chung trong H2.

Xem [hướng dẫn sử dụng, dữ liệu và kết nối](docs/chay-goc-tin.md).

## Cấu trúc

```text
goc-tin/
├── pom.xml, mvnw, mvnw.cmd       # build và kiểm thử bằng Maven Wrapper
├── src/
│   ├── main/java/vn/goctin/     # HTTP, nghiệp vụ, truy cập dữ liệu theo tính năng
│   ├── main/resources/         # Thymeleaf, CSS/JS trình duyệt, Flyway, mẫu ngoại tuyến
│   └── test/                    # kiểm thử và fixture, không phải mã sản phẩm
├── tools/                      # kiểm chứng và đóng gói tùy chọn, ngoài ứng dụng
├── .github/workflows/           # CI Windows và Linux
└── docs/                        # hướng dẫn, kiến trúc và tài liệu bảo vệ
```

Ứng dụng dùng **Spring Boot MVC + Thymeleaf**, **Spring Data JPA + H2**, **Flyway** và **ROME**. Java giữ nghiệp vụ và render HTML. CSS lo bố cục; JavaScript chỉ xử lý những tương tác cần trình duyệt như cuộn, phát video và giọng đọc. Các lệnh vận hành và công cụ hỗ trợ không là phụ thuộc runtime của ứng dụng.

- [Mục lục tài liệu](docs/README.md)
- [Bản đồ màn hình, nút bấm và mã nguồn](docs/doc-ma-nguon.md)
- [Cách đóng góp và kiểm thử](CONTRIBUTING.md)
