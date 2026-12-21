# Bảo vệ Góc Tin · Một lượt đọc có điểm dừng

**Tình huống.** Trước giờ học, tôi muốn chọn tối đa năm bài chưa đọc về chủ đề đang theo dõi. Tôi loại tin quảng cáo, lưu một bài cần tra cứu, bỏ qua bài không phù hợp rồi dừng ở cuối danh sách. Nếu đóng ứng dụng, tôi quay lại đúng mục đang xử lý. Phiên có thể ngắn hơn năm bài. Không có cam kết hoàn thành trong năm phút.

## Trình diễn trong 5 phút

Chuẩn bị JDK 21 và bản có mã băm trong [biên bản](../Others/kiem-thu/goal/7c/NGHIEM_THU.md). Chạy **CHAY_DEMO.cmd** với hồ sơ thử mới. Mở sẵn tệp Java ở bước 2. Không trình chiếu khóa hay tài khoản. Nếu muốn xử lý đủ năm mục, chuẩn bị thêm một hồ sơ thử có ít nhất năm bài RSS chưa đọc và dùng nó ở bước 4.

| Thời gian | Người trình bày làm gì | Đề nghị người xem kiểm tra |
| --- | --- | --- |
| 0:00–0:45 | Theo dõi cả hai nguồn mẫu, đồng bộ, đợi xong rồi đồng bộ lần nữa. | Bốn thẻ vẫn là bốn. Mở nguồn của bài chung, chỉ hai nơi đăng. Năm liên kết được đối chiếu ở M1DemoTest. |
| 0:45–1:40 | Từ POST /sources/sync đi tới FeedSync.importFeeds, FeedImport.persist và hai repository. | Cùng khóa bài cho thêm quan hệ nguồn. Hai URL độc lập cùng tiêu đề vẫn giữ hai bài. |
| 1:40–2:30 | Lưu bộ lọc RSS muốn xem Java, loại khuyến mãi. Xem mục bị loại, mở bài đúng và lưu Đọc sau. | JavaScript không khớp từ Java. Lưu không đánh dấu đã đọc. Bấm quay lại vẫn giữ điều kiện. |
| 2:30–3:40 | Trong Phiên đọc chọn cả hai nguồn, xóa từ khóa tạm, đặt 5, xem trước và bắt đầu. Xử lý một bài rồi mở lại Phiên. | Mẫu có tối đa bốn bài. Nếu đang dùng hồ sơ thử đủ dữ liệu thì có năm. Chỉ xử lý một vị trí, không trộn video. |
| 3:40–4:30 | Bật JS, mở một bài dài, cuộn giữa bài rồi đóng. Vào Lịch sử và bấm mở lại. | Khôi phục gần vị trí cũ khi trình duyệt cho lưu. Với bài ngắn có thể chỉ thấy đã mở. Đánh dấu xong trong lịch sử tách khỏi xử lý phiên. |
| 4:30–5:00 | Kết thúc sớm hoặc đi tới cuối phiên. Nếu còn giờ, minh họa lỗi một nguồn bằng báo cáo kiểm thử hoặc mở tin NASA khi dịch tắt. | Nêu rõ phần mô phỏng. Tin cũ còn nguyên khi cập nhật lỗi. Khi không dịch được vẫn đọc được nguyên văn. |

## Bảy câu hỏi phản biện

| Câu | Trả lời và hành vi cần thấy | Mã sở hữu và phép thử | Kết quả và giới hạn |
| --- | --- | --- | --- |
| Q1. Giới hạn gì? | Mỗi phiên chốt tối đa N bài. Hết bài thì đóng, người dùng có thể dừng sớm. | ReadingSessions.start, act, end. QueueRegressionTest.sessionFitsEachAllowedLimit, rejectsUnsupportedLimits và ReadingSessionsTest. | Qua 1, 5, 6, 10, 20. Từ chối 0 và 21. Chưa có số đo người dùng. |
| Q2. Khác ở đâu? | Từ hai nguồn, giải thích lý do giữ một bài, xử lý một danh sách cố định, quay lại khi gián đoạn. | ReaderFeed.page, ReaderRules.decide, SessionRepository.create. M1DemoTest và check_release_restart.py. | Mẫu giữ 2/6 sau mở lại. Chưa khảo sát tính tiện dụng so với sản phẩm khác. |
| Q3. Vì sao chọn N bài này? | Phiên chỉ lấy RSS khả dụng chưa đọc từ các nguồn đã theo dõi được chọn. Từ loại trừ ưu tiên. Mặc định lấy quy tắc RSS, cho sửa tạm, không lấy q của ô tìm. | ReaderFeed.sessionCandidates, ContentRepository.candidates, SessionCriteriaTest, QueueRegressionTest, DemoReadingWorkflowTest và VideoLibraryTest. | Qua ca hòa thứ hạng, lọc hết, gửi lại và nguồn dồn bài. Không chia suất cho từng nguồn. |
| Q4. Hai bài về cùng sự kiện? | Một mục có thể có nhiều nguồn. Không suy ra trùng sự kiện từ tiêu đề. | FeedImport.persist, ContentRepository.findByRssUrlKey, ItemSourceRepository.findBySourceIdAndFeedId. M1DemoTest, QueueRegressionTest. | Hai feed → bốn bài, năm liên kết sau hai lần. Hai bài cùng tiêu đề vẫn riêng nếu khóa độc lập. Không gộp theo ngữ nghĩa. |
| Q5. Nguồn lỗi hoặc đổi quyền? | Ghi lỗi theo từng nguồn, tiếp tục nguồn tốt. Từ chối ghi từ thẻ cũ khi đổi chủ. Giữ đường mở YouTube khi bị chặn nhúng. | FeedSync.importFeeds, RssReader, YouTubeOAuth, SubscriptionVideoFeed.withAccount. M1DemoTest, YouTubeOAuthTest, VideoChoicesTest, check_video_choices.py. | RSS thật và tình huống lỗi mô phỏng đã thử. Kết quả cũ trên JAR 7c là 7 đăng ký và 350 video. Bản chỉ dùng đăng ký chưa thử Google thật. M4 công khai chỉ còn ở profile kiểm thử riêng. Mở được thẻ không chứng minh phát được. |
| Q6. Đọc tiếp chính xác đến đâu? | Tin tiếng Anh chỉ dùng tiêu đề và tóm tắt RSS. Khi không tải được bài, cho mở nguồn. Lịch sử có thể chỉ ghi đã mở. | ArticleReader.read, article-languages.js, reading-history-store.js, youtube-playback-history.js. ArticleLanguageReaderTest, ArticleTranslationsTest, bốn bộ JS và trình duyệt. | Edge và Chrome thử lại, khôi phục cuộn, báo thiếu giọng. Chưa chứng minh bản dịch thật, âm thanh hay tua chính xác. |
| Q7. Nhóm viết phần nào? | Nhóm chọn khóa nhận diện, cách xử lý xung đột, phạm vi lọc, danh sách phiên, nghiệp vụ lưu/ẩn và kiểm tra chủ. | Chuỗi mã bên dưới. DemoReadingWorkflowTest, H2UpgradeTest, VideoChoiceRestartTest, YouTubeConnectionFlowTest. | Đã kiểm chứng bằng H2 tạm, HTTP và hai trình duyệt. Cần người khác chạy lại trên máy riêng. |

### Đo giá trị sử dụng cho Q1

Dùng cùng một bộ liên kết và đáp án, gồm tin trùng, tin quảng cáo, bài đủ điều kiện và một video liên quan. Mỗi người làm cả hai lượt, đổi thứ tự giữa những người tham gia. Chuẩn bị trạng thái đọc như nhau trước mỗi lượt. Lượt cũ dùng cách họ vẫn mở website, YouTube và lưu dấu. Lượt Góc Tin dùng bộ lọc, Đọc sau và phiên RSS. Cả hai đều phải chọn năm bài đúng, lưu một bài, tìm video riêng và quay lại mục dở sau một lần ngắt. Bấm giờ từ khi nhận yêu cầu đến khi chỉ ra mục dở. Đếm lần đổi ứng dụng, đối chiếu danh sách với đáp án và ghi mục bị chọn nhầm. Không tính thời gian khởi tạo dịch vụ vào một lượt nếu lượt kia đã chuẩn bị sẵn.

| Mã người thử | Cách làm | Giây | Lần đổi ứng dụng | Đúng / 5 | Lưu đúng, video đúng, trở lại đúng |
| --- | --- | --- | --- | --- | --- |
| Chưa thu thập | Hiện dùng | — | — | — | — |
| Chưa thu thập | Góc Tin | — | — | — | — |

### So sánh cho Q2

[YouTube Subscriptions](https://support.google.com/youtube/answer/4489286?hl=vi) thuận tiện khi chỉ muốn xem video mới từ kênh đã đăng ký. [Inoreader](https://www.inoreader.com/features/translations) đã có RSS, điều kiện lọc và dịch bài. Không tuyên bố gom nguồn, lọc, dịch hay đọc là độc quyền. Giá trị cần chứng minh của Góc Tin trong tình huống trên là chọn và giải thích một danh sách bài RSS cố định ngay trên máy, có thể dừng, giữ thứ tự và quay lại. Danh sách video tách khỏi số bài của phiên.

### Thứ tự, bộ lọc và lỗi cho Q3–Q6

- Một bộ từ khóa đã lưu cho mỗi hồ sơ, gắn một phạm vi RSS, YouTube hoặc cả hai. Xem phạm vi và từ khóa đã lưu ở đầu Bộ lọc. Bản nháp chưa lưu chưa áp dụng. RSS xét tiêu đề và trích đoạn, video xét tiêu đề và tên kênh. Với từ loại `pubg`, xem thử mục bị loại của RSS. `PUBG` khớp, `PUBGMOBILE` không khớp. Xem kết quả YouTube ở Video. Không lưu ba bộ quy tắc riêng biệt.
- V7 đặt `feed_time = COALESCE(published_at, first_seen)`. Chọn mới trước, hòa thì ID lớn trước. Sáu bài mới nhất có thể cùng nguồn. Không còn kết quả thì bớt từ khóa hoặc đổi nguồn. Tạo phiên ghi ID và vị trí vào H2. Gửi lại một vị trí cũ không tiến sang bài kế tiếp.
- Chế độ thường và cá nhân chỉ dùng đăng ký của tài khoản Google. Profile kiểm thử m4 tách riêng kênh công khai. Với [subscriptions.list](https://developers.google.com/youtube/v3/docs/subscriptions/list) dùng OAuth chỉ đọc để lấy đăng ký. [channels.list](https://developers.google.com/youtube/v3/docs/channels/list) với mine=true xác định kênh chủ. Nếu tổng bằng 0, kiểm mã người đăng ký snippet.channelId thống nhất trên toàn bộ danh sách. Không dùng ID kênh được theo dõi làm chủ. Nếu không xác minh được thì dừng ghi. Khi quyền bị từ chối, kiểm tra thông báo và kết nối lại. M4 cần hai lần đồng bộ thật cùng kênh, so ID web và H2. Thử Google cá nhân riêng.
- Lịch RSS cần ứng dụng đang chạy. Kiểm tra đăng ký theo chu kỳ khoảng 15 phút, cập nhật video theo lô và hạn làm mới. Mạng và giới hạn API có thể làm chậm. Đã mở, vị trí cuộn và thời điểm phát lưu trong trình duyệt khi có JS, cùng địa chỉ, cổng, hồ sơ và bộ nhớ trang khả dụng. Cuộn cần nội dung đủ dài và thao tác người đọc. Player phải báo được trạng thái và vị trí. Không đồng bộ lịch sử giữa các trình duyệt. Khi tắt JS, dùng trang đọc, Đọc sau và liên kết gốc.

## Lần theo Java cho Q7

1. **Nguồn → Cập nhật** gửi POST `/sources/sync` tới [SourceController.sync](../src/main/java/vn/goctin/source/SourceController.java). [FeedSync](../src/main/java/vn/goctin/source/FeedSync.java) nhận việc, tránh đồng bộ chồng, kiểm tra lại nguồn còn theo dõi trước khi gọi [RssReader.fetch](../src/main/java/vn/goctin/source/RssReader.java). ROME đọc XML. Nhóm chuẩn hóa mục và xác định khóa.
2. [FeedImport.persist](../src/main/java/vn/goctin/source/FeedImport.java) ghi theo giao dịch từng nguồn. Tra khóa URL và GUID trong phạm vi nguồn. Nếu đã có bài thì bổ sung liên kết còn thiếu. Khi hai khóa chỉ hai bản ghi khác nhau, giữ dữ liệu cũ và báo xung đột. [Flyway](../src/main/resources/db/migration) quản lý phiên bản lược đồ. [ContentRepository](../src/main/java/vn/goctin/content/ContentRepository.java) và [ItemSourceRepository](../src/main/java/vn/goctin/content/ItemSourceRepository.java) đọc và ghi H2.
3. GET `/` → [ReaderController.feed](../src/main/java/vn/goctin/reader/ReaderController.java) → [ReaderFeed.page](../src/main/java/vn/goctin/reader/ReaderFeed.java) → [thẻ bài](../src/main/resources/templates/fragments/article.html). GET `/items/{id}/read` và hộp đọc cùng dùng [ArticleReader.read](../src/main/java/vn/goctin/reader/ArticleReader.java). POST `/items/{id}/state` lưu dấu qua ItemStates. POST `/sessions` → [SessionController](../src/main/java/vn/goctin/session/SessionController.java) → [ReadingSessions.start](../src/main/java/vn/goctin/session/ReadingSessions.java) → [SessionRepository](../src/main/java/vn/goctin/session/SessionRepository.java) → [trang phiên](../src/main/resources/templates/session/session.html).
4. **Xem sau** gửi POST `/videos/choices` → [VideoChoiceController](../src/main/java/vn/goctin/video/VideoChoiceController.java) → [VideoChoices.change](../src/main/java/vn/goctin/video/VideoChoices.java) → [VideoChoiceRepository](../src/main/java/vn/goctin/video/VideoChoiceRepository.java) → bảng V10 → [thẻ video](../src/main/resources/templates/fragments/video.html). Hiện lại chỉ đổi dấu ẩn. Sau khi bỏ cả hai dấu, vẫn giữ hàng để lần nhập dữ liệu cũ không làm sống lại lựa chọn.

Spring MVC nhận HTTP, Spring Security kiểm CSRF, Thymeleaf dựng HTML, JPA và JdbcClient truy cập dữ liệu. H2 phù hợp cho một ứng dụng cục bộ vì mở được từ tệp, không cần cài dịch vụ dữ liệu riêng và kiểm thử được với cơ sở tạm. Không dùng cùng tệp H2 cho hai tiến trình đồng thời. Xem [sơ đồ và ranh giới](THIET_KE_KY_THUAT.md) và [mã kiểm thử](../src/test/java/vn/goctin).
