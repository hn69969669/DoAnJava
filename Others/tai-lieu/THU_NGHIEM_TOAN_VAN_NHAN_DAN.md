# Thử ROME và jsoup với Báo Nhân Dân

Ngày kiểm tra 10/12/2026. Thử nghiệm độc lập theo yêu cầu người dùng, chưa tích hợp vào Spring Boot.

## Cách thử

- Java 17.0.21 hiện có trên máy, ROME 2.1.0, rome-utils 2.1.0, JDOM 2.0.6.1, jsoup 1.18.3, slf4j-api 1.7.36. Dependencies tải từ Maven Central. Maven chưa có trong PATH. Chưa xác nhận build Java 21 của dự án.
- ROME đọc trực tiếp https://nhandan.vn/rss/khoahoc-congnghe-1292.rss, HTTP 200, nhận 50 mục. Chọn ba mục đầu tại thời điểm thử.
- jsoup tải trang gốc bằng HTTP thông thường và tách vùng `.article__body`. Đoạn dẫn lấy riêng từ `.article__sapo`, tác giả từ `.article__author`.
- Loại khối bài liên quan, quảng cáo và tác giả khỏi thân bài so sánh. Giữ tác giả thành trường riêng. Xét các khối p, h2, h3, li, blockquote, figcaption và .cms-note.
- Mở lại từng URL bằng trình duyệt thật. Chuẩn hóa Unicode NFC và khoảng trắng, so SHA-256 của từng khối chữ theo đúng thứ tự giữa kết quả Java và DOM trình duyệt. Cùng đối chiếu đoạn dẫn. Chỉ lưu số liệu và mã băm trong báo cáo, không đưa toàn văn vào repo.
- Thử ban đầu chỉ chọn p/h2/h3/li/blockquote bỏ sót chú thích ảnh và ghi chú. Thử lại với danh sách khối trên cho kết quả dưới đây.

## Kết quả

| Bài | Khối chữ khớp trình duyệt | Ký tự thân bài sau làm sạch | Ảnh trong HTML sau làm sạch |
|---|---:|---:|---:|
| [Bộ Công thương chuẩn hóa dữ liệu 22 sản phẩm công nghệ chiến lược để định hướng tự chủ sản xuất](https://nhandan.vn/bo-cong-thuong-chuan-hoa-du-lieu-22-san-pham-cong-nghe-chien-luoc-de-dinh-huong-tu-chu-san-xuat-post1008855.html) | 10/10 | 2328 | 2 |
| [Lan tỏa “vaccine số” đến học sinh](https://nhandan.vn/lan-toa-vaccine-so-den-hoc-sinh-post1008917.html) | 15/15 | 5189 | 4 |
| [Thúc đẩy hợp tác nghiên cứu khoa học và công nghệ Việt Nam-Nhật Bản](https://nhandan.vn/thuc-day-hop-tac-nghien-cuu-khoa-hoc-va-cong-nghe-viet-nam-nhat-ban-post1008951.html) | 8/8 | 2875 | 0 |

Cả ba đoạn dẫn khớp sau chuẩn hóa. Cả ba tác giả có dữ liệu. Các khối so sánh bao gồm đoạn văn, chú thích ảnh và ghi chú khi có. Bài thứ hai có hộp ghi chú. Không có khối thiếu, thừa hoặc sai thứ tự trong tập khối đã chọn sau khi làm sạch.

## Giới hạn

Đủ phần chữ của ba bài mẫu theo DOM trình duyệt đã đối chiếu. Chưa chứng minh mọi bài hoặc bố cục khác như video, infographic, e-magazine. Số lượng ảnh chỉ đếm thẻ trong HTML, chưa thử tải ảnh, hiển thị ảnh hoặc đọc ảnh offline. Thử nghiệm chưa có cơ sở dữ liệu, lưu bài, giao diện đọc hay đồng bộ trong Góc Tin. Không suy kết quả kỹ thuật này thành quyền hiển thị và lưu lại toàn văn từ tòa soạn.

## Lệnh thực chạy

Thư mục thử nằm dưới thư mục TEMP của Windows, tên `goctin-nhandan-rome-jsoup`, chứa Probe.java, Compare.java và các JAR độc lập.

```powershell
java -cp "$probeDir/*" "$probeDir/Probe.java" $probeDir
java -cp "$probeDir/*" "$probeDir/Compare.java" $probeDir
```

Lệnh đầu chạy tải RSS và trang gốc. Lệnh sau chạy ROME và đối chiếu dữ liệu trang đã tải bằng jsoup. Đối chiếu DOM thực hiện riêng trên trình duyệt. SLF4J có cảnh báo thiếu logger implementation và dùng NOP logger, cả hai lệnh Java kết thúc mã 0.

Bước tiếp theo là chốt phạm vi toàn văn theo các bố cục được hỗ trợ và xác nhận điều kiện hiển thị, lưu trữ với nguồn, trước khi tích hợp vào ứng dụng.
