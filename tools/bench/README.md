# Kiểm tra hiệu năng trên máy phát triển

Hai lệnh Java 21 này thay cho các kịch bản benchmark Python trước đây ở `Others/automation`.
Chạy ở gốc repo mới đã build. Không cần OpenSSL, Python, Node hay Maven cho **lần đo**;
JDK 21 có sẵn `keytool` và H2 được lấy từ JAR ứng dụng cục bộ do bạn build.

```powershell
.\mvnw.cmd package
java -Xms32m -Xmx256m '-XX:+UseSerialGC' tools/bench/BenchLauncher.java latency --rows 1000 5000 15000 --repetitions 5 --output rss-feed.json
java -Xms32m -Xmx256m '-XX:+UseSerialGC' tools/bench/BenchLauncher.java compare --before duong-dan/goc-tin-before.jar --mixed --output comparison.json
```

Trên Linux/macOS, dùng `./mvnw package` và thay các đường dẫn tương ứng. `--jar` (latency)
và `--after` (compare) mặc định lấy JAR vừa build trong `target/`. Mỗi lần phải chọn tên
tệp kết quả mới. Trên Windows, ưu tiên truyền đường dẫn tương đối nếu tên thư mục có dấu.
Các ngưỡng của độ trễ không phải điều kiện đạt/trượt: bản ghi phân biệt
số đo hiệu năng với kiểm tra tính đúng đắn của dữ liệu.

- **Latency:** bốn RSS HTTPS cục bộ, nguồn nhanh, bốn nguồn chậm vừa, một nguồn chậm,
  một nguồn hết hạn; giữ bài cũ, đọc song song với đồng bộ, chống đồng bộ nền trùng.
  Bộ lọc H2 thử rỗng, phổ biến, hiếm, không có kết quả và trang hiếm tiếp theo.
- **Compare:** sao chép một H2 tạm 15.000 hàng thành hai bản giống nhau, đo thứ tự
  bài và phiên đọc. `--mixed` thêm bốn nguồn chia bài, bỏ dấu, kho/lọc sâu, nguồn riêng
  và bỏ theo dõi bớt nguồn. `--repeat-rare` đảo thứ tự khởi động trước/sau, chỉ đo lại
  bộ lọc hiếm và phiên đọc. Mỗi ca lấy 20 mẫu sau ba lượt làm nóng.
- Chỉ chạy với **JAR Góc Tin đã tin cậy**. JVM con và cookies được cô lập; không lấy
  proxy, API key, tuỳ chọn Java hoặc kho dữ liệu thật từ môi trường. Cả ứng dụng và
  HTTPS giả lập chỉ được lắng nghe trên loopback. Chứng chỉ chỉ tồn tại trong thư mục
  tạm và không được cài vào kho chứng chỉ máy.
- Báo cáo có SHA-256 JAR, mẫu, min/max, trung vị và p95. Không so số đo trực tiếp với
  biên bản cũ nếu đã đổi máy, cache, phiên bản HTTP client, hoặc tuỳ chọn JVM. Chạy từng lệnh riêng nếu Windows thiếu bộ nhớ ảo.

## Kiểm tra hợp đồng công cụ

```powershell
$classes = Join-Path $env:TEMP 'goc-tin-bench-contract'
javac -d $classes tools/bench/BenchLauncher.java tools/bench/BenchLauncherTest.java
java -cp $classes BenchLauncherTest
```
