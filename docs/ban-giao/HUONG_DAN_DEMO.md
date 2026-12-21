# Góc Tin · Bản hợp nhất ngày 19/12/2026

## Chạy demo offline

1. Đặt JAR và `CHAY_DEMO_DOC_LAP.cmd` trong cùng một thư mục có quyền ghi. Máy chạy cần Java 21. Demo dùng dữ liệu mẫu đóng sẵn trong JAR.
2. Trên Windows, mở `CHAY_DEMO_DOC_LAP.cmd`. Trên Linux, mở terminal tại thư mục này rồi chạy `java -jar goc-tin-0.1.0-SNAPSHOT.jar --spring.profiles.active=demo`.
3. Mở [Góc Tin trên máy này](http://127.0.0.1:8080). Nếu cổng bận, đặt biến `SERVER_PORT` thành `8081` rồi chạy lại. Dùng hồ sơ mới để diễn tập với dữ liệu trắng. Xem [ba chế độ](HUONG_DAN_HOP_NHAT.md).

Trước buổi diễn tập, đối chiếu SHA-256 của JAR với `SHA256SUMS.txt`. Trên Windows dùng `Get-FileHash -Algorithm SHA256 -LiteralPath 'goc-tin-0.1.0-SNAPSHOT.jar'`. Trên Linux dùng `sha256sum -c SHA256SUMS.txt` trong thư mục JAR.

## Trình diễn M1–M3

Xem [kịch bản bảo vệ 7 phút](KICH_BAN_BAO_VE.md) để phân vai, canh giờ và biết cách trình bày khi nguồn thật lỗi.

1. Vào **Nguồn**, theo dõi hai nguồn mẫu. Đồng bộ hai lần. **Bản tin** có bốn bài riêng. Bài “Thực hành Java với dữ liệu RSS” mang tên cả hai nguồn.
2. Vào **Bộ lọc**, nhập `Java` và loại `khuyến mãi`. Xem lý do giữ bài. Lưu bài Java rồi kiểm tra trong **Đọc sau**.
3. Vào **Phiên đọc**, đổi thành JavaScript rồi xem trước. Xóa từ khóa ngay trong phiên. Tạo phiên 5 bài, xử lý từng mục và kiểm tra số bài thực tế. Có thể dừng và mở lại ứng dụng giữa phiên để kiểm tra tiến độ và bài đã lưu.
4. Nếu cần minh họa giao diện **Video** khi ngắt mạng, chọn **Nạp video mô phỏng**. Lượt này xác minh fixture offline.

## Kiểm tra YouTube theo kênh đã đăng ký

- Demo chỉ dùng video mẫu. Không cần Python, API key hay tài khoản Google; không được lấy kết quả demo làm bằng chứng đồng bộ thật.
- Nếu được phép nghiệm thu trực tiếp, mở chế độ Thường/Cá nhân trên đúng JAR đã đối chiếu SHA-256, vào **Video → Kênh đã đăng ký** và chọn kết nối Google chỉ đọc theo [hướng dẫn thiết lập](../chay-goc-tin.md). Dùng **Cập nhật ngay**, ghi giờ, số kênh và số video. Không đưa token, địa chỉ email hay nội dung đăng ký cá nhân vào hồ sơ nộp.
- Chạy `./mvnw verify` với JDK 21 để kiểm tra hành vi bằng dữ liệu giả lập: callback và quyền chỉ đọc (YouTubeConnectionFlowTest, YouTubeEnrollmentTest), giữ ID khi đồng bộ (YouTubeSyncTest, VideoLibraryTest), phân trang 121 thẻ qua 6 trang (VideoLibraryTest), tránh lẫn nguồn công khai vào luồng đăng ký (SubscriptionOnlyTest). Không cần chạm tài khoản thật để chạy các ca này.
