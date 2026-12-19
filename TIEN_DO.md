# Tiến độ Góc Tin

Cập nhật gần nhất ngày 16/12/2026 (giờ Việt Nam).

| Mốc | Trạng thái | Ghi chú |
|---|---|---|
| M0 | Hoàn thành | Build bản khung bằng JDK 21 và Maven; trang chào trả HTTP 200 |
| M1 | Đã triển khai | Theo dõi nguồn, đồng bộ RSS, Flyway/H2, bản tin phân trang và demo offline |
| M2 | Hoàn thành | Bộ lọc có giải thích, đã đọc và Đọc sau độc lập |
| M3 | Hoàn thành bản local | Phiên đọc, demo và lịch RSS opt-in đã qua hai chu kỳ thử với VnExpress |
| M4 | Đạt live trên JAR nộp | Google for Developers có 50 video ở mỗi lượt, cả 50 giữ ID nội bộ và tăng mốc xác minh. Lượt 51 video ngày 10/12 là ca trước đó với dữ liệu kiểm tra riêng. |
| M5 | Đã khảo sát; chưa bật live | Thiếu nguồn chính thức hoặc quyền/ngân sách |

## Lịch sử: bàn giao bộ khung ban đầu

POM, YAML, XML và cấu trúc gói được kiểm tra tĩnh. Chưa xác nhận build Maven hoặc khởi động Spring Boot trong môi trường tạo gói. Môi trường này thiếu Maven và không kết nối được Maven Central khi kiểm tra. Các URL RSS đến từ danh mục chính thức và chưa được ứng dụng gọi live.

## Thử nghiệm toàn văn Nhân Dân ngày 10/12/2026

- Thử nghiệm độc lập ROME 2.1.0 và jsoup 1.18.3 bằng Java 17 có sẵn. RSS thật trả HTTP 200, ROME đọc 50 mục. Ba bài đầu lấy được thân bài qua jsoup.
- Đối chiếu với DOM trang gốc trên trình duyệt, lần lượt khớp 10/10, 15/15 và 8/8 khối chữ sau chuẩn hóa, gồm chú thích và ghi chú khi có. Đoạn dẫn cả ba khớp. Cần lấy đoạn dẫn và tác giả thành trường riêng, loại bài liên quan khỏi thân bài.
- Báo cáo ở `docs/THU_NGHIEM_TOAN_VAN_NHAN_DAN.md`. Không đổi POM, lược đồ hoặc chức năng ứng dụng. Hai lệnh Java thử nghiệm kết thúc mã 0.
- Chưa thử ảnh offline, bố cục đặc biệt hoặc đồng bộ qua Góc Tin. Chưa xác nhận quyền hiển thị/lưu toàn văn. Lần thử toàn văn này độc lập, không phải bằng chứng nghiệm thu M0 hoặc M1.
## M1: bàn giao trên Windows ngày 10/12/2026

- Luồng hoàn chỉnh: chọn/bỏ theo dõi nguồn từ catalog → đồng bộ thủ công một nguồn hoặc tất cả nguồn đang theo dõi → lưu và xem Bản tin. Bản tin 20 bài/trang, ưu tiên ngày đăng, dùng ngày nhận lần đầu khi thiếu; giờ trên UI là Việt Nam.
- Migration `src/main/resources/db/migration/V1__initial_schema.sql` tạo `source_target`, `content_item`, `item_source`, `reader_profile`, `subscription`. Flyway tự chạy, Hibernate chỉ xác nhận lược đồ. `ContentItem` dùng khóa URL chuẩn hóa; `ItemSource` giữ feed gốc và GUID theo feed. Mỗi lần nhập một nguồn dùng transaction riêng; nguồn lỗi không xóa bài cũ. Form ghi dữ liệu dùng POST và CSRF.
- `source/RssReader.java` tải đúng URL catalog, không theo redirect, có giới hạn thời gian và kích cỡ 2 MiB trước/sau giải nén, chặn DTD và thực thể XML ngoài. ROME đọc feed; jsoup chuyển trích đoạn về văn bản. Không tải toàn văn.
- `application-demo.yml` chỉ dùng hai fixture trong `demo/rss/`, dữ liệu được ghi nhãn và đi vào H2 file riêng. Profile thường dùng catalog 4 nguồn thật, không đọc dữ liệu demo.

### Kiểm tra thực tế

- Windows mặc định có Java 17 và chưa nhận `mvn`. Dùng JDK Microsoft 21.0.13.1 và Maven 3.9.11 portable trong thư mục tạm, không đổi Java/PATH hệ thống. `README.md` có lệnh thiết lập cho phiên PowerShell; ứng dụng chỉ bind localhost.
- Kiểm tra M0 bằng `mvn -B -ntp package` trên bản sao bộ khung, chạy JAR bằng JDK 21: trang chào trả HTTP 200. Không có repo Git ở thư mục dự án này.
- Phần M1 chạy `mvn -o -B -ntp verify` sau khi tải dependencies. **5 kiểm thử qua**, không lỗi. Kiểm thử qua HTTP và H2 in-memory: 4 bài, 5 quan hệ sau hai lần đồng bộ; bài trùng hiện một lần với hai nguồn. Ca một nguồn lỗi giữ bài cũ và thời điểm lần thành công trước, nguồn còn lại vẫn cập nhật. Kiểm tra bỏ theo dõi, từ chối ID không tồn tại và form thiếu CSRF. Kiểm thử parser bao gồm lọc URL, HTML, thiếu ngày, XML lỗi/DTD và giới hạn kích cỡ kể cả gzip.
- Smoke test JAR với H2 file tạm: chạy demo hai lần đều có 4 bài; sau khi dừng tiến trình và khởi động lại vẫn 4 bài. Trước đó phát hiện H2 cấu hình mặc định có thể mất lần ghi sát lúc dừng cưỡng bức; bản cuối đặt `WRITE_DELAY=0` cho hai DB file và đã kiểm tra lại. Chuyển sang profile thường bằng DB tạm khác: không có dữ liệu mẫu, nạp đúng 4 catalog thật. Không ghi đè DB của người dùng.

### RSS thật qua ứng dụng

Lần chạy cuối lúc 00:55 (giờ Việt Nam), bấm đồng bộ thật ở profile thường: cả 4 URL trả HTTP 200, ROME đọc được và dữ liệu vào H2. Trang Bản tin có 20 bài ở trang đầu và có liên kết sang trang tiếp.

| Nguồn | URL đã tải và parse trong Góc Tin | Mục đọc / bài mới |
|---|---|---:|
| VnExpress | `https://vnexpress.net/rss/khoa-hoc-cong-nghe.rss` | 60 / 60 |
| Thanh Niên | `https://thanhnien.vn/rss/cong-nghe.rss` | 50 / 50 |
| Dân trí | `https://dantri.com.vn/rss/cong-nghe.rss` | 100 / 100 |
| Nhân Dân | `https://nhandan.vn/rss/khoahoc-congnghe-1292.rss` | 50 / 50 |

Không còn URL nào trong catalog M1 chưa kiểm tra. Bốn nguồn không báo mục bị bỏ hoặc xung đột ở lần chạy này; đây không phải cam kết feed luôn truy cập được. Nhân Dân trả Content-Encoding gzip và lượt đầu không parse được; sau khi hỗ trợ giải nén có giới hạn, lần chạy cuối đọc được 50 mục. Không kiểm tra Lao Động, YouTube, Reddit và X vì ngoài M1.

## Phạm vi lần bàn giao M1

Lần bàn giao này chỉ đến M1. Các mốc sau được ghi riêng bên dưới.

## Bàn giao M2–M5 · 10/12/2026

### Đã triển khai

- **M2:** `V2__reader_rules_and_state.sql`, `ReaderRules`, `ItemStates`. Bộ lọc Unicode NFC, có ranh giới từ và ưu tiên loại trừ; trang xem thử giải thích tiêu đề/trích đoạn khớp. Bản tin chọn được nguồn; đã đọc và Đọc sau lưu độc lập. Đổi bộ lọc hoặc bỏ theo dõi vẫn xem được bài đã lưu.
- **M3:** `V3__reading_sessions.sql`, `ReadingSessions`. Chọn 5/10/20 bài chưa đọc; một phiên mở mỗi hồ sơ. Chốt thứ tự lúc tạo, kiểm tra vị trí khi POST để tránh xử lý hai lần, có kết thúc sớm và dữ liệu tồn tại qua restart. RSS định kỳ opt-in ở profile thường, không chạy trong demo.
- **M4:** `V4__youtube_video_catalog.sql`, `YouTubeClient`, `VideoController`, `VideoStore`. Video dùng `content_item` với định danh riêng, quản lý metadata theo kênh. Có lấy uploads playlist và kiểm tra khả dụng, giới hạn quota thủ công, gỡ kênh và dọn metadata cũ. Demo dùng 2 video giả lập; chạy thường thiếu `YOUTUBE_API_KEY` thì không gọi API.
- **M5:** Xác minh điều kiện và hiển thị ba trạng thái trong trang Nguồn; **chưa nghiệm thu live**. Lao Động chưa tìm được RSS do báo công bố và qua được tiêu chí lấy XML; Reddit thiếu quyền phê duyệt/OAuth; X thiếu quyền API và ngân sách được duyệt. Không lấy dữ liệu qua đường không chính thức, không bật các connector và không phát sinh phí. Xem [biên bản M5](docs/NGHIEM_THU_M5.md).

### Nghiệm thu ứng dụng

- JDK 21.0.13.1, Maven 3.9.11, `mvn -o -B -ntp verify`: 12/12 kiểm thử qua, gồm luồng HTTP thật với H2, parser RSS, quy tắc Unicode và stub YouTube. Không chạy mạng trong test tự động.
- Đã dùng bản JAR nâng **bản sao DB M1 → V4**: vẫn đủ 4 bài; lưu bài, bộ lọc và phiên đang mở còn sau khởi động lại. Profile thường khởi động riêng, khóa YouTube khi không có key. Không chỉnh DB cá nhân đang sử dụng.
- Còn giới hạn xác minh: lịch cập nhật mặc định tắt, chưa chạy thử định kỳ với báo thật; YouTube chưa thử live; không có xác minh live M5. Các bước chạy demo nằm trong `README.md`; trên Windows chạy `CHAY_DEMO.cmd` sau khi có JAR. Flyway có cảnh báo H2 2.4 mới hơn bản tài liệu của Flyway, nhưng migration DB mới và DB M1 sao chép đều đã chạy.

## Mẫu cập nhật sau mỗi mốc

- Mốc và trạng thái
- Chức năng đã chạy được
- File hoặc migration mới
- Lệnh đã chạy và kết quả quan sát được
- Giới hạn còn lại, nguồn chưa xác minh và việc kế tiếp

## Quy trình tự chạy và tiếp tục

- Mở `PROMPT_TU_DONG.txt` một lần cho AI. `automation/backlog.json` giữ tiêu chí từng thẻ và phụ thuộc; `automation/run.py status` cho biết việc đủ điều kiện. Chỉ ghi checkpoint khi kiểm thử qua.
- `automation/verify.py` chạy Maven trên JDK 21 rồi mở JAR demo trên cổng động/DB tạm, thử đồng bộ hai lượt, chống trùng, bộ lọc, Đọc sau, phiên đọc và video mẫu. Không cần khóa nhà cung cấp. Có cấu hình Mockito cho máy cloud không hỗ trợ JVM self-attach.
- Xem `docs/QUY_TRINH_AI.md`, `docs/CHAY_CLOUD.md` và `docs/MA_TRAN_KIEM_THU.md`. Đã chuẩn bị CI Java 21 nhưng không tạo repository từ xa, không push hay tự merge.
- Các thẻ M4 live và M5 là điểm dừng bắt buộc cho runner. Chưa xác minh live YouTube, Lao Động, Reddit hay X trong đợt này.

## Quy trình tự chạy và QA qua đêm · 10/12/2026

- Mở `PROMPT_TU_DONG.txt` một lần để giao việc. `automation/backlog.json` có điều kiện, thứ tự và tiêu chí. `automation/verify.py` chạy Maven Java 21, kiểm tra JAR demo qua HTTP. Thẻ live không tự chạy. Có CI Java 21 mẫu, chưa push hoặc bật trên GitHub.
- Đã nghiệm thu trên Linux cloud: 20/20 kiểm thử Java, 3/3 kiểm thử hàng đợi. Thêm ca giới hạn phiên đọc, GUID trùng URL khác và nâng DB file V1 lên V4. Chi tiết ở `docs/evidence/`. Không dùng khóa API hoặc DB cá nhân.
- Bản máy ảo chạy được hàng đợi kiểm tra; việc gọi thêm Codex CLI trong môi trường Dot Cloud bị chặn ghi dữ liệu phiên. Dot thực hiện trực tiếp hai thẻ QA còn lại; không thay quyền để vượt chặn. Xem `docs/CHAY_CLOUD.md` để kích hoạt tùy chọn trên môi trường phù hợp.
- M4 YouTube đã có demo và adapter, chưa xác minh API thật. M5 vẫn chờ nguồn RSS chính thức/quyền/ngân sách; không có connector nào của M5 được bật.

## Nghiệm thu lại M0–M5 · 10/12/2026, 07:57–08:00 (giờ Việt Nam)

- **M0:** Đã build lại từ thư mục `target` trống trên Linux cloud, JDK 21.0.13.1 và Maven 3.9.11. JAR tự chạy được. Kết quả cuối: **22/22 kiểm thử Java, 3/3 kiểm thử điều phối**.
- **M1:** Demo trên DB file tạm: đồng bộ hai lần vẫn 4 bài, bài Java có đủ hai nguồn. Test Java xác nhận 5 quan hệ, cô lập lỗi nguồn; test Flyway nâng DB V1 lên V4. Thử riêng bốn RSS thật qua JAR với DB sạch, mỗi nguồn đồng bộ thành công và hiển thị 20 bài ở trang đầu. Con số 20 là kích thước trang, không phải tổng bài đã nhập.
- **M2:** Sửa form từ khóa không hợp lệ: trang Bộ lọc hiện lý do và giữ cấu hình cũ. Smoke test đối chiếu cả bộ lọc và Đọc sau sau khi dừng/mở lại JAR.
- **M3:** Smoke test giữ phiên đang đọc qua khởi động lại và xử lý xong đúng số mục. Hai test lịch mới xác nhận lịch chạy trong chế độ thường khi bật, bị vô hiệu mặc định và không chạy trong demo. Test lịch bằng dịch vụ giả, chưa chạy lịch với báo thật.
- **M4:** Nạp lại video mẫu ngay được, vẫn cùng 2 ID và không tạo bản sao. Thời gian chờ API thật không đổi. Profile thường sạch thiếu key không nạp video hay gửi yêu cầu YouTube. Chưa xác minh API thật; một lần GET Atom của kênh Lao Động chỉ trả khung feed không có video, không đủ làm phương án thay thế.
- **M5:** Profile thường hiển thị đủ ba trạng thái chờ, không bật đồng bộ ba nguồn. Hai URL RSS ứng viên trên tên miền Lao Động trả HTTP 200 nhưng nội dung là HTML, không phải RSS. Không gọi Reddit/X hoặc chi tiền. Chi tiết trong `docs/NGHIEM_THU_M5.md`.

Lệnh lặp: `python automation/verify.py --offline`, `python -m unittest discover -s automation -p 'test_*.py'`. Thêm `--live-rss` để phát lại lần thử bốn báo thật. Verifier đợi catalog sẵn sàng, khởi động lại demo và dùng DB khác khi kiểm tra chế độ thường. Không sửa DB người dùng hay migration V1–V4. Flyway vẫn cảnh báo phiên bản H2 chưa nằm trong danh sách đã xác minh của Flyway; cả DB mới và DB V1 sao chép đều qua kiểm thử. [Hướng dẫn tự học](docs/HUONG_DAN_HOC.md) có bốn buổi thực hành và câu hỏi bảo vệ.


### Xác nhận trên Windows

Bản ZIP mã nguồn được giải nén vào thư mục tạm và chạy trên Java 21: 22/22 kiểm thử Java, 3/3 kiểm thử điều phối, JAR qua kiểm tra demo và profile thường. Khi chạy offline trong môi trường kiểm tra, chỉ định kho Maven local đã có dependency. Đã cập nhật JAR mà CHAY_DEMO.cmd sử dụng, không sửa DB đang dùng.

## Sửa hồi quy M1–M2 · 10/12/2026

- **M1 · RSS đổi URL.** Migration `V5__rss_article_urls.sql` tạo bảng `rss_article_url` và nạp khóa URL đang lưu của các bài báo. Khi một feed giữ nguyên GUID và đổi sang URL mới, `FeedImport` lưu khóa mới cùng ID bài, đồng thời dùng URL mới làm liên kết hiển thị. URL cũ vẫn nhận diện được bài, kể cả khi xuất hiện lại trong feed khác. Các nguồn, trạng thái đã đọc, Đọc sau và phiên đọc tiếp tục tham chiếu cùng ID. Trường hợp URL và GUID trỏ tới hai bài đã có vẫn được ghi là xung đột.
- **M2 · Phân trang Bản tin.** `ReaderFeed` dùng `Slice`. Sau khi bỏ qua số bài khớp thuộc các trang trước, Bản tin lấy 20 bài và dừng khi gặp bài khớp thứ 21 để biết có trang kế tiếp. Kiểm thử với 105 bài khớp xác nhận trang đầu chỉ tải lô ứng viên đầu tiên. Ca từ khóa thưa xác nhận thứ tự qua nhiều lô, quy tắc Unicode và loại trừ, cùng mốc đúng 20 kết quả.
- **Kiểm thử trên Windows.** `python automation/verify.py --offline` đạt **27/27 kiểm thử Java** với JDK 21.0.13.1 và Maven 3.9.11. Có ca đổi URL ở bài một nguồn và nhiều nguồn, giữ trạng thái sau đồng bộ lặp, cũng như nâng H2 từ V1 và V4 lên V5. JAR mới qua kiểm tra demo, khởi động lại và profile thường. `python -m unittest discover -s automation -p 'test_*.py'` đạt **3/3 kiểm thử điều phối**. `CHAY_DEMO.cmd` dùng JAR vừa build.
- **RSS thật.** Thử riêng với JAR mới trên DB tạm. VnExpress, Thanh Niên, Dân trí và Nhân Dân đều đồng bộ thành công, mỗi nguồn hiển thị 20 bài ở trang đầu. Lượt kiểm tra dùng DB tạm và giữ DB cá nhân ngoài phạm vi.
- **Giới hạn và bước tiếp.** Với từ khóa hiếm, Bản tin có thể phải đọc tới cuối để xác định trang cuối. V5 nạp các khóa URL còn lưu và giữ nguyên các ID đã tồn tại. Nếu gặp bài đã trùng từ trước, đối chiếu nguồn và trạng thái đọc trước khi quyết định gộp. Cảnh báo tương thích H2 của Flyway vẫn xuất hiện, còn các ca nâng DB đã qua.

## Nghiệm thu lịch RSS thật M3 · 10/12/2026

- Chạy JAR đã đóng gói bằng JDK 21, profile thường, cổng HTTP ngẫu nhiên trên loopback và H2 file tạm qua TCP loopback để truy vấn trong lúc chạy. Đặt `--app.sync.scheduled-enabled=true --app.sync.interval-ms=20000` cho lần thử. Thao tác HTTP duy nhất làm thay đổi dữ liệu là theo dõi VnExpress. Cả hai lượt đồng bộ do lịch chạy.

| Chu kỳ | Thành công lúc (giờ Việt Nam) | Mục RSS đọc được | Bài mới | Tổng bài / liên kết nguồn / khóa URL |
|---|---|---:|---:|---:|
| 1 | 08:51:22 | 60 | 60 | 60 / 60 / 60 |
| 2 | 08:51:42 | 60 | 0 | 60 / 60 / 60 |

- Sau mỗi lượt, truy vấn `source_target`, `subscription`, `content_item`, `item_source` và `rss_article_url`. VnExpress có hai mốc thử và thành công khác nhau. Thanh Niên, Dân trí và Nhân Dân đều ở trạng thái `NEW`, để trống thời điểm thử và thành công, có 0 liên kết bài–nguồn. So sánh 60 bản ghi giữa hai lượt xác nhận ID, khóa định danh, URL, GUID và tiêu đề đều khớp. Bản tin hiển thị bài qua HTTP.
- Ở lượt khảo sát trước, feed đổi giữa hai chu kỳ và tổng số tăng từ 60 lên 61. Lần nghiệm thu trong bảng dùng DB mới và so sánh từng bản ghi để kiểm tra chống trùng. Kết quả áp dụng cho hai chu kỳ VnExpress trên DB tạm với khoảng nghỉ thử 20 giây. Cấu hình vận hành mặc định vẫn tắt lịch, với khoảng nghỉ 30 phút khi bật.
- RSS công khai chạy với khóa YouTube để trống. M4 cần API key của Google Cloud đã bật YouTube Data API v3, đặt qua `YOUTUBE_API_KEY` trước khi mở ứng dụng ở profile thường, cùng Channel ID công khai bắt đầu bằng `UC` nhập ở trang Video. M4 vẫn chờ nghiệm thu API thật. Xem [hướng dẫn M4](README.md#m4-youtube).

## Xác minh lại video YouTube đã lưu · 10/12/2026

- Khi đồng bộ một kênh, `VideoController` lấy các ID video đã lưu từ `VideoStore`. `YouTubeClient` hợp nhất chúng với tối đa 50 ID mới nhất trong danh sách tải lên, bỏ ID trùng và xác minh theo lô tối đa 50 ID qua `videos.list`. Video cũ còn công khai được làm mới trên cùng ID nội bộ. Video riêng tư, không công khai hoặc vắng trong phản hồi hợp lệ bị gỡ khỏi dữ liệu cục bộ.
- Ứng dụng áp dụng kết quả trong một giao dịch sau khi xác minh thành công toàn bộ các lô. Lượt đồng bộ lỗi giữ dữ liệu video đã lưu và cập nhật trạng thái lỗi của kênh. Dùng lược đồ hiện tại, demo vẫn dùng fixture.
- **Kiểm thử trên Windows.** `python automation/verify.py --offline` build JAR và chạy **29/29 kiểm thử Java** đạt. Ca HTTP với H2 và phản hồi giả lập xác nhận video cũ ngoài danh sách mới được làm mới hoặc gỡ theo trạng thái, đồng thời kiểm tra dữ liệu còn nguyên sau lỗi HTTP 503. Ca chia lô xác nhận 52 ID khác nhau được gửi thành 50 và 2 ID, mỗi ID chỉ xuất hiện một lần. Bộ điều phối đạt **3/3 kiểm thử** với `python -m unittest discover -s automation -p 'test_*.py'`.
- JAR mới chạy qua kiểm tra HTTP ở chế độ demo, giữ dữ liệu sau khi khởi động lại và xác nhận tình trạng thiếu khóa ở chế độ thường trên DB tạm.
- **Bước tiếp theo.** Nghiệm thu M4 live bằng khóa `YOUTUBE_API_KEY` của dự án và một kênh công khai trong profile thường. Lượt kiểm thử này dùng phản hồi giả lập cho YouTube.

## Nghiệm thu đồng bộ YouTube thật M4 · 10/12/2026

- Sửa tham số `fields` của `channels.list` bị thiếu dấu ngoặc đóng và bổ sung kiểm tra giá trị truy vấn trong `YouTubeClientTest`. Chạy lại `python automation/verify.py --offline`: 29/29 kiểm thử Java đạt, JAR qua kiểm tra demo và chế độ thường.
- Lúc **09:27:46 giờ Việt Nam**, JAR mới đồng bộ thành công kênh **Google for Developers** (`UC_x5XG1OV2P6uZZ5FSM9Ttw`) ở chế độ thường, dùng khóa do người dùng nhập trên máy và DB H2 tạm. Trang Video báo **“Đã cập nhật 50 video.”**
- Đối chiếu qua HTTP và truy vấn `youtube_metadata` theo ID kênh: **50 thẻ video, 50 liên kết YouTube và 50 bản ghi trong DB tạm**. Tập ID YouTube trong liên kết khớp đúng 50 ID duy nhất trong DB. Lượt này xác minh đồng bộ ban đầu với API thật. Các ca chuyển riêng tư, gỡ video cũ và phản hồi lỗi đã được kiểm tra bằng dữ liệu giả lập.

### Nghiệm thu đồng bộ lặp YouTube thật

- Chạy hai lần đồng bộ kênh **Google for Developers** (`UC_x5XG1OV2P6uZZ5FSM9Ttw`) trên cùng một DB H2 tạm mới. Trước lượt đầu, thêm một bản ghi kiểm tra cho video công khai **Hands on with Gemini 3.7 Flash** (`kacf2bib-X0`), đã xác nhận thuộc kênh và nằm ngoài 50 lượt tải lên mới nhất. Giữa hai lượt, đặt `next_attempt` của kênh về `NULL` trong DB tạm để thử ngay thay vì đợi 5 phút.

| Lượt | Giờ xác minh video cũ (giờ Việt Nam) | Thẻ video trên giao diện | ID YouTube duy nhất trong DB |
|---|---|---:|---:|
| 1 | 09:31:16 | 51 | 51 |
| 2 | 09:31:19 | 51 | 51 |

- Hai lượt có cùng tập 51 ID YouTube và cùng 51 ID nội bộ. Cả 51 bản ghi đều có `verified_at` mới ở lượt hai, gồm video cũ đã thêm. Tập ID trong liên kết trên giao diện khớp với DB ở từng lượt. Lượt hai tạo **0 bản ghi trùng**. Ca gỡ video khi chuyển riêng tư vẫn có bằng chứng từ kiểm thử giả lập.

## Giao diện đọc tin · 10/12/2026

- Làm lại sáu màn hình Thymeleaf và `goc-tin.css` theo bố cục tạp chí. Bản tin có ảnh bìa, bài dẫn và khung lọc nguồn. Trang Bộ lọc đặt biểu mẫu cạnh kết quả xem thử, Phiên đọc có thanh tiến độ, Video có lưới thẻ và khung quản lý kênh.
- `VideoStore` cung cấp mã video và thời lượng dễ đọc. Ảnh thu nhỏ YouTube tải khi cần ở chế độ thường. Chế độ demo dùng bìa cục bộ và thẻ minh họa. Giao diện dùng lược đồ hiện có.
- `python automation/verify.py --offline` đạt **29/29 kiểm thử Java** và kiểm tra JAR ở demo lẫn chế độ thường. `python -m unittest discover -s automation -p 'test_*.py'` đạt **3/3**. Edge kiểm tra sáu trang demo ở bề rộng **1360 px** và **390 px**, xác nhận điều hướng đánh dấu đúng trang, không tràn ngang và tải được ảnh bìa cục bộ. Dữ liệu xem trước nằm trong DB demo tạm.
- Ảnh bìa tạo bằng ImageGen tích hợp, lưu ở [`editorial-desk.webp`](src/main/resources/static/editorial-desk.webp) dưới dạng WebP. Nội dung prompt được lưu bên dưới để tái tạo.

```text
Use case: photorealistic-natural. Asset: horizontal editorial masthead photograph for Góc Tin, a Vietnamese tech news-reading app. A folded ivory newspaper on a warm off-white desk, its abstract black column lines too small to read, glass of dark coffee and black pen, with a small olive branch. Composition: intimate three-quarter overhead view, objects concentrated in center-right, gentle natural shadow across the pale limestone surface, crop-safe 3:2 frame. Color: parchment, muted moss green and charcoal. Calm, refined contemporary independent magazine art direction, natural morning window light, tactile paper grain. No legible text, no brand marks, no watermarks, no rendered UI.
```

## Tái cấu trúc theo tính năng · 11/12/2026

- Tách HTTP của Nguồn và Phiên đọc thành `SourceController` và `SessionController`. `ReaderController` giữ Bản tin, Bộ lọc và Đọc sau. Theo dõi nguồn thuộc `source`. Đồng bộ thủ công và lịch RSS tiếp tục dùng `FeedSync`.

- `VideoService` điều phối đồng bộ và gỡ kênh. `VideoWriter` giữ giao dịch cập nhật, `VideoRepository` giữ SQL, `video.youtube` chứa adapter. Truy vấn Bộ lọc, trạng thái đọc và phiên đọc nằm trong repository tương ứng. Lớp web ánh xạ lỗi đầu vào và lỗi không tìm thấy về HTTP 400/404.

- Gom template theo tính năng và đưa fragment vào `templates/fragments/`. Chuyển PDF học tập xuống `docs/hoc-tap/` và prompt M1 xuống `docs/lich-su/`. [AGENTS.md](AGENTS.md) và [thiết kế kỹ thuật](docs/THIET_KE_KY_THUAT.md) ghi nơi đặt mã, quy tắc layer và kiểm thử. Giữ URL, lệnh khởi chạy, các profile và migration V1–V5.

- **Kiểm thử Windows.** Build sạch `python automation/verify.py --offline` với JDK 21, Maven 3.9.11 và cache dependency local đạt **29/29 kiểm thử Java**. Verifier qua luồng JAR demo và chế độ thường với DB tạm, gồm giữ Đọc sau và phiên đọc qua khởi động lại. `python -m unittest discover -s automation -p 'test_*.py'` đạt **3/3**. Chạy `CHAY_DEMO.cmd` với H2 trong bộ nhớ, sáu trang và hai tài nguyên CSS/WebP đều trả HTTP 200. Đã dừng tiến trình demo thử.

- **Giới hạn.** Snapshot này thiếu `.git`, nên đối chiếu cây, link tài liệu và nội dung JAR trực tiếp. Đợt kiểm thử dùng fixture hoặc stub local. Flyway tiếp tục báo cảnh báo phiên bản H2, hai ca nâng cấp file H2 V1/V4 lên V5 đều qua.

## Chuẩn hóa build và quy trình nhóm · 11/12/2026
Snapshot `goc-tin 0.1.0-SNAPSHOT` dùng Maven Wrapper 3.3.4 và Maven 3.9.11. SHA-256 của `pom.xml` trong đợt nghiệm thu là `d3a6321ece37dcd65b69512da6beea3259089753373e9967278fb8990547f376`. Workspace thiếu `.git`, nên đối chiếu tệp, lệnh và nhật ký của bản sao sạch.
- **Setup.** Thêm `mvnw`, `mvnw.cmd`, `.mvn/wrapper/maven-wrapper.properties` với SHA-256 và Maven Enforcer kiểm tra Java 21. `CHAY_DEMO.cmd` dùng Java từ `JAVA_HOME` hoặc `PATH`. Verifier gọi Wrapper và dùng Python 3.10+. Máy Windows nghiệm thu có JDK 21 tại `%LOCALAPPDATA%\Programs\Microsoft OpenJDK\jdk-21.0.13.1+2`. Terminal mặc định vẫn báo Java 17.
- **Dữ liệu và kiến trúc.** [.env.example](.env.example) liệt kê biến cấu hình. Các test tích hợp ghim DB H2 trong bộ nhớ, ca nâng cấp dùng file tạm. [Thiết kế kỹ thuật](docs/THIET_KE_KY_THUAT.md) ghi quyền sở hữu, điểm gọi và hai sơ đồ. Mã nghiệp vụ, URL và Flyway V1–V5 giữ nguyên.
- **Quy trình.** [CONTRIBUTING.md](CONTRIBUTING.md) hướng dẫn nhận thẻ, tạo nhánh, review, nghiệm thu và hoàn tác. Thẻ SETUP-A/B/C trong backlog hiện có chờ nhóm điền người làm, người review và PR. Workflow CI chạy Wrapper trên Windows và Ubuntu trong đường dẫn có dấu/khoảng trắng.

### Kiểm thử đã chạy

| Môi trường | Lệnh và kết quả |
| --- | --- |
| Windows 11, Microsoft JDK 21.0.13.1 | `mvnw.cmd -v` tải Maven 3.9.11 từ cache Wrapper rỗng. `python automation/verify.py` tải dependency vào kho mới và qua **29/29** kiểm thử cùng smoke JAR sau lần chạy lại. Lượt đầu JVM hết bộ nhớ khi WSL đang khởi tạo. Lượt lại dùng cùng kho vừa tải, chạy tuần tự với `JAVA_TOOL_OPTIONS=-Xmx512m -XX:ActiveProcessorCount=2 -XX:+UseSerialGC`. Kiểm thử tích hợp xác nhận giữ bài qua lỗi nguồn và nâng H2 V1/V4 lên V5. Smoke JAR xác nhận đồng bộ lặp, Đọc sau và phiên đọc qua restart. Hai lệnh README `mvnw.cmd test` và `mvnw.cmd package` đều đạt khi chọn JDK ở vị trí ổn định. |
| Windows 11, Temurin Java 17 | `mvnw.cmd -o validate` dừng với thông báo chỉ JDK 21. `CHAY_DEMO.cmd` cũng dừng và chỉ cách đặt `JAVA_HOME`. |
| Windows 11, kiểm thử bổ sung | `python -m unittest discover -s automation -p 'test_*.py'` đạt **3/3**. `CHAY_DEMO.cmd` với JDK 21, cổng động và H2 trong bộ nhớ trả HTTP 200. Thử đặt URL DB ngoài vào môi trường xác nhận test và verifier dùng DB cô lập, không tạo DB theo URL đó. |
| Ubuntu Base 24.04.5 trên WSL 2, Ubuntu JDK 21.0.13.1 | `sh ./mvnw -v` tải Maven 3.9.11 trong môi trường sạch. `python3 automation/verify.py` build JAR và qua **29/29** kiểm thử. `python3 -m unittest discover -s automation -p 'test_*.py'` đạt **3/3**. Chạy lại hàm `demo_smoke` trên JAR vừa build với `unshare --net` và chỉ bật loopback. Luồng demo, khởi động lại và kiểm tra DB riêng đều đạt. Bản WSL tạm đã được gỡ. |

### Việc nhóm còn xác nhận

- Chạy CI trên repo của nhóm và cấu hình required checks theo quyền quản trị. Workflow đã có trong snapshot.
- Một thành viên khác tự chạy từ README và ghi thời gian đến lần nạp demo, bước vướng và kết quả. Tiêu chí diễn tập độc lập còn chờ.
- Cách quay lại nằm trong [CONTRIBUTING.md](CONTRIBUTING.md#nhánh-kiểm-thử-và-pr). Khi hoàn tác code, giữ DB local và migration đã áp dụng.

## Bản ứng viên cục bộ cho đợt nộp 17/12 · 12/12/2026

- **Phạm vi.** Chặng 1 yêu cầu demo offline M1–M3 và nghiệm thu YouTube live M4 trên cùng JAR bàn giao. Chốt nội bộ dự kiến ngày 16/12. Cập nhật README, đặc tả, kế hoạch, trạng thái nguồn và ma trận kiểm thử, kèm [hồ sơ bàn giao](docs/BAN_GIAO_2026-12-17.md). Bản ứng viên dùng Flyway V1–V5.
- **Bản ứng viên.** Workspace thiếu `.git`. Dùng bản sao sạch trong đường dẫn có dấu và khoảng trắng, bỏ `target`, DB cá nhân và cấu hình khóa. Đối chiếu danh sách SHA-256 của tệp nguồn, build, CI và automation với workspace trước khi lưu JAR. Mã snapshot `c0d10901d4564dc2c463f32333a17bcb4a76f9f94335c3219837b585ef8e1cd7`. JAR ở `target/ban-giao-20261217-c0d10901d456/goc-tin-0.1.0-SNAPSHOT.jar`, SHA-256 `b8fd7b70cbec3cd5430b3df0ba8f178cdb667172b19ab2454b4e44fbfa60fddf`. Cùng thư mục có hai danh sách checksum để đối chiếu.
- **Kiểm thử Windows.** `python automation/verify.py --offline` đạt **29/29** với JDK 21.0.13.1, Maven Wrapper 3.3.4 và Maven 3.9.11. JAR đạt ca demo qua HTTP, gồm RSS lặp, lọc lỗi không đổi cấu hình, giữ Đọc sau và phiên đọc qua khởi động lại, nạp video mô phỏng hai lượt. Profile thường dùng DB tạm riêng, xác nhận thiếu khóa YouTube và ba nguồn M5 ở trạng thái chờ. `python -m unittest discover -s automation -p 'test_*.py'` đạt **3/3**. Lượt build đầu trong sandbox Windows lỗi truy cập đường dẫn cache khi javac đóng tệp JAR. Lượt lại chạy với cache tạm đã nạp và quyền thực thi phù hợp, các bước build và kiểm thử đều đạt. Flyway vẫn cảnh báo phiên bản H2. Ca nâng V1/V4 lên V5 đạt.
- **Giao diện.** Edge headless chạy đúng JAR ứng viên trên cổng loopback, dùng profile demo và H2 in-memory. Sáu trang ở 390 px không tràn ngang, đánh dấu đúng mục điều hướng và các nút, ô chọn, vùng nhập trong nội dung chính nằm trong màn hình. Dùng Tab và Enter để mở Nguồn, theo dõi, đồng bộ, điền và lưu bộ lọc. Đây là kiểm tra cục bộ, chưa có thành viên khác tự chạy theo README.
- **Lối chạy Windows.** `CHAY_DEMO.cmd` khởi động đúng JAR ứng viên và trả HTTP 200 với nhãn dữ liệu mô phỏng trên trang Nguồn. Lượt này dùng cổng loopback động và DB trong bộ nhớ. Dừng hai tiến trình của lượt thử sau khi xác minh.
- **Còn chờ trước khi chốt.** Xác nhận repo/checkout nhóm để gắn commit đích và kiểm tra CI Windows/Ubuntu trên repo đó. Ghi người làm, người review và kết quả diễn tập độc lập. Môi trường hiện chưa có `YOUTUBE_API_KEY` của dự án, chưa chạy M4 live trên JAR này. Bằng chứng ngày 10/12 dùng để đối chiếu kết quả lần nghiệm thu mới. Giữ `M4-LIVE` và quyết định bàn giao ở trạng thái chờ.

### Bổ sung bộ demo và bằng chứng · 12/12/2026

- **Bộ demo độc lập.** Thư mục `target/ban-giao-20261217-c0d10901d456/` có JAR, checksum, [launcher Windows](docs/ban-giao/CHAY_DEMO_DOC_LAP.cmd), [hướng dẫn](docs/ban-giao/HUONG_DAN_DEMO.md) và [phiếu diễn tập](docs/ban-giao/PHIEU_DIEN_TAP.md). Chép riêng JAR và launcher sang thư mục tạm sạch có dấu và khoảng trắng. Trang Nguồn trả HTTP 200 với nhãn dữ liệu mô phỏng. DB sinh bên trong thư mục bản sao. Đã dừng tiến trình sau lượt thử.
- **Công cụ M4.** [Lệnh nghiệm thu](docs/ban-giao/kiem_tra_youtube.py) đọc H2 từ thư viện trong JAR và dùng DB tạm. Chế độ fixture chạy hai lượt, giữ ID nội bộ 1 và 2, cập nhật mốc xác minh của cả hai, ghi JSONL gắn với SHA-256 JAR. Kiểm tra thêm parser với liên kết YouTube mẫu và ca hai liên kết trỏ đến ID khác nhau. Chế độ live dừng ở bước kiểm tra khóa. `M4-FIXTURE.jsonl` trong thư mục bàn giao là bằng chứng của chế độ `fixture`.
- **RSS thật trên JAR ứng viên.** Dùng profile thường và DB tạm. Lượt đầu VnExpress, Thanh Niên và Nhân Dân đều có 20 bài ở trang 1. Dân trí chưa có bài ở lượt đó, sau đó chạy lại riêng nhập **100 bài**. Lượt đủ bốn nguồn tiếp theo nhập lần lượt **60, 50 và 100 bài** từ VnExpress, Thanh Niên, Dân trí. Nhân Dân báo “Hết thời gian tải RSS” ở lượt này. Cả bốn nguồn đều đã thành công ở ít nhất một lần, với kết quả dao động theo lượt. [Danh mục RSS của Dân trí](https://dantri.com.vn/rss.htm) vẫn trỏ đến đường dẫn Công nghệ đang dùng.

### Việc chuẩn bị trước khi chốt · 12/12/2026

- **Bộ phát hành ngoài vùng build.** Bản phát hành dùng `ban-giao/2026-12-17-c0d10901d456/`. SHA-256 JAR vẫn là `b8fd7b70cbec3cd5430b3df0ba8f178cdb667172b19ab2454b4e44fbfa60fddf`. [Công cụ đối chiếu](docs/ban-giao/doi_chieu_ung_vien.py) xác nhận JAR và 82 tệp trong manifest khớp snapshot hiện tại. Ca âm trên thư mục tạm phát hiện tệp thiếu, lệch, thêm, JAR bị đổi và đường dẫn manifest vượt phạm vi. Hồ sơ phân biệt bằng chứng build từ commit với bằng chứng chạy đúng JAR đã phát.
- **Diễn tập.** [Kịch bản 7 phút](docs/ban-giao/KICH_BAN_BAO_VE.md) có phân vai và quy trình ghi nhận RSS lỗi theo nguồn. Ca HTTP tự động trên đúng JAR đã phát chạy demo, lọc, Đọc sau, phiên đọc qua khởi động lại và kiểm tra profile thường trong 101,3 giây. Ca tích hợp `M1DemoTest` chạy lại đạt 1/1, kiểm tra một nguồn fixture lỗi, nguồn còn lại cập nhật và bài đã có được giữ. Bản phát hành kèm `DIEN_TAP_CUC_BO.txt`. Bộ điều phối đạt 3/3 kiểm thử.
- **Thiết kế chặng hai.** [Thiết kế sao lưu và khôi phục](docs/THIET_KE_SAO_LUU_KHOI_PHUC.md) có phạm vi dữ liệu, quy tắc nhập vào DB mới và ca nghiệm thu thất bại. Phép thử sao chép H2 cùng phiên bản trên dữ liệu tạm giữ hai nguồn, bài lưu, bộ lọc và phiên ở 1/4. Khởi động và kiểm tra mất 15 giây. SHA-256 DB nguồn tạm giữ nguyên. Chức năng xuất và nhập có phiên bản còn ở bước thiết kế.
- **Điều kiện chốt còn mở.** Cần checkout/commit chính thức và kết quả CI của nhóm, khóa để làm hai lượt YouTube live trên đúng JAR và lượt diễn tập của thành viên khác.

## M1–M4 · Đọc và xem tại Góc Tin · 16/12/2026

- Bản tin có ba chế độ, video dùng chung fragment với trang Video. Aa lưu phông và cỡ chữ trên trình duyệt. Bộ lọc thêm gợi ý theo 7 chủ đề vào cả hai ô, vẫn nhập tay. Xem `static/reader.js`, `goc-tin.css`, các template reader, video, session và fragments.
- `ReaderController`, `ArticleReader`, `ContentRepository`, `ArticlePage` lấy văn bản khi chọn bài. Phiên đọc có thêm trích đoạn. Không đổi lược đồ, không lưu toàn văn. Bài đặc biệt có thể thiếu đoạn, ảnh và video trong bài báo chưa được trích xuất. Chưa xác minh quyền tái xuất bản, giữ phạm vi local.
- Kiểm tra riêng adapter Java bằng URL bài từ RSS thật ngày 16/12. Bài thử VnExpress và Nhân Dân trả 10 đoạn mỗi bài, Thanh Niên 7 đoạn. Dân trí ban đầu trả 0, sau khi bổ sung selector trả 28 đoạn. Đây là kiểm tra mẫu, chưa đối chiếu toàn bộ nguyên bản.
- JDK 21 và Maven Wrapper, `python automation/verify.py --offline` đạt 31/31 cùng kiểm tra JAR demo, khởi động lại và profile thường không khóa. Edge headless trên DB tạm đạt 6 trang ở 390 px, thao tác bàn phím, gợi ý, đọc bài mẫu, mở video mô phỏng, ghi nhớ Tahoma 22 px. Ba chế độ không tràn ngang ở 320, 390, 768, 1024 và 1440 px. Không có .git để xem diff.
- Bản mới ở target, hai tệp MO_GOC_TIN.cmd và MO_DEMO.cmd chỉ dành cho máy này với JDK 21 tạm. Thư mục ban-giao cũ giữ nguyên. Chưa có YOUTUBE_API_KEY để kiểm tra phát video thật từ kênh đồng bộ. Cần thử video cho phép và cấm nhúng, sau đó nghiệm thu lại trước khi thay bản bàn giao.

## M1–M4 · Kiểm tra trải nghiệm đọc và xem · 16/12/2026

- Bản cũ có tiêu đề rất lớn, thẻ dài, thiếu ảnh, trích đoạn chứa cả đường dẫn tin liên quan và thời gian RSS +07:00 bị bỏ qua. Cập nhật RssReader, FeedImport, ContentItem và V6 để nhập bìa và chuẩn hóa dữ liệu. ArticlePage và reader.js dựng khối nội dung, ảnh và chú thích theo thứ tự, có thể thử lại khi lỗi. Màn hình đầu hỗ trợ theo dõi và đồng bộ cùng lúc. Cho phép chuyển bài và lưu khi đang đọc. Dán liên kết YouTube ở Bản tin hoặc Video để phát ngay.
- Maven Wrapper, JDK 21. Kiểm thử trọng điểm đạt 11/11 trước khi thêm ca ảnh đầu bài. Bản cuối chạy python automation/verify.py --offline trên bản sao ngoài thư mục đang chạy, 34/34 test, qua nâng DB V1 và V4 lên V6, JAR demo và profile thường. So khớp từng tệp src và kiểm tra ZIP/JAR. Không có .git. SHA-256 JAR 93f5a8cfdcebcd435fe93e466b800dad1c430e700eca431e964502976960feb2.
- Edge headless, DB tạm, profile thường, 4/4 nguồn đồng bộ từ trang đầu. Kiểm tra 2 bài mỗi báo. VnExpress 3 ảnh, Thanh Niên 2, Dân trí 10, Nhân Dân 3. 18/18 ảnh tải thành công, 15 chú thích. Đối chiếu các đoạn p, h2–h4 và li có nội dung trong vùng bài gốc, loại khối liên quan và chú thích, không phát hiện thiếu văn bản trên 8 mẫu. Ảnh đại diện Nhân Dân nằm ngoài thân bài đã được bổ sung sau lượt thử đầu. Không bao quát mọi bố cục. Thử đổi nguồn, bài kế, lưu từ cửa sổ đọc, Đọc sau, cả ba chế độ ở 320/390/768/1024/1440 px với Tahoma 22 px không tràn ngang. Mô phỏng kích thước màn hình trên PC.
- Thử YouTube thật M7lc1UVf-VE qua youtu.be trên bản kiểm tra trước bước bổ sung ảnh đầu bài, bấm nút phát trong iframe, thấy thời gian tiến tới 0:10/22:23, đóng xóa iframe. Edge tắt âm thanh khi thử, chưa xác nhận âm thanh. URL ngoài YouTube bị từ chối. Chưa nghiệm thu đồng bộ kênh live do thiếu YOUTUBE_API_KEY. Chưa xác nhận phát HLS báo trên trình duyệt hỗ trợ. Cần kiểm tra thêm bài dạng đồ họa, album, video hạn chế nhúng và thiết bị thật.
- Maven không đổi tên được JAR đang có tiến trình sử dụng, đã đóng gói ở bản sao và chép JAR hoàn chỉnh về target. Không dừng ứng dụng cũ. Thư mục target/GocTin-Doc-Xem có launcher riêng cổng 8096 và DB riêng. Ảnh kiểm thử ở target/kiem-tra-giao-dien. Không thay đổi bản ban-giao trước đây.

## M2 và M4 · Cá nhân hóa theo kênh YouTube đã đăng ký · 16/12/2026

- Tái sử dụng kết nối YouTube chỉ đọc của chặng hai. `MO_GOC_TIN_CA_NHAN.cmd` chạy bản mới với DB báo cũ tại 8096, không lấy danh sách kênh mẫu. Đã sao lưu DB khi chuyển bản. Giữ nguyên cổng 18873 và các ứng dụng khác. Không ghi tên kênh, danh sách tài khoản hay khóa vào mã nguồn.
- `Discovery`, `YouTubeOAuth`, `YouTubeClient`, `VideoController` và `discover.js` tải kênh, xếp xen kẽ, hỗ trợ xem theo kênh, mới nhất, xem sau, ẩn, hiện lại và hàng đợi. `ReaderFeed` và `ReaderController` tìm tin trên tập đã lọc trước phân trang. Tìm video trong danh sách đã đồng bộ. Trạng thái trong trình duyệt độc lập với tài khoản YouTube. Không đổi DB.
- JDK 21 và Maven Wrapper. 9 kiểm thử trọng điểm OAuth/API đạt. Bản tích hợp đạt 39/39 Java và python automation/verify.py --offline trong thư mục tạm, gồm thử quyền tắt, cập nhật và loại kênh, tìm không dấu, JAR demo, khởi động lại, hồ sơ thường không khóa. Các thay đổi sau lượt này là giao diện và xử lý trình phát, đóng gói lại bằng Maven. Không có .git ở gốc.
- Kiểm tra thật bằng Edge headless và hồ sơ trình duyệt tạm. Đủ 6 kênh và 300 ID video khác nhau, trang Bản tin ban đầu có 6 thẻ video. Đã thử lọc kênh, tìm tên kênh, lưu, ẩn, hiện lại, đổi video, đóng iframe và ba chế độ ở 320/390/768/1280 px. Hai trong ba video đầu trả trạng thái PLAYING. Một video gặp lỗi 150, đã thấy tự bỏ qua và phát video kế khi bật tùy chọn. Không thay đổi tài khoản Google. Chưa kiểm tra âm thanh. Khi tua sát cuối một video dài gặp lỗi 5 từ player. Không thể đảm bảo mọi video đều cho phép nhúng hoặc luôn tải thành công.
- Giới hạn hiện hành gồm tối đa 50 mục trong lượt tải mới mỗi kênh, tùy chọn xem sau chỉ lưu ID ở trình duyệt. Sau khi hết hạn OAuth cần kết nối lại theo hướng dẫn của chặng hai. Chưa kiểm thử thực tế việc đăng ký hoặc hủy kênh, không thực hiện thay người dùng.

- Bản cuối 8096, SHA-256 70576649BC92C0F87CCEC19756BE2AC84D15F94D9E30A6C6D75812FD905EE866. Thử phát trọn video ngắn 19,641 giây. YouTube lặp video thay vì gửi ENDED. Sau khi thêm kiểm tra thời điểm quay lại đầu, bật Tự phát tiếp đã chuyển sang video khác, bỏ qua lỗi 150 và nhận PLAYING ở video kế. Đóng cửa sổ xóa iframe. HTTP xác nhận 300 video sau khởi động lại.

## Chốt JAR ứng viên nộp 17/12 · 16/12/2026

- Chọn JAR từ bản tích hợp cuối ngày 16/12, đóng gói riêng tại `ban-giao/2026-12-17-70576649bc92/`. SHA-256 `70576649bc92c0f87ccec19756be2ac84d15f94d9e30a6c6d75812fd905ee866`. Kiểm tra ZIP và đối chiếu theo nội dung, 75/75 lớp biên dịch từ source hiện tại và 23/23 tài nguyên khớp JAR.
- Bộ điều phối Python đạt 3/3. Hai lượt chạy lại toàn bộ Java dừng do Windows thiếu bộ nhớ cấp phát ở giai đoạn kiểm thử, kể cả khi gom Maven và test vào một JVM. Kết quả 39/39 ở mục ngày 16/12 là lượt kiểm thử tích hợp trước các chỉnh sửa cuối giao diện/trình phát. Chưa có kết quả CI Windows/Ubuntu từ commit nhóm vì workspace hiện là snapshot không có Git.
- `M4-FIXTURE.jsonl` xác minh hai lượt trên chính JAR ứng viên với H2 tạm, giữ hai ID nội bộ và tăng mốc xác minh. M4 live chờ người giữ khóa API dự án chạy `CHAY_M4_LIVE.cmd` trong gói. Trình kiểm tra xác nhận SHA-256 trước khi nhận khóa ẩn tại terminal và tạo `M4-LIVE.jsonl`.
- M5 để dành cho đợt sau theo yêu cầu. Review và diễn tập trên máy thành viên khác vẫn chờ nhóm xác nhận.
- `DIEN_TAP_CUC_BO.txt` đạt trên đúng JAR ứng viên. Demo đồng bộ RSS hai lượt, lọc và xử lý lỗi lọc, lưu bài, giữ phiên khi khởi động lại và đồng bộ video mẫu hai lượt. Profile thường khởi động với DB riêng, báo thiếu khóa YouTube và giữ M5 ở trạng thái chờ.

### Kiểm thử hoàn tất trong lượt tiếp theo

- Chạy đủ 11 lớp kiểm thử với Maven Wrapper offline trên JDK 21, chia bốn lượt và giới hạn mỗi lượt một JVM. Tổng cộng **39/39 Java**, 0 lỗi và 0 bỏ qua. Biên bản lệnh và kết quả từng lớp ở `ban-giao/2026-12-17-70576649bc92/KIEM_THU_JAVA.txt`. Kết quả này bổ sung cho lượt Maven bị thiếu bộ nhớ ở trên.
- `SNAPSHOT_FILES_SHA256.txt` khớp cả 91 tệp đầu vào với snapshot dùng để kiểm thử. Công cụ đối chiếu khớp JAR và không báo sai lệch mã nguồn. Kết quả tại máy áp dụng cho ứng viên hiện hành; CI chính thức vẫn cần repo và commit nhóm.
- Kiểm tra bộ khởi chạy M4 trong phiên không có khóa: dừng trước khi gọi API, không tạo biên bản live. M4 live và diễn tập độc lập vẫn chờ đầu vào.

### Nghiệm thu M4 live trên JAR đã khóa SHA-256

- Đã mở `CHAY_M4_LIVE.cmd` để người dùng nhập khóa tại máy. Lượt thử đầu dừng trước khi có kết quả đồng bộ. Công cụ cũ chỉ trả “Đồng bộ không báo cập nhật video”, nên chưa xác định được nguyên nhân hoặc ghi nhận M4 đạt.
- Bổ sung đọc thông báo trạng thái trên trang Video và ghi chẩn đoán của công cụ nghiệm thu. Đã mở lại cửa sổ nhập khóa để thử bằng cùng JAR. Bản ghi rỗng của lượt đầu được giữ dưới tên riêng.

### Kết quả M4 live · 16/12/2026

**Đạt** trên JAR ứng viên có SHA-256
`70576649bc92c0f87ccec19756be2ac84d15f94d9e30a6c6d75812fd905ee866`.
Kênh Google for Developers (`UC_x5XG1OV2P6uZZ5FSM9Ttw`). Hai lượt lúc
**10:19:53** và **10:25:12** giờ Việt Nam, mỗi lượt có **50 video**. Tập ID
video và ID nội bộ trên giao diện khớp H2 tạm ở từng lượt. Cả 50 video
chung giữ nguyên ID nội bộ, không có bản ghi trùng và mốc xác minh tăng.
Bằng chứng nằm trong `ban-giao/2026-12-17-70576649bc92/M4-LIVE.jsonl`.
CI trên repo nhóm và diễn tập độc lập vẫn chờ xác nhận.

## Hoàn thiện dự án sau bản nộp

- JAR nộp SHA-256 `70576649bc92c0f87ccec19756be2ac84d15f94d9e30a6c6d75812fd905ee866` chạy lại demo và bốn RSS công khai qua HTTP trên H2 tạm. VnExpress, Thanh Niên, Dân trí và Nhân Dân đều có 20 bài ở trang đầu. Xem `ban-giao/2026-12-17-70576649bc92/RSS-LIVE-16-12.txt`.
- Gói bàn giao bổ sung `source-nop/` với đúng 91 tệp đầu vào đã kiểm checksum. Có thể đối chiếu và dựng mã nộp độc lập với các thay đổi sau bản nộp.
- Mã phát triển đã có trang Sao lưu với ZIP V2 giữ ảnh bìa RSS và hỗ trợ gói V1 của chặng hai. Dùng lại luồng giao dịch và kiểm toàn vẹn, bổ sung điều kiện bài phải có khóa URL gốc để lần đồng bộ sau nhận diện được bài. Khôi phục tạo H2 thử ở `data/restore-previews/`, dữ liệu người dùng nằm ngoài lượt thử. Flyway vẫn ở V6.
- Maven Wrapper offline đạt **42/42 Java** bằng một JVM giới hạn bộ nhớ và giảm cache Spring Test. Bộ điều phối đạt **3/3 Python**. Ca 15.000 bài mất 1.681 ms xuất và 3.441 ms nhập trên fixture. Kiểm thử HTTP xác nhận tải ZIP, từ chối thiếu CSRF, từ chối ZIP hỏng và tạo DB thử. Demo M0–M4 và kiểm profile thường đều đạt trên JAR phát triển SHA-256 `bd3c19a51d9be9e2104bc3b0bc967f464f7aec7c0b97d0ab70f1d37e07ef90ca`.
- Mở DB khôi phục bằng JAR phát triển trên cổng tạm. Bài Đọc sau và phiên 1/4 còn nguyên. Đồng bộ lại RSS fixture giữ đúng bốn ID bài. Biên bản và JAR phát triển ở `ban-giao/phat-trien-sao-luu-bd3c19a51d9b/`.
- Bước phát triển tiếp theo là đưa chọn thư viện cục bộ theo tên vào bản mã chính và kiểm tra cách ly DB cùng cookie phiên. CI nhóm, diễn tập độc lập và điều kiện của các nguồn M5 vẫn cần bằng chứng riêng.

## Thư viện cục bộ theo tên

- `LocalLibrary` chọn DB H2 và thư mục khôi phục theo tên trước khi Flyway chạy. Tên DB, cookie phiên và khóa tùy chọn trình duyệt tách theo thư viện và chế độ. `CHAY_HO_SO.cmd` chạy được từ mã nguồn hoặc cạnh JAR trong gói phát triển. Giữ lược đồ V6.
- Maven Wrapper offline đạt **53/53 Java**, bộ điều phối **3/3 Python**. Demo M0–M4 và profile thường đạt. `automation/verify_libraries.py` chạy hai thư viện cùng lúc với một kho cookie, thử cùng tên ở hai chế độ và mở lại giữ Đọc sau cùng phiên đang đọc. Đã đối chiếu ba đường dẫn H2.
- JAR phát triển ở `ban-giao/phat-trien-thu-vien-fb8ce21bbfcb/`, SHA-256 `fb8ce21bbfcb9ccbd6e978e1340d606631c6fc55c89a4f646ce3aea9b0811cf1`. Đối chiếu lại JAR nộp, 91 tệp mã nộp và bằng chứng hai lượt M4 live đã lưu.
- Edge dùng hồ sơ trình duyệt tạm và cùng địa chỉ loopback. Thư viện học tập lưu cỡ chữ 22 px, thư viện cá nhân vẫn 16 px, rồi mở lại học tập khôi phục 22 px. Trang Sao lưu ở 390 px không tràn ngang. Kết quả nằm trong `KIEM_THU.txt` của gói thư viện.

## Đồng bộ RSS chạy nền

- Đưa đồng bộ nền từ bản chặng hai vào mã chính. Trang Nguồn hiển thị tiến độ từng nguồn, tải lại kết quả khi xong và có nút thử lại nguồn lỗi. Nút Theo dõi tất cả ở Bản tin khởi chạy đồng bộ nền. POST thiếu cờ nền vẫn chờ kết quả và lịch RSS dùng cùng điều phối tại `FeedSync`.
- Kiểm thử với nguồn fixture đang chặn cho thấy trang phản hồi khi RSS chưa trả dữ liệu. Yêu cầu đồng bộ khác bị từ chối trong lúc lượt đang chạy. Nguồn bị bỏ theo dõi trước khi đến lượt được bỏ qua. Feed có toàn mục lỗi không cập nhật mốc thành công. GUID mới tại URL cũ không ghi đè trích đoạn, tác giả hoặc ảnh của bài gốc.
- **54/54 Java và 3/3 Python** đạt. JAR demo đồng bộ nền từ màn hình Bản tin, hiện bốn bài riêng. Profile thường của đúng JAR phát triển đồng bộ thật VnExpress, Thanh Niên, Dân trí và Nhân Dân. Cả bốn nguồn trạng thái OK, có 20 bài ở trang đầu mỗi nguồn, tổng kết 4 nguồn và 0 lỗi. Lượt kiểm dùng H2 tạm.
- Gói `ban-giao/phat-trien-rss-nen-2379b3c48561/` chứa JAR SHA-256 `2379b3c48561741ba93316597192d1892f962fee1e4e98f96e5b947d769fad5b`, launcher và biên bản. Đã đối chiếu 101 tệp đầu vào với bản build tạm và kiểm lại gói nộp 17/12. Bước kế tiếp là đối chiếu truy vấn Bản tin với tối ưu ở chặng hai rồi đo trên cùng fixture trước khi tích hợp.

## Truy vấn Bản tin và Phiên đọc

- Flyway V7 của mã chính thêm cột thời gian sắp xếp và chỉ mục, dùng ngày đăng hoặc ngày nhận đầu. Bản tin đọc ID, tiêu đề, trích đoạn và tên báo để lọc trên trang sâu hoặc khi kết quả thưa, rồi lấy đầy đủ các bài trong trang. Phiên đọc chỉ lấy ứng viên chưa đọc. Giữ so khớp từ khóa tiếng Việt, tìm không dấu và thứ tự theo ngày rồi ID.
- Maven Wrapper offline **55/55 Java**, bộ điều phối **3/3 Python**. Nâng DB V1, V4 và V6 lên V7 đã kiểm, gồm giữ ảnh bìa V6. Sao lưu V2 nhận cả hai lược đồ V6/V7 và tiếp tục nhận gói V1 cũ. Khôi phục thử 15.000 bài đạt.
- Bản phát triển SHA-256 `18f90322cd21cb95964cdfaf6350f861b227a899a00321a8809f9f26ff600139` ở `ban-giao/phat-trien-ban-tin-18f90322cd21/`. Đã đối chiếu 102 tệp đầu vào với bản build tạm và kiểm lại 91 tệp mã cùng SHA JAR nộp.
- Fixture 15.000 bài và 18.000 liên kết qua bốn nguồn. Hai ca so cặp giữ đúng ID và thứ tự. Trung vị trang đầu không lọc từ 54,8 lên 68,7 ms, từ phổ biến từ 48,6 lên 58,6 ms. JAR trước hết thời gian 120 giây ở lần đầu lọc từ hiếm. JAR mới chạy riêng đạt 10/10 ca đúng ID và thứ tự, trung vị từ hiếm 703 ms, trang 501 không lọc 34,6 ms và tìm không dấu 306,6 ms. Biên bản và số mẫu nằm trong `ban-giao/phat-trien-ban-tin-18f90322cd21/DO_HIEU_NANG.md`.
- Smoke HTTP trên JAR phát triển đạt demo M0–M4, giữ bài lưu và phiên đọc sau khởi động lại, profile thường dùng DB riêng và báo thiếu khóa YouTube. Linux/CI chính thức và lượt diễn tập độc lập của nhóm vẫn chờ xác nhận.

## Tìm lại bài RSS đã tải

- Đưa luồng tìm bài cũ từ chặng hai vào mã chính qua GET `/archive`. Tìm không dấu theo tiêu đề hoặc trích đoạn trong bài khả dụng đã tải, kể cả nguồn đã bỏ theo dõi và bài nằm ngoài bộ lọc Bản tin. Kết quả giữ nguồn gốc, thứ tự bài và trạng thái đọc/lưu theo thư viện. POST trạng thái trả về đúng cụm tìm và trang. Giữ lược đồ V7.
- **56/56 Java và 3/3 Python** đạt. Kiểm thử bao gồm 22 kết quả trên hai trang sau khi loại một bài hết khả dụng, tìm có dấu và không dấu, truy vấn quá dài, và giữ URL khi đánh dấu. Demo M0–M4 và khởi động profile thường đạt. Edge headless thao tác bàn phím tìm bài từ nguồn đã bỏ theo dõi, lưu bài và trở lại truy vấn. Trang không tràn ở 320, 390 và 1280 px.
- Gói mở rộng `ban-giao/phat-trien-kho-bai-8e9aae823a51/` có JAR, hai launcher, biên bản và mã nguồn Maven cùng hướng dẫn cho nhóm. Đối chiếu 103 tệp build/CI khớp manifest. SHA-256 JAR `8e9aae823a516886534d7fb7408b49f5a36172e2dd8e239c25d2c4b90d410daf`. Gói nộp 17/12 và 91 tệp nguồn tương ứng đã đối chiếu lại.

## Phân trang thư viện Video

- Tiếp tục phần Video sau khi Codex dừng. Thư viện kênh thêm thủ công hiển thị 24 video mỗi trang, chỉ đếm video khả dụng. Xếp theo ngày đăng hoặc ngày nhận đầu, rồi theo ID. Đọc trang không xóa bản ghi hết hạn. Không thay đổi cấu trúc H2.
- Tách rõ **Dành cho bạn** (dựa trên đăng ký YouTube) và thư viện kênh thêm thủ công. Khi chuyển trang, tiêu điểm quay về tiêu đề thư viện để người dùng bàn phím không phải đi qua phần gợi ý lần nữa.
- **57/57 Java và 8/8 Python** đạt ngoại tuyến. Fixture HTTP/H2 duyệt đủ 121 video qua sáu trang, kiểm tra các trang không trùng, tổng và thứ tự ở ranh giới, ID giữ nguyên khi cập nhật, 403 khi thiếu CSRF, và đúng số lượng sau khi gỡ kênh. Kiểm thử công cụ M4 gồm cả JAR một trang và lô nhiều trang mô phỏng. Smoke JAR trên demo M0–M4 và profile thường dùng DB riêng đạt.
- Bản phát triển riêng: `ban-giao/phat-trien-video-27ec0f142f0b/`. Không ghi đè JAR nộp 17/12 hoặc dữ liệu của người dùng. Không chạy lại YouTube live, OAuth cá nhân hay CI từ thay đổi này. Lao Động, Reddit và X vẫn hoãn.

## Năm cải tiến cho bản phát triển bàn giao nhóm

1. **Đăng ký YouTube:** Danh sách trả về phải có tổng hợp lệ và khớp số kênh thu được trước khi loại kênh cũ. Ca mô phỏng A+B → B+C kiểm tra cả bỏ và thêm khi tổng không đổi. Trình nghiệm thu offline không thừa hưởng OAuth hoặc khóa API cá nhân; kiểm thật là bước riêng trong phiếu YouTube.
2. **Dọn video:** Tác vụ hết hạn đợi lượt đồng bộ thủ công kết thúc. Ca H2 giữ ID, trạng thái đã lưu và tiêu đề mới của video vừa làm mới, đồng thời dọn video hết hạn không liên quan.
3. **Khôi phục sao lưu:** Bản xem trước báo nguồn RSS không còn trong danh mục máy nhận. Không đổi URL và không mất bài, nguồn hoặc trạng thái Đọc sau; không tự ghi đè thư viện đang mở.
4. **Đọc sau:** Bỏ lưu mục cuối trên một trang sẽ đưa người đọc về trang còn kết quả thay vì báo nhầm danh sách rỗng. Kiểm thử HTTP có CSRF, trang quá giới hạn và giữ bài gốc.
5. **Bàn giao nhóm:** ZIP ghim đúng JAR, kèm mã nguồn, hướng dẫn máy mới, phiếu kiểm và SHA-256. Kiểm danh mục tệp, loại dữ liệu thật/cấu hình cá nhân, so các lớp và tài nguyên trong JAR với stage. CI được cấu hình chạy thêm các ca đóng gói.

Maven Wrapper trên Windows/JDK 21 đạt **62/62 Java**, không có ca bị bỏ qua. Hai bộ Python lần lượt **10/10** (công cụ điều phối/nghiệm thu) và **10/10** (đóng gói). Xem bằng chứng của chính ZIP với JAR 1885b09a5d5a ở ban-giao/ban-nhom-1885b09a5d5a/. Bản nộp 17/12, JAR cá nhân và dữ liệu hiện có không đổi. Chưa chạy CI chính thức, chưa có máy thành viên khác diễn tập và chưa thử OAuth live cho bản này. Không chạy Maven clean ở thư mục làm việc cũ nếu DB cá nhân nằm dưới target.

## Dọn tệp phát sinh · 16/12/2026

- Năm bản phát triển trung gian và phần tài liệu của thư mục staging cũ được chuyển sang _Luu-tru-Goc-Tin-2026-12-16 cạnh dự án trong Downloads. Xem DANH_SACH.txt ở đó để tra đường dẫn các báo cáo cũ. Các mốc trong nhật ký phía trên vẫn được giữ làm lịch sử.
- Xóa một JAR trung gian đã đối chiếu trùng SHA-256 với bản còn giữ trong ban-giao, cùng đầu ra biên dịch/cache có thể tạo lại. Không xóa cả target. Hai launcher cá nhân dùng hai JAR riêng trong target/GocTin-Doc-Xem và dữ liệu nằm bên cạnh; giữ nguyên.
- Giữ ZIP bàn giao nhóm mới, hai gói nộp, một bản phát triển liền trước, bản học nhóm cũ và các JAR đối chứng benchmark còn được tài liệu tham chiếu.

## Bố cục trình bày và nội bộ · 16/12/2026

- Phần giảng viên xem giữ nguyên ở README, src/main, các tài liệu nghiệp vụ, thiết kế, hướng dẫn demo, kịch bản bảo vệ và ban-giao của bản nộp. Không đổi nội dung JAR hoặc các gói đã phát hành.
- Chuyển test, công cụ, quy trình nội bộ, biên bản kiểm thử và ZIP nhóm vào Others. Xem Others/README.md để biết đường dẫn mới; các mục bàn giao cũ phía trên ghi vị trí vào thời điểm phát hành.
- POM nhận test Java và tài nguyên tại Others/tests, không cho Maven báo đạt nếu không tìm thấy test. CI và công cụ xác minh đã cập nhật đường dẫn; dữ liệu thật được giữ nguyên.

## 19/12/2026 · Hợp nhất A–G · Codex

- A–B. Dựng đối chứng 3473257623ca từ gốc sạch. LocalLibrary, ReaderViewAttributes, CHAY_HO_SO.cmd, công cụ OAuth trong Others/cong-cu và thư mục Góc Tin dùng JAR affce532e367. Ba chế độ, hồ sơ mới riêng, H2 cũ giữ nguyên.
- C–E. ReaderFeed, ReaderRules, ReadingSessions, SessionController và mẫu keywords dùng chung. Phiên 1–20 bài, xem trước, nguồn riêng. Reader.js trả tiêu điểm, Discovery phân biệt kênh đang chờ. Giữ luồng RSS nền và kiểm tra lại bốn báo thật.
- F–G. Sao lưu thêm số bài và lệnh mở thử. Giữ Flyway V7. Đo 15.000 bài trên cả hai JAR, chạy lại từ hiếm theo thứ tự đảo. Dọn bốn JAR thử và ZIP trùng, 311.153.263 byte. Không đổi bản nộp. Lối cá nhân cũ vẫn còn.
- Đã chạy Maven Wrapper test trọng điểm, verify.py --offline, mvnw.cmd -o test, hai bộ unittest, verify_libraries.py, kiem_tra_youtube.py --demo-check, check_release_rss.py, check_release_restart.py và Edge. Tổng cuối 67 Java, 10 + 14 Python. [Biên bản 20 ca và số đo](Others/kiem-thu/hop-nhat/NGHIEM_THU.md). Chờ kiểm tra YouTube thật có phép, âm thanh, CI và máy khác trước khi thay lối cá nhân. Không cập nhật thẻ manual.

### Xác nhận YouTube cá nhân và chuyển lối mở · 19/12/2026

Sau khi được phép thử, đã dùng kết nối chỉ đọc hiện có trên H2 tạm, kiểm tra affce532e367 qua Edge và kiểm tra lại bằng MO_YOUTUBE_DA_KET_NOI.cmd. Hai lượt đều tải đủ 7/7 kênh, 350 video. Xem sau, Ẩn, chuyển video và đóng iframe hoạt động. Một trong hai video báo PLAYING. Đã dùng đường dẫn JAR tương đối để hỗ trợ thư mục có dấu. MO_GOC_TIN_CA_NHAN.cmd ở gốc nay gọi bản mới, MO_GOC_TIN_CA_NHAN_CU.cmd để quay lui. Không sao chép thông tin kết nối. Thiếu YOUTUBE_API_KEY hợp lệ để thử M4 nhập kênh thủ công. Chưa kiểm âm thanh, thay đổi đăng ký thật, máy khác hoặc CI từ xa.

Lối mở đã tự chọn JDK 21 khi JAVA_HOME của máy là Java 17. Demo trả HTTP 200, ba lối khác từ chối đúng cổng bận. Xem [lượt chạy cuối](Others/kiem-thu/hop-nhat/java-default.txt).

## 20/12/2026 · Hợp nhất hai bản Góc Tin

- Hợp nhất ứng dụng dưới `vn.goctin` trên lịch sử DoAnJava. Giữ tìm bài cũ, phiên đọc 1–20 bài có xem trước, hồ sơ tách biệt, sao lưu và thống kê kênh. Bổ sung Thiết lập trên Bản tin, chủ đề gợi ý, giao diện sáng/tối/giấy ấm/hệ thống, Lịch sử, hướng dẫn, nhập khóa API và OAuth trong Video, RSS tiếng Anh, dịch và nghe. V8 thêm phạm vi bộ lọc, V9 thêm ngôn ngữ. Bảy migration đầu trùng nhau.
- Lối CMD dùng chung `CHAY_HO_SO.cmd`. `OpenHome` mở Bản tin khi ứng dụng sẵn sàng. `chay-goc-tin.cmd` giữ đường dẫn H2 portable cũ, `MO_GOC_TIN_CA_NHAN.cmd` giữ hồ sơ youtube-ca-nhan. Dùng JDK 21 đã cài trước vì runtime trong thư mục có dấu có thể lỗi nạp DLL.
- Maven Wrapper trọng điểm đạt 19 ca. `python Others/automation/verify.py --offline` đạt 116 Java và kiểm tra JAR, khởi động lại, hồ sơ mẫu và thường. Đạt 28 ca JavaScript và 10 + 14 ca Python. Đã kiểm tra V7 → V9 với H2 tạm. Edge thử 10 màn hình, 3 bố cục ở 320, 390, 768 và 1280 px, cỡ chữ 22 px, chuyển giao diện tối, mở lại Thiết lập, lưu và xóa khóa giả, phiên đọc và khởi động lại. `verify_libraries.py` xác nhận tách kho dữ liệu, cookie và tùy chọn trình duyệt.
- Không dùng khóa thật trong kiểm thử, không nhập dữ liệu thật vào H2 thử. Chưa xác minh lại kết nối YouTube, dịch trực tuyến, âm thanh, trình duyệt mặc định tự bật và máy khác. Kiểm tra tích hợp thật riêng với tài khoản được phép. Không đưa tệp kết nối, database, runtime hoặc JAR lên GitHub.
