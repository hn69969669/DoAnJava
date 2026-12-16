# Đọc mã nguồn Góc Tin

Mục tiêu của tài liệu này là đi từ thao tác trên màn hình đến đoạn Java và dữ liệu tương ứng. Nên [mở ứng dụng](../README.md#chạy-từ-mã-nguồn) trước khi đọc mã. Nếu không có Internet, dùng [chế độ mẫu](chay-goc-tin.md#5-chế-độ-mẫu-để-học-hoặc-trình-diễn-không-mạng).

## 1. Cấu trúc và công nghệ

[GocTinApplication.java](../src/main/java/goctin/GocTinApplication.java) khởi động Spring Boot. Khi trình duyệt gửi yêu cầu, **controller** nhận đường dẫn và dữ liệu biểu mẫu. **Service** xử lý quy tắc nghiệp vụ; **repository** thực hiện truy vấn. Trang HTML do Thymeleaf dựng từ dữ liệu controller cung cấp. Mô hình lưu trong H2; Flyway chạy các tệp SQL đánh số tại [db/migration](../src/main/resources/db/migration) trước khi ứng dụng sử dụng bảng.

Tất cả nghiệp vụ nằm trong một ứng dụng Java. Các gói chia theo chức năng, không cần chạy nhiều dịch vụ để đọc tin. Spring Data JPA quản lý các thực thể như bài và quan hệ bài–nguồn; một số luồng dùng `JdbcClient` để viết truy vấn SQL cụ thể.

## 2. Lần theo thao tác thực tế

| Trên giao diện | Đi vào từ | Xử lý và dữ liệu |
| --- | --- | --- |
| **Nguồn → Đồng bộ** | [SourceController](../src/main/java/goctin/source/SourceController.java), POST `/sources/sync` | [FeedSync](../src/main/java/goctin/source/FeedSync.java) chọn nguồn đã theo dõi. [RssReader](../src/main/java/goctin/source/RssReader.java) đọc XML bằng ROME và chuẩn hóa dữ liệu; profile demo đọc tệp trong JAR. [FeedImport](../src/main/java/goctin/source/FeedImport.java) ghi bài và quan hệ với nguồn. Tác vụ [ScheduledRss](../src/main/java/goctin/source/ScheduledRss.java) cũng gọi FeedSync, không phải luồng nhận tin đẩy. |
| **Bản tin / Bộ lọc** | [ReaderController](../src/main/java/goctin/reader/ReaderController.java), GET `/`, `/filters` | [ReaderFeed](../src/main/java/goctin/reader/ReaderFeed.java) tìm trong các nguồn đang theo dõi, lấy bài khả dụng và phân trang. [ReaderRules](../src/main/java/goctin/reader/ReaderRules.java) lọc theo tiêu đề hoặc trích đoạn và cho biết lý do. |
| **Đánh dấu đã đọc / Để đọc sau** | ReaderController, POST `/items/{id}/state` | [ItemStates](../src/main/java/goctin/reader/ItemStates.java) lưu riêng trạng thái đọc và dấu lưu. Bỏ theo dõi nguồn không tự xóa bài lưu. |
| **Phiên đọc → Bắt đầu phiên** | [SessionController](../src/main/java/goctin/session/SessionController.java), POST `/sessions` | [ReadingSessions](../src/main/java/goctin/session/ReadingSessions.java) lấy bài chưa đọc phù hợp, lưu danh sách theo thứ tự và xử lý từng vị trí. Bài đồng bộ sau không chen vào phiên đang mở. |
| **Video → Đồng bộ kênh** | [VideoController](../src/main/java/goctin/video/VideoController.java), POST `/videos/sync` | [VideoService](../src/main/java/goctin/video/VideoService.java) chọn dữ liệu mẫu hoặc [YouTubeClient](../src/main/java/goctin/video/youtube/YouTubeClient.java); [VideoWriter](../src/main/java/goctin/video/VideoWriter.java) lưu metadata. [ScheduledPublicVideos](../src/main/java/goctin/video/ScheduledPublicVideos.java) dùng cùng luồng để cập nhật các kênh đã thêm; thư viện chỉ đọc dữ liệu đã lưu và phân trang. |
| **Video → Khóa API YouTube** | [VideoController](../src/main/java/goctin/video/VideoController.java), POST `/videos/api-key` và `/videos/api-key/remove` từ [videos.html](../src/main/resources/templates/video/videos.html) | [YouTubeApiKey](../src/main/java/goctin/video/youtube/YouTubeApiKey.java) quản lý khóa cục bộ. Lưu hoặc xóa không gọi Google, không ghi khóa vào H2; chỉ khi đồng bộ thì YouTubeClient mới đọc khóa để gọi API. |
| **Lịch sử** | [ReaderSupportController](../src/main/java/goctin/reader/ReaderSupportController.java), GET `/lich-su` | [reading-history-store.js](../src/main/resources/static/reading-history-store.js) lưu trạng thái trong trình duyệt. [reading-history-page.js](../src/main/resources/static/reading-history-page.js) dựng danh sách; [youtube-playback-history.js](../src/main/resources/static/youtube-playback-history.js) nhận tín hiệu phát video đã nhúng. Không tạo bảng lịch sử ở H2. |
| **Hướng dẫn** | ReaderSupportController, GET `/huong-dan` | [help.html](../src/main/resources/templates/help/help.html) nối các bước với đúng màn hình và đổi chỉ dẫn giữa tin thật và chế độ mẫu. |
| **Sao lưu → Nhập bản sao** | [BackupController](../src/main/java/goctin/backup/BackupController.java), POST `/backup/import` | [BackupService](../src/main/java/goctin/backup/BackupService.java) xác minh gói ZIP, tạo cơ sở dữ liệu xem thử riêng. Không ghi đè thư viện đang mở. Cần giữ tệp ZIP riêng tư vì có dữ liệu đọc. |

[templates](../src/main/resources/templates) chứa các trang HTML do Thymeleaf dựng. Để tìm nút, mở trang tương ứng rồi lần `th:action` đến `@PostMapping` cùng đường dẫn. Các tệp giao diện dùng chung:

- [site-shell.html](../src/main/resources/templates/fragments/site-shell.html): điều hướng toàn trang và hộp xem nội dung.
- [site-interactions.js](../src/main/resources/static/site-interactions.js): thao tác khi đọc bài hoặc chọn video, cỡ chữ và chế độ Bản tin.
- [source-sync.js](../src/main/resources/static/source-sync.js): cập nhật trạng thái đồng bộ RSS trên trang Nguồn.
- [subscription-videos.js](../src/main/resources/static/subscription-videos.js): danh sách video đăng ký trong mục **Dành cho bạn**, chỉ khi bật OAuth.
- [goc-tin.css](../src/main/resources/static/goc-tin.css): kiểu trình bày chung.

### Ba điểm nên giải thích khi bảo vệ

- **Vì sao bốn bài mà có năm quan hệ?** `ContentItem` biểu diễn bài; `ItemSource` biểu diễn lần bài thuộc một nguồn. Cùng một URL chuẩn hóa có thể xuất hiện ở hai feed. GUID chỉ nhận dạng trong phạm vi một feed. Nhờ tách hai bảng, **Thực hành Java với dữ liệu RSS** chỉ hiện một thẻ nhưng vẫn có hai tên nguồn. Một feed lỗi không làm mất bài đã nhập trước đó.
- **Vì sao có “Java” mà bài vẫn bị ẩn?** Bộ lọc chuẩn hóa Unicode, không phân biệt hoa thường và giữ dấu. Từ loại trừ thắng từ muốn xem; ranh giới từ giúp `Java` không khớp `JavaScript`. Ô tìm kiếm trong Bản tin nhận từ khóa không dấu nhưng vẫn tuân theo bộ lọc đã đặt.
- **Vì sao nạp video mẫu không cần khóa, còn đồng bộ kênh thì cần?** `DemoVideos` đọc dữ liệu mẫu. Đồng bộ thủ công ở profile thường gọi API bằng key; đọc danh sách đăng ký dùng OAuth chỉ đọc qua [SubscriptionVideoFeed](../src/main/java/goctin/video/SubscriptionVideoFeed.java). Đó là ba luồng khác nhau. Dữ liệu đăng ký tự động hiện trong mục **Dành cho bạn**, không phải các kênh nhập tay trong H2.

## 3. Đối chiếu bằng kiểm thử

Khi bàn giao, ghi SHA-256 JAR, chế độ, ngày chạy và kết quả từng bước. Bắt đầu ở **Hướng dẫn** để kiểm tra đường dẫn tới Nguồn, Bộ lọc, Đọc sau, Video và Lịch sử. Có thể thử thao tác bằng chuột và bàn phím ở kích thước màn hình đang dùng. Nếu thử chuyển chế độ hoặc cổng, hãy phân biệt dữ liệu H2 với lịch sử trong trình duyệt.

Đánh dấu riêng phần đã thử bằng mẫu, bằng phản hồi API giả lập hay bằng nguồn thật. Mở trang cấu hình khóa hoặc thấy thẻ mẫu không chứng minh API Google hoạt động. Không để khóa, token hoặc lịch sử cá nhân trong ảnh minh họa và biên bản.

- [DemoReadingWorkflowTest](../src/test/java/goctin/source/DemoReadingWorkflowTest.java): qua HTTP, theo dõi hai nguồn, đồng bộ lặp, kiểm tra bốn bài và năm quan hệ, rồi cho một nguồn mô phỏng lỗi để đối chiếu dữ liệu còn giữ.
- [ReaderRulesTest](../src/test/java/goctin/reader/ReaderRulesTest.java): xem các ca từ khóa, loại trừ và chuẩn hóa dấu.
- [YouTubeApiKeyFlowTest](../src/test/java/goctin/video/youtube/YouTubeApiKeyFlowTest.java): kiểm tra bốn mục trong catalog và thao tác lưu, dùng, xóa khóa qua HTTP với YouTube giả lập; không gọi API thật.
- [VideoLibraryTest](../src/test/java/goctin/video/VideoLibraryTest.java): cho dữ liệu video thử vào H2, duyệt các trang, kiểm tra thứ tự và gỡ một kênh. [SubscriptionVideoMembershipTest](../src/test/java/goctin/video/SubscriptionVideoMembershipTest.java) mô phỏng việc bỏ một kênh và thêm kênh khác mà tổng số đăng ký không đổi. Hai ca không chứng minh kết nối Google live.

Ví dụ chạy riêng luồng đọc tin bằng dữ liệu mẫu:

```powershell
.\mvnw.cmd "-Dtest=DemoReadingWorkflowTest" test
```

Để mô tả một lỗi, ghi thao tác, kết quả mong đợi, kết quả thực tế và profile đang dùng. Không xem dữ liệu mẫu là bằng chứng nguồn ngoài hoạt động.

### Nghiệm thu lịch sử và giao diện (16/12/2026)

- **Góc nhìn người học/giảng viên:** Mở trang Hướng dẫn từ điều hướng, chọn Tối
  rồi tải lại trang vẫn giữ Tối. Chọn Giấy ấm và tải lại cũng giữ lựa chọn.
  Đọc một bài mẫu đến khoảng 37%, sang Lịch sử thấy ngày giờ Việt Nam và mục
  Đọc tiếp. Tải lại Lịch sử rồi mở lại bài, vị trí cuộn được khôi phục.
  Sau khi đánh dấu đọc xong, trang đổi sang Hoàn tất; hủy xóa vẫn giữ mục,
  xác nhận xóa mới gỡ mục. Các thao tác này đã thử trên trình duyệt.
- **Góc nhìn kỹ sư:** Kiểm thử ngày qua nửa đêm Việt Nam, tách thư viện/chế độ,
  hỏng hoặc chặn lưu trữ, giới hạn dữ liệu, thời gian YouTube và chuyển sang
  video khác trong cùng trình phát. 71 kiểm thử Java đã qua; các tài nguyên
  web sau rà soát được kiểm lại qua ca HTTP và 15 kiểm thử JavaScript.
- **YouTube thật:** một video công khai trong trình phát nhúng đã lưu 0:15;
  mở lại qua Lịch sử thấy trình phát ở 0:16. Đây là kiểm tra một video nhúng
  được, không phải xác nhận mọi kênh hoặc tài khoản. Video mở ngoài Góc Tin,
  video bị chặn nhúng và lịch sử trước bản cập nhật không có tiến độ để khôi phục.
- **Giới hạn thiết kế:** lưu theo trình duyệt/địa chỉ/cổng/chế độ/thư viện;
  không đồng bộ giữa thiết bị. Điểm đọc là vị trí tương đối vì ảnh và kích
  cỡ chữ có thể đổi chiều dài bài. Lịch sử không đổi các cờ Đã đọc/Đọc sau.

```powershell
node --test src/test/js/reading-history-store.test.cjs src/test/js/youtube-playback-history.test.mjs
```
