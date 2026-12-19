# Học Java qua Góc Tin

[Bản hợp nhất](ban-giao/HUONG_DAN_HOP_NHAT.md) · Thử lần theo một bài qua SourceController → FeedSync → FeedImport → ContentRepository → ReaderFeed → ReadingSessions. Xem các ca trong Others/tests/java/vn/goctin/session.

Tài liệu tự học và bảo vệ đồ án, dành cho người đã biết Java cơ bản. Hãy chạy một thao tác trên giao diện, đoán ứng dụng sẽ ghi gì, rồi mở đúng class và bài test để đối chiếu. Không cần đọc toàn bộ dự án theo thứ tự thư mục.

## Buổi 1 · Chạy ứng dụng và lần theo một nút bấm (25 phút)

Mục tiêu: giải thích được Spring Boot, MVC và Flyway đang làm gì trong dự án.

1. Mở PowerShell ở thư mục chứa `pom.xml`. Chạy `java -version` và `.\mvnw.cmd -v`; cả hai phải dùng Java 21. Xem README nếu máy vẫn chọn Java 17.
2. Chạy `.\mvnw.cmd -B -ntp verify`, sau đó dùng lệnh dưới đây. Lần đầu Maven cần mạng để tải dependencies. Có JAR rồi thì chạy demo được khi mất mạng.

```powershell
java -jar target/goc-tin-0.1.0-SNAPSHOT.jar --spring.profiles.active=demo
```

3. Mở **http://127.0.0.1:8080/sources**. Vào **Nguồn**, nhấn **Theo dõi**. Quan sát trình duyệt gửi POST rồi tải lại trang bằng GET trong Network của DevTools.
4. Lần theo `SourceController.follow` → `Subscriptions.set` → bảng `subscription`. Trong `templates/source/sources.html`, tìm form có `th:action` và biến trạng thái `has`. `GocTinApplication` khởi động app; Flyway chạy SQL trong `src/main/resources/db/migration/`, Hibernate kiểm tra cấu trúc qua `ddl-auto: validate`.

**Tự giải thích:** GET hiển thị trang; POST đổi trạng thái. Redirect sau POST giúp F5 không gửi lại thao tác. CSRF token gắn với phiên trình duyệt, không đồng nghĩa với việc app đã có đăng nhập. Bản đồ án dùng một hồ sơ local; không mở ra Internet.

## Buổi 2 · RSS, chuẩn hóa và khử trùng (40 phút)

Mục tiêu: phân biệt **bài viết** với **lần xuất hiện của bài trong một nguồn**.

1. Vào **Nguồn**, theo dõi cả Công nghệ và Trang chủ. Đồng bộ hai lần. Bản tin có 4 bài; “Thực hành Java với dữ liệu RSS” hiện một lần nhưng ghi hai nguồn.
2. Đọc `demo/rss/technology.xml` và `demo/rss/home.xml` trong resources. Một URL chứa `utm_source=feed`, một URL không chứa tham số đó. Cặp GUID khác nhau thuộc hai feed; sau chuẩn hóa, URL vẫn nhận diện cùng một bài.
3. Mở theo thứ tự `source/FeedSync.java` → `source/RssReader.java` → `source/FeedImport.java` → `content/ContentRepository.java`. Thử đặt breakpoint ở chỗ tạo khóa URL và trước khi lưu quan hệ. Mở migration V1 để tìm ràng buộc duy nhất cho bài và cặp bài–nguồn.
4. Chạy `mvn "-Dtest=M1DemoTest,RssReaderTest" test`. Trong `M1DemoTest`, tìm đoạn giả lập một nguồn báo lỗi: bài cũ và lần thành công trước vẫn được giữ; nguồn còn lại vẫn đồng bộ.

**Bài thực hành:** trên bản sao, thêm một mục vào fixture Trang chủ, trỏ đến bài Java hiện có bằng URL có fragment, sau đó chạy bản demo với DB mới. Dự đoán: số bài vẫn là 4, quan hệ vẫn là 5 vì bài đó đã nằm trong Trang chủ. Đừng thay fixture chuẩn của bản nộp.

**Tự giải thích:** `content_item` lưu bài, `item_source` lưu xuất xứ. ROME đọc RSS, jsoup chuyển mô tả HTML thành chữ, JPA và H2 lưu dữ liệu. Chuyển từ “chưa có” sang “có” diễn ra theo từng nguồn; lỗi của một nguồn không đặt lại dữ liệu đã commit của nguồn khác.

## Buổi 3 · Bộ lọc và phiên đọc (40 phút)

1. Trong **Bộ lọc**, nhập muốn xem `Java`, loại `khuyến mãi`. Dự đoán ba trường hợp: bài Java thường được giữ; JavaScript không khớp nguyên từ; bài Java chứa “khuyến mãi” bị loại. Đối chiếu màn hình xem thử với `ReaderRules.decide`.
2. Lưu bài Java, rồi đánh dấu đã đọc. Bỏ theo dõi hai nguồn: mục **Đọc sau** vẫn còn. Mở `reader/ItemStates.java` và migration V2 để tìm hai trạng thái độc lập. Theo dõi lại và đánh dấu bài Java chưa đọc trước bước tiếp.
3. Xóa quy tắc đang lọc. Mở **Phiên đọc**, chọn 5. Fixture RSS chỉ có 4 bài nên phiên có tối đa 4 mục. Bấm **Đã đọc**, **Để đọc sau** và **Bỏ qua** ở từng mục. Tiến độ tăng sau mỗi lần xử lý. Thử đóng JAR bằng Ctrl+C rồi chạy lại với cùng thư mục; phiên mở và bài đã lưu phải còn.
4. Đọc `ReaderFeed.sessionCandidates` và `ReadingSessions.start/act`. Khi tạo phiên, DB giữ ID và thứ tự; bài đến sau không chen vào. Form mang `position`, nên gửi lại vị trí cũ không xử lý nhầm bài tiếp theo.

**Bài thực hành:** nhập một cụm dài 121 ký tự trong khi đã có bộ lọc tốt. Dự đoán: trang hiện thông báo và giữ nguyên quy tắc trước đó. Sau đó xem ca tương ứng trong `M1DemoTest`. Có thể chạy riêng `mvn "-Dtest=ReaderRulesTest,QueueRegressionTest,ScheduledRssTest" test` để thấy các ca về Unicode, giới hạn phiên và lịch đồng bộ. Test lịch dùng dịch vụ giả, không gọi báo.

## Buổi 4 · Video, API và phạm vi triển khai (25 phút)

- Vào **Video**, bấm **Nạp video mô phỏng** hai lần. Luôn có 2 mục, không cần đợi quota; thử **Gỡ kênh và video đã lưu**. `VideoService` chọn fixture theo profile. `VideoWriter` áp dụng thời gian chờ cho kênh thật và dùng `VideoRepository` để ghi H2.
- Đọc `YouTubeClient`: tra kênh → tìm uploads playlist → lấy video ID → hỏi metadata/khả dụng. Chạy `mvn "-Dtest=YouTubeClientTest" test`. Stub chứng minh cách xử lý phản hồi đã định; **không chứng minh API thật đã chạy**. Không gửi key qua chat hoặc lưu vào repo.
- Vào **Nguồn**, đọc ba trạng thái mở rộng. Lao Động, Reddit và X chưa bật. M5 yêu cầu bằng chứng thật cho từng nguồn, kể cả cách xử lý quyền, quota và nội dung bị gỡ. Đừng trình bày các thẻ chờ là tính năng đã chạy.
- Video đang có trang riêng, chưa được trộn vào phiên đọc RSS. Đây là một giới hạn của bản hiện tại, không nên mô tả thành tính năng đã triển khai.

## Tự nghiệm thu và chuẩn bị bảo vệ

```powershell
# Database tạm, cổng tự chọn, không dùng khóa API:
python Others/automation/verify.py
# Sau khi dependencies đã có trong cache:
python Others/automation/verify.py --offline
python -m unittest discover -s Others/automation -p 'test_*.py'
# Tùy chọn: cùng quy trình kiểm tra và một lượt gọi 4 RSS công khai:
python Others/automation/verify.py --offline --live-rss
```

`--offline` áp dụng cho Maven. Chỉ khi thêm `--live-rss` thì verifier mới thử gọi các báo thật. Không có cờ nào trên đây gọi API YouTube/Reddit/X. Hai DB demo và thường nằm riêng; verifier dùng DB tạm, không sửa dữ liệu đang dùng. Không sửa SQL migration đã áp dụng; khi cần đổi lược đồ thì tạo migration tiếp theo.

**Demo 3 phút:** (1) Đồng bộ hai nguồn mẫu hai lần, chỉ bài chung và hai nhãn nguồn. (2) Lọc Java, loại khuyến mãi; mở xem thử để giải thích. (3) Lưu một bài và bắt đầu phiên đọc; mô tả giới hạn theo số bài đủ điều kiện. (4) Nếu còn thời gian, mở trang Video mẫu hoặc chuyển sang profile thường để thử một RSS thật đã kiểm tra trước buổi trình bày.

**Câu hỏi ôn tập**

1. Vì sao không dùng GUID RSS làm khóa duy nhất cho mọi báo? Gợi ý: nó có thể chỉ ổn định trong một feed; khử trùng liên nguồn cần khóa URL và giữ quan hệ xuất xứ.
2. Bộ lọc và trạng thái Đọc sau có lưu một chỗ không? Không; migration V2 tách quy tắc lọc khỏi trạng thái của từng bài.
3. Vì sao bài đến trong lúc đọc không hiện ngay trong phiên? Phiên lưu danh sách ID ở thời điểm tạo, bản tin và phiên có hai mục đích khác nhau.
4. Nếu báo trả HTML thay vì RSS, vì sao không cố lấy bằng mọi cách? Phản hồi đó không đủ để xác minh feed; hệ thống giữ dữ liệu cũ và báo lỗi.
5. Bạn đã kiểm tra gì bằng môi trường thật và gì bằng mẫu? Dựa vào TIEN_DO: đọc tách kết quả build, kiểm thử offline, RSS live, YouTube và nguồn M5; không suy diễn từ một loại sang loại khác.
