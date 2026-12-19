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

## Ghi bằng chứng YouTube M4

Lệnh dưới đây cần JDK 21, Python 3.10+, mạng và `YOUTUBE_API_KEY` của dự án trong môi trường tiến trình. Dùng cùng JAR với lượt demo. Lệnh mặc định dùng kênh Google for Developers. Dùng `--channel` để chọn kênh công khai khác đã xác minh.

```powershell
python tools/kiem_tra_youtube.py goc-tin-0.1.0-SNAPSHOT.jar > M4-BANG-CHUNG.jsonl
```

Công cụ chạy hai lượt trên H2 tạm, đợi 5 phút giữa hai lượt và đối chiếu video trên giao diện với DB. Tệp bằng chứng có SHA-256 JAR, thời gian, mã kênh, ID và mốc xác minh. Lượt đạt kết thúc bằng bản ghi `stage` là `verified` và `mode` là `live`. Khi cần thử trước không dùng khóa, thêm `--demo-check` và dùng tệp kết quả riêng cho fixture.
