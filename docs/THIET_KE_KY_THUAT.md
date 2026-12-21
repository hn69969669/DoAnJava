# Thiết kế Góc Tin hợp nhất

## Ranh giới Java MVC và mã trình duyệt

Góc Tin dùng **Spring MVC trên Servlet**, với Tomcat nhúng. Request đi qua `DispatcherServlet` tới controller Java; service xử lý nghiệp vụ; repository hoặc adapter đọc dữ liệu; Thymeleaf hiển thị model thành HTML. Khi đổi nghiệp vụ hoặc cách chọn dữ liệu, sửa Java trước và đặt kiểm thử cùng package.

- **Máy chủ Java:** kiểm tra đầu vào, quyền và trạng thái; chuẩn bị dữ liệu trang; lọc/phân trang; điều phối RSS, video và lịch đọc.
- **Thymeleaf và CSS:** cấu trúc, trình bày và bố cục đáp ứng. Không đặt điều kiện nghiệp vụ cần kiểm thử trong CSS hoặc viết HTML bằng cách nối chuỗi Java.
- **JavaScript:** thao tác chỉ trình duyệt mới biết, như cuộn, quản lý focus hộp thoại, lấy thời điểm trình phát và gọi Web Speech. Giữ URL/form thường cho những thao tác có thể dùng khi tắt JS.
- **SQL/Flyway:** thay lược đồ có version; không trộn migration vào controller.

Giữ Thymeleaf thay vì đổi sang JSP chỉ để đổi công nghệ. JSP không được hỗ trợ trong JAR thực thi của Spring Boot; chuyển sang mô hình WAR sẽ phá hợp đồng đóng gói hiện tại mà không làm nghiệp vụ tốt hơn. [Tài liệu Spring Boot về Servlet và JSP](https://docs.spring.io/spring-boot/reference/web/servlet.html#web.servlet.spring-mvc.template-engines.jsp-limitations).

## Điểm vào hiện hành

- Java nằm trong `vn.goctin`. Xem [bản đồ màn hình và mã](doc-ma-nguon.md) để tra route và kiểm thử. Các mốc bên dưới ghi lại quá trình phát triển.
- `config.LocalLibrary` chọn H2 trước khi Flyway chạy. `app.portable=true` dùng đường dẫn Windows trước đây và giữ tiền tố localStorage cũ. Chế độ thường, cá nhân và demo tách dữ liệu theo tên và chế độ. `config.OpenHome` chỉ mở trình duyệt Windows khi bật `app.open-browser` và đã nhận ApplicationReadyEvent.
- V8 lưu phạm vi bộ lọc, V9 thêm ngôn ngữ RSS. V10 thêm lựa chọn video cá nhân. `BeforeUpgrade` yêu cầu H2 sao lưu cạnh tệp trước khi nâng lược đồ hiện có, đọc hết các mục để kiểm CRC và kiểm tra có tệp .mv.db khác rỗng. Lỗi sao lưu dừng nâng cấp. Bản sao H2 này chứa dữ liệu riêng, cần giữ cục bộ. Gói xuất của `BackupArchive` dùng danh sách bảng cho phép, xuất theo V10 và đọc được các gói V6–V9. Gói không chứa lựa chọn cá nhân trên kênh đăng ký, lịch sử trình duyệt hoặc thông tin kết nối.
- `source.RssRefreshSettings` lưu chu kỳ cạnh H2. `translation` quản lý dịch theo yêu cầu. `video.youtube` kết nối OAuth chỉ đọc và lưu quyền bằng DPAPI trên Windows. Chỉ profile kiểm thử m4 có thể đọc khóa công khai. Thông tin kết nối dùng chung theo tài khoản hệ điều hành.
- `templates/fragments/site-shell.html` dùng chung cho các trang. `site-interactions.js` mở Thiết lập, `appearance.js` đổi giao diện và `reading-history-store.js` lưu tiến độ riêng theo trình duyệt, cổng và hồ sơ.

# Thiết kế kỹ thuật Góc Tin

## Các thành phần Java

Một ứng dụng MVC phục vụ Thymeleaf và truy vấn cùng một cơ sở dữ liệu. Dùng Java HttpClient tải nguồn ngoài và ROME đọc RSS/Atom. Với các kết nối JSON ở mốc sau, chọn bộ chuyển đổi JSON được Spring Boot quản lý. Không tạo class theo từng báo khi chúng dùng cùng một định dạng.

### Chọn nơi đặt mã

Mọi thành phần ứng dụng nằm dưới `src/main/java/vn/goctin/`. Giữ `GocTinApplication` tại package gốc để Spring tìm thấy component, entity và repository. Kiểm thử đặt dưới `src/test/java/vn/goctin/` theo tính năng tương ứng.

| Package | Sở hữu | Ví dụ |
| --- | --- | --- |
| `config` | Cấu hình web, CSRF, thư viện cục bộ, model dùng chung và cách ánh xạ lỗi HTTP | `WebSecurity`, `LocalLibrary`, `ReaderViewAttributes`, `WebErrors` |
| `source` | Catalog, theo dõi nguồn và đồng bộ RSS | `SourceController`, `Subscriptions`, `FeedSync`, `FeedImport`, `RssReader`, `ScheduledRss` |
| `content` | Mô hình và truy vấn bài, quan hệ bài–nguồn | `ContentItem`, `ItemSource`, `ContentRepository` |
| `reader` | Bản tin, Bộ lọc, Đọc sau và hồ sơ đọc | `ReaderController`, `ReaderFeed`, `ReaderRules`, `ItemStates`, `ReaderProfileRepository` |
| `session` | Tạo phiên, danh sách bài đã chốt và thao tác trên từng mục | `SessionController`, `ReadingSessions`, `SessionRepository` |
| `video` | Đồng bộ video, giao dịch lưu metadata và dọn video hết hạn | `VideoController`, `VideoService`, `VideoWriter`, `VideoRepository`, `VideoRetention` |
| `video.youtube` | Gọi và đọc phản hồi YouTube | `YouTubeClient` |
| `backup` | Đọc bản chụp dữ liệu và khôi phục vào DB thử | `BackupController`, `BackupService`, `BackupStore` |

Controller nhận tham số, dựng model, chọn view và redirect. Service điều phối nghiệp vụ, giữ khóa và phạm vi giao dịch. Repository chứa SQL, truy vấn JPA và `EntityManager`. Adapter đọc nguồn ngoài hoặc fixture và trả dữ liệu cho service. Gọi service công khai của tính năng sở hữu hành vi khi phối hợp giữa các tính năng. Chia package con khi có nhóm mã cùng trách nhiệm.

POST `/sources/sync`, POST `/sources/start` và lịch định kỳ cùng gọi `FeedSync`. Form web gửi `background=true` để trả về trang Nguồn sớm. Trang đọc tiến độ từ GET `/sources/progress` và tải lại kết quả khi lượt chạy kết thúc. Lệnh POST không có cờ vẫn trả kết quả sau khi đồng bộ xong. `FeedSync` nhận tối đa một lượt giữa thao tác tay và lịch. `FeedImport` ghi từng nguồn trong giao dịch riêng, giữ lần thành công trước khi cả feed không có mục dùng được.

POST `/videos/sync`, POST `/videos/remove` và tác vụ dọn `VideoRetention` cùng dùng khóa tại `VideoService`. `VideoWriter` giữ giao dịch riêng cho từng lần ghi trạng thái và áp dụng snapshot sau khi xác minh mọi lô. Tác vụ dọn chờ lượt đồng bộ hoàn tất để không xóa nhầm ID video và trạng thái đã lưu trong lúc chờ YouTube. Lượt đọc vẫn ẩn metadata hết hạn ngay theo mốc kiểm tra, không cần chờ khóa dọn.

GET `/videos?page=` đếm và đọc tối đa 24 video mỗi trang trong cùng bản chụp giao dịch, dùng một mốc hết hạn để lọc. Thứ tự dùng ngày đăng hoặc ngày nhận đầu, sau đó dùng ID nội bộ. Trang yêu cầu vượt phạm vi được đưa về trang cuối còn dữ liệu.

### Cây tài nguyên và tệp chạy

- `src/main/resources/templates/{reader,source,session,video,backup}/` chứa màn hình tương ứng. Fragment dùng chung nằm tại `templates/fragments/site-shell.html`. Đổi đường dẫn template cùng tên view và tham chiếu fragment. Giữ URL, tham số form và CSRF.
- `static/` chứa CSS và ảnh với URL hiện có. `demo/` chứa fixture. `source-catalog.yml`, các file cấu hình profile và `db/migration/` giữ vị trí classpath hiện tại.
- Gốc repo chứa Maven Wrapper, lối chạy Windows, mô tả ứng dụng và hướng dẫn đóng góp. `.github/` chạy CI và chứa mẫu công việc. `docs/` gom hướng dẫn sử dụng, thiết kế, tài liệu học và quy trình duy trì. `Others/` chỉ dành cho tài liệu bổ trợ hoặc công cụ tùy chọn được nêu rõ; không là phần đóng gói chạy mặc định.
- `target/` là đầu ra Maven, `data/` chứa dữ liệu local, `Others/kiem-thu/logs/` chứa log chạy. Dùng DB tạm cho kiểm thử.

## Sở hữu dữ liệu và điểm gọi

| Tính năng | Dữ liệu sở hữu | Điểm gọi từ ngoài tính năng |
| --- | --- | --- |
| Nguồn | `source_target`, `subscription`, catalog và trạng thái nguồn | `CatalogService` và `Subscriptions` cho truy vấn catalog và theo dõi. HTTP và lịch gọi `FeedSync`. |
| Nội dung | `content_item`, `item_source`, `rss_article_url` và định danh bài | Repository nội dung phục vụ truy vấn Bản tin và nhập bài. `FeedImport` điều phối giao dịch cho RSS. |
| Người đọc | `reader_profile`, `filter_rule`, `user_item_state` | `ReaderFeed.sessionCandidates` lấy bài theo nguồn, bộ lọc và trạng thái. `ItemStates.set` cập nhật trạng thái bài. |
| Phiên đọc | `reading_session`, `reading_session_item` | `ReadingSessions` tạo phiên, xử lý mục và kết thúc. |
| Video | `youtube_channel`, `youtube_metadata`, `content_item`, `subscription_video_choice` | `VideoService` và `VideoWriter` đồng bộ kênh công khai trong profile kiểm thử m4. `VideoChoices` và `VideoChoiceRepository` giữ hai dấu riêng theo hồ sơ, kênh chủ và video. |
| Sao lưu | Gói ZIP V2 và DB thử dưới `data/restore-previews/` | `BackupService` kiểm định dạng, checksum và profile. `BackupStore` đọc nhất quán và nhập dữ liệu trong giao dịch sau khi Flyway tạo DB mới. |

Flyway V7 thêm `feed_time` tính từ ngày đăng, hoặc ngày nhận đầu nếu tin thiếu ngày đăng. Chỉ mục sắp theo `feed_time` và ID nội bộ giảm chi phí phân trang. Bản tin và phiên đọc lấy các trường cần cho lọc, sau đó chỉ đọc đầy đủ các bài trong trang hiển thị. Khi bài thuộc nhiều nguồn, truy vấn theo tập ID để mỗi bài xuất hiện một lần.

GET `/archive` giữ tương thích liên kết cũ, không có mục riêng trên thanh điều hướng. Đường dẫn này dùng `ReaderFeed.archive` để tìm trong tiêu đề hoặc trích đoạn của bài RSS khả dụng trong H2 của thư viện đang mở. Bản tin tiếp tục dùng nguồn theo dõi và quy tắc đã lưu. Cả hai dùng cùng luồng đọc trạng thái bài. POST trạng thái từ trang tìm bài cũ chuyển về `/archive` với từ khóa và trang đang xem.

`ContentRepository` và `ItemSourceRepository` là điểm đọc/ghi dùng chung của mô hình nội dung. Các lệnh ghi cần giữ nghiệp vụ tại service gọi chúng. `ReaderProfileRepository.lockLocal` là khóa dùng chung cho giao dịch thay đổi trạng thái người đọc, phiên và video. Khi sửa một luồng đang dùng khóa này, kiểm tra cập nhật đồng thời và hành vi khi giao dịch thất bại.

```mermaid
flowchart LR
    H["POST /sources/sync hoặc lịch"] --> S["FeedSync · nguồn đã theo dõi"]
    S --> R["RssReader · phân tích và chuẩn hóa"]
    R --> I["FeedImport · đối chiếu URL/GUID"]
    I --> D["H2 · bài, khóa URL, xuất xứ"]
```

```mermaid
flowchart LR
    R["ReaderFeed · nguồn, bộ lọc, bài chưa đọc"] --> S["ReadingSessions.start · chốt ID và thứ tự"]
    S --> D["SessionRepository · lưu danh sách phiên"]
    D --> A["ReadingSessions.act · kiểm tra vị trí hiện tại"]
    A --> I["ItemStates · cập nhật đọc hoặc lưu"]
    A --> P["SessionRepository · cập nhật tiến độ"]
```

## Dữ liệu theo mốc

| Bảng/thực thể | Mốc | Cột hoặc ràng buộc cần có |
|---|---|---|
| `source_target` | M1 | ID, key catalog duy nhất, publisher, loại connector, tên chuyên mục/kênh, locator, trạng thái, lần thử/thành công gần nhất, thông báo lỗi ngắn. |
| `content_item` | M1 | ID, platform, type, identity key duy nhất, native ID nếu có, publisher/tác giả, title hoặc excerpt, original URL, URL ngoài nếu có, published/first seen/updated time, trạng thái khả dụng. |
| `item_source` | M1 | Liên kết content và source. Duy nhất theo cặp (item, source). Định danh mục từ feed nếu có, duy nhất theo phạm vi source khi hiện diện. |
| `reader_profile`, `subscription` | M1 | Một hồ sơ local có ID ổn định. Quan hệ theo dõi duy nhất theo (profile, source). Catalog và lựa chọn theo dõi là hai dữ liệu khác nhau. |
| `filter_rule` | M2 | Hồ sơ, loại INCLUDE hoặc EXCLUDE, từ/cụm và dạng chuẩn hóa. Có thể lưu mỗi từ/cụm thành một dòng. |
| `user_item_state` | M2 | Mỗi cặp (profile, item) duy nhất, hai dấu thời gian nullable cho đã đọc và đã lưu. |
| `reading_session`, `reading_session_item` | M3 | Phiên thuộc hồ sơ, trạng thái, thời điểm tạo/kết thúc, danh sách mục theo thứ tự, hành động và thời điểm xử lý. Mỗi mục chỉ xuất hiện một lần trong cùng phiên. |

M1 tạo `V1__initial_schema.sql`, bật Flyway và dùng Hibernate validate. M2/M3 thêm migration mới. Dùng UUID hoặc BIGINT nhất quán, lưu ngày giờ theo Instant/UTC, định dạng giao diện theo Asia/Ho_Chi_Minh. Ngày đăng thiếu để null và ghi first seen riêng. Cấu hình nguồn được nạp hoặc cập nhật idempotent theo catalog key. Đọc API key từ môi trường ở mốc cần, không đưa vào bảng công khai, form hoặc log.

## Nhận diện mục và giữ xuất xứ

- Bài báo có URL hợp lệ thì nhận diện theo URL chuẩn hóa, trong nhóm nội dung báo. Chỉ bỏ fragment và các tham số theo dõi đã biết như `utm_*`. Giữ các tham số mang ý nghĩa bài viết, không hạ chữ hoa của path và không tự đổi HTTP sang HTTPS. Lưu URL gốc để mở bài.
- GUID RSS có phạm vi feed. Dùng để khớp mục đã thấy trong feed nếu URL thay đổi. Nếu mục thiếu URL mở bài an toàn, bỏ qua trong M1 và thống kê số mục bị bỏ. Nếu hai khóa trỏ đến hai bản ghi khác nhau, giữ dữ liệu đã có và ghi xung đột để kiểm tra.
- Cùng một bài lọt vào hai feed được liên kết tới cả hai qua `item_source`. Dùng truy vấn EXISTS hoặc DISTINCT để bản tin không lặp.
- Khi có YouTube/X/Reddit, dùng platform và ID gốc. URL bài báo được chia sẻ nằm ở `linked_url` của bài đăng. Bài đăng và bài báo có định danh riêng.
- Nhập cả batch trong transaction cho một nguồn. Cột có ràng buộc duy nhất làm hàng rào cuối chống bản sao khi chạy lại. Tránh khoảng trống dễ sinh đua giữa kiểm tra và chèn. Không ghi đè mô tả hoặc ngày đang có bằng giá trị thiếu từ feed thứ hai.

## Đồng bộ và hiển thị

1. Tác vụ nhận source ID từ catalog. Chỉ một job cho mỗi nguồn tại một thời điểm trong tiến trình. Từ M3, dùng lịch đồng bộ có thể bật qua cấu hình, đề xuất mỗi 30 phút. Chế độ demo luôn chạy fixture.
2. Lấy URL HTTPS đã cấu hình trước, kết nối và đọc có timeout và giới hạn dung lượng. Nếu chấp nhận redirect, chỉ theo redirect đã được kiểm tra theo cấu hình. Vô hiệu việc nạp thực thể hoặc tài nguyên XML ngoài. Nếu nguồn lỗi, ghi tình trạng nguồn; giữ nội dung cũ đã lưu và tiếp tục nguồn khác.
3. Chuyển mô tả HTML bên ngoài thành plain text bằng thư viện phân tích HTML hoặc hiển thị như văn bản đã escape. Chỉ dùng URL HTTP(S) hợp lệ cho liên kết. Thao tác thay đổi dữ liệu dùng POST, lấy trạng thái và hồ sơ từ server.
4. Batch cập nhật thời điểm đồng bộ thành công sau khi lưu thành công. Từ M3 có thể dùng ETag/Last-Modified nếu feed trả về và ghi checkpoint phù hợp. Trong API có phân trang ở mốc sau, lưu mốc đã xử lý sau commit và tôn trọng quota hoặc Retry-After.
5. Trang đọc chỉ truy vấn DB. M1 dùng form cập nhật thủ công có phản hồi trạng thái. Nếu giao diện phải chờ lâu hoặc đồng bộ hàng loạt, chuyển nút thành yêu cầu chạy nền có giới hạn. Bản tin có empty state và trạng thái cập nhật rõ.
6. Các tích hợp live có thể yêu cầu làm mới hoặc xóa dữ liệu. “Không thấy trong trang kết quả mới nhất” chưa đủ để kết luận bài đã bị xóa. Khi thêm connector có ràng buộc lưu trữ, xây luồng xác minh khả dụng, ẩn/gỡ bản lưu theo chính sách và cập nhật bookmark tương ứng.

## Cấu hình môi trường và dữ liệu demo

Trước Flyway, `LocalLibrary` xác định một chế độ và tên hồ sơ (mặc định mac-dinh). H2 ở `~/GocTin/v2/<mode>/library-<name>/goctin.mv.db`. Tệp library-v2 xác nhận thư mục. Cookie GOCTIN2 và khóa goctin.v2 được tách theo chế độ và tên. Cấu hình H2 tường minh phục vụ kiểm thử hoặc khôi phục phải bỏ tên hồ sơ. Ứng dụng chỉ lắng nghe trên 127.0.0.1.

`SessionController` lấy tiêu chí từ form dùng chung `fragments/keywords.html`. `ReaderRules.temporary` chuẩn hóa mà không ghi. `ReaderFeed.preview` và `ReadingSessions.start` dùng chung `sessionCandidates(Criteria)`. Khi bắt đầu, khóa hồ sơ và kiểm tra lại các nguồn. Chỉ lưu danh sách có thứ tự cùng tiến độ, giữ lược đồ V7. `Discovery` trả tổng đăng ký, số kênh đã xử lý, có video và đang chờ. OAuth chỉ bật ở personal khi có cấu hình.

| Chế độ | Nguồn và dữ liệu |
| --- | --- |
| Thường | RSS thật, H2 tại ~/GocTin/v2/normal/library-mac-dinh/goctin.mv.db. Chỉ hiển thị video kênh đăng ký qua OAuth chỉ đọc. |
| Cá nhân | Thư viện riêng dưới personal. Cùng kết nối Google chỉ đọc trên Windows, tách lựa chọn video theo hồ sơ và chủ tài khoản. |
| Demo | Catalog và fixture từ classpath, H2 file `~/GocTin/v2/demo/library-mac-dinh/goctin.mv.db`. Lịch và các gọi nguồn live tắt. |
| Test | Các lớp tích hợp ghim H2 in-memory cho từng ca. Kiểm thử nâng cấp dùng H2 file trong thư mục tạm. Verifier mở JAR tại thư mục làm việc tạm và ghi đè URL DB bằng tham số dòng lệnh. |

[.env.example](../.env.example) liệt kê tên biến kèm ví dụ. Đặt `SERVER_PORT`, `APP_SYNC_SCHEDULED_ENABLED` và `YOUTUBE_API_KEY` trong terminal hoặc IDE khi cần. File mẫu dùng để tra cứu.

| Nằm trong repo | Sinh cục bộ hoặc giữ ngoài repo |
| --- | --- |
| Mã, test, fixture demo, catalog, cấu hình profile, Flyway V1–V10, Wrapper và checksum | `target/` và JAR, `data/` và file H2, `Others/kiem-thu/logs/` và log, cache Maven, file môi trường cá nhân và khóa API |

## Đọc và xem trong Bản tin

- `ReaderController` lấy video mới qua `VideoService.recentVideos()`, dùng chung thẻ `fragments/video.html` với thư viện. Giữ giới hạn tuổi của metadata. `static/site-interactions.js` tạo iframe YouTube khi người dùng chọn video và hủy khi đóng hộp thoại.
- GET `/items/{id}/body` gọi `ArticleReader`, tra bài NEWS còn khả dụng theo ID. `source.ArticlePage` chỉ đọc HTML qua HTTPS từ bốn host cố định, không chuyển hướng, tối đa 2 MiB và thời gian chờ 8 giây. Trả danh sách đoạn văn, không ghi toàn văn vào DB. Giao diện dùng textContent, giữ đường dẫn nguồn để đối chiếu. Demo dùng dữ liệu mẫu tại chỗ.
- Cỡ chữ, phông và chế độ bản tin nằm trong localStorage. Từ khóa gợi ý bổ sung cho hai ô hiện có, POST và CSRF giữ nguyên. Bộ lọc RSS xét tiêu đề và trích đoạn, không tải từng bài khi lọc.

### Ảnh báo và phát theo liên kết

Migration V6 thêm `content_item.cover_url` cho URL ảnh bìa RSS. `RssReader` chuẩn hóa múi giờ RSS và bỏ danh sách bài liên quan của Nhân Dân. `FeedImport` bổ sung URL ảnh cho bài đã nhập khi đồng bộ lại. POST `/sources/start` dùng CSRF và gọi `FeedSync.followAllAndSync` để theo dõi toàn bộ catalog hiện hành và đồng bộ theo yêu cầu.

GET `/items/{id}/read` mở trang Thymeleaf. Hộp đọc yêu cầu GET `/items/{id}/body` với `X-Reader-Fragment: 1`. Cả hai dùng `ArticleReader.read` và `fragments/article :: articleBody`. Yêu cầu /body cũ nhận JSON. `ArticlePage` giới hạn nguồn ảnh HTTPS, xử lý đoạn dẫn, đề mục, ảnh, chú thích và HLS. Trình duyệt tải ảnh không gửi referrer. Không lưu toàn văn hoặc ảnh vào H2. Nếu nguồn lỗi hoặc là tin tiếng Anh, giữ thông tin RSS và đường dẫn gốc. POST trạng thái lưu và đọc đi riêng, giữ màn hình, trang, nguồn và từ tìm kiếm.

Chỉ profile kiểm thử m4 còn form xem nhanh. Hai chế độ sử dụng hằng ngày không nhận liên kết tùy ý để thêm video. Demo dùng thẻ mẫu ngoại tuyến.

### Khám phá video từ kênh đã đăng ký

SubscriptionVideoFeed kiểm tra danh sách đăng ký mỗi 15 phút độc lập với lịch RSS. Mỗi lượt thủ công hoặc theo lịch đọc trọn danh sách trước khi đối chiếu. Khi thiếu trang, giữ lại kết quả trước của cùng tài khoản. Mất quyền hoặc đổi chủ thì ngừng hiển thị dữ liệu cũ. Tải tối đa 10 kênh mỗi lượt, tối đa 50 video mỗi kênh. Tái sử dụng video trong 5 phút với nút cập nhật, 1 giờ với lịch tự động. Chờ 30 giây sau lượt thủ công và tôn trọng thời gian chờ dài hơn từ Google.

PublicVideoController chỉ đăng ký trong demo và profile m4 dành cho kiểm thử riêng. VideoController chỉ truy vấn thư viện thủ công trong hai profile đó. Trong chế độ thường và cá nhân, không đọc khóa, không chạy ScheduledPublicVideos hay VideoRetention, không xóa dữ liệu công khai cũ. Không có thay đổi lược đồ.

`GET /videos/discover` giữ giao diện JSON cũ. Bản tin và Video dùng `VideoChoices.page` và `fragments/video :: discoveryPanel`. GET `/videos/choices` làm mới khối HTML. Java lọc theo từ khóa trong tiêu đề và tên kênh, tách Đã ẩn khỏi Xem sau, xếp ngày mới trước rồi mã video. Dành cho bạn sắp ổn định theo số video trước đó cùng kênh, cộng 8 khi có trong danh sách đã phát của trình duyệt, trừ 1 khi lưu. Khi tắt JS, không có tín hiệu đã phát. Chỉ các video còn trong bộ nhớ kênh và khớp bộ lọc mới hiển thị.

POST `/videos/choices` dùng CSRF, kiểm tra nguồn yêu cầu, mã của lần kết nối và video trong danh sách. `SubscriptionVideoFeed.withAccount` giữ khóa trong lúc `VideoChoices` ghi theo chủ từ `channels.list(mine=true)`, khóa hồ sơ trong giao dịch. Đổi tệp kết nối từ một tiến trình khác làm mất hiệu lực biểu mẫu cũ. Người dùng cần mở lại ứng dụng. `/preview` và `/import` dưới cùng đường dẫn chỉ nhận ID cũ đã đối chiếu, yêu cầu chọn và xác nhận trước khi nhập. Cặp dấu đều tắt là quyết định đã có. Không ghi đè khi nhập lại. Hai trình duyệt có thể dùng chung lựa chọn H2, còn lịch sử nằm riêng.

### Phần trình duyệt đảm nhiệm

| Tệp trong static | Nhiệm vụ |
| --- | --- |
| appearance.js | Giao diện sáng, tối và tùy chọn hiển thị. |
| site-interactions.js | Bố cục, thiết lập, cỡ chữ, hộp đọc và trình phát, tiêu điểm, lưu và phục hồi cuộn. |
| source-sync.js | Hỏi tiến độ đồng bộ, tải lại giao diện. Khi tắt JS dùng liên kết cập nhật. |
| article-languages.js | Đổi ngôn ngữ trong hộp đọc, yêu cầu dịch theo thao tác, phát và dừng giọng đọc. |
| reading-history-store.js | Lưu lịch sử có giới hạn theo trình duyệt và hồ sơ. |
| reading-history-page.js | Dựng trang lịch sử và mở lại mục. |
| youtube-playback-history.js | Theo dõi tín hiệu player để ghi và phục hồi vị trí phát khi có thể. |
| subscription-videos.js | Làm mới HTML, gửi lựa chọn, đọc danh sách cũ để xem trước, điều khiển hàng đợi phát và xử lý lỗi nhúng. |


### Xác nhận chủ khi danh sách kênh của tôi rỗng

Nếu channels.list(mine=true) trả đúng một kênh, dùng ID đã kiểm tra của kênh đó. Chỉ khi phản hồi báo 0 và có danh sách rỗng, kiểm toàn bộ subscriptions.list(mine=true). Theo [tài liệu Google](https://developers.google.com/youtube/data/reference/rest/v3/subscriptions), snippet.channelId là mã của người đăng ký. snippet.resourceId.channelId là kênh được theo dõi, không dùng làm khóa chủ. Từ chối xác nhận nếu thiếu mã người đăng ký, có nhiều mã khác nhau, không có đăng ký hoặc phân trang chưa đủ. Không thay đổi phạm vi quyền.
