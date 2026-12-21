# Góc Tin · Bản sửa nhận diện chủ ngày 20/12/2026

**Chưa nghiệm thu đủ dịch vụ thật.** Đây là bản đang đặt tại `target/goc-tin-0.1.0-SNAPSHOT.jar`, SHA-256 `ea5031cca2f4f95c4ea866e49795543662f498cf63b1eeeb1db954ba003b2b20`. Checkout main 37b7abd3f6371c43f501cf9b214f4a162840f47b và các thay đổi chưa commit. [Mã băm đầu vào](inputs.sha256) và [kết quả dựng](verify.txt). Giữ JAR 24d73427 trong vùng thử. [Biên bản mốc 1–6 và hướng dẫn](../NGHIEM_THU.md) ghi riêng các phép đo và lần chạy trước sửa.

## Lỗi tìm thấy khi chuyển từ mô phỏng sang Google thật

Trên 24d73427, kết nối OAuth còn đọc được 7 đăng ký nhưng channels.list(mine=true) trả HTTP 200 với tổng 0 và không có trường items. Góc Tin chặn hiển thị vì chưa biết chủ. Bản thử 6ccad438 chỉ nhận mảng rỗng nên vẫn chặn. Kiểm tra phản hồi thật đã xác định cả 7 bản ghi đăng ký có cùng một mã người đăng ký hợp lệ.

Bản này chỉ dùng nhánh thay thế khi tổng bằng 0, không có trang kế tiếp và items thiếu hoặc rỗng. [YouTubeOAuth.owner](../../../../src/main/java/vn/goctin/video/youtube/YouTubeOAuth.java) đối chiếu trường snippet.channelId do Google cung cấp trên **tất cả** các trang đăng ký của chủ kết nối. [Tài liệu Google](https://developers.google.com/youtube/data/reference/rest/v3/subscriptions) phân biệt trường này với snippet.resourceId.channelId của kênh được theo dõi. Thiếu, không nhất quán, trùng kênh, sai tổng hoặc không đủ trang đều không cấp quyền ghi. Việc xác minh dự phòng cần thêm một lượt duyệt danh sách. Không suy đoán chủ từ tên hay tập kênh.

## Nguồn và quyền

- **[Google chỉ đọc](oauth.txt)**. Chủ dự án đã cho phép dùng kết nối Windows hiện có. Chạy `python Others/automation/check_private_video.py <thư-mục-cây-dựng> thu-nghiem --existing-readonly`, bằng Edge và H2 tạm. Đã xử lý 7/7 kênh, 350 mã video khác nhau, thử Xem sau → Ẩn → Hiện lại. Một video báo PLAYING. Đã thử chuyển video, kiểm tra liên kết gốc, mặc định không tự phát tiếp và đóng hộp. Chưa nghe xác nhận âm thanh. Không chỉnh đăng ký hoặc ghi nhật ký danh tính.
- **[M4 công khai chưa đạt](m4.txt).** `python Others/cong-cu/kiem_tra_youtube.py target/goc-tin-0.1.0-SNAPSHOT.jar --stored-key` với kênh UC_x5XG1OV2P6uZZ5FSM9Ttw. Google từ chối lần đầu. Phép kiểm channels.list riêng cùng khóa trả HTTP 400, API_KEY_INVALID. Bản mới vẫn báo bị từ chối. Không có cặp ID thật để so. Cần khóa hoạt động do chủ dự án cấp trên máy, sau đó chạy lại lệnh để đồng bộ hai lần cách nhau 5 phút. Tùy chọn này tắt OAuth và không nhận khóa từ môi trường. Có thể dùng YOUTUBE_API_KEY đã cấp thay thế bằng cách bỏ --stored-key. Không dán khóa vào chat hay lưu trong repo.
- **[RSS thật](rss.txt)**. Hai lượt mỗi nguồn giữ mã nội bộ của mọi bài chung. Bài mẫu VnExpress 22 đoạn, Thanh Niên 14, Dân trí 31 và Nhân Dân 24. Mỗi nguồn có đúng đường dẫn gốc. Ba nguồn Anh dùng trích đoạn.
- **Dịch và nghe**. Chưa có dịch vụ dịch được cấu hình và được phép sử dụng. Không mua credit. Web Speech báo đang đọc không chứng minh có âm thanh ở loa. Không ghi âm toàn máy. Không dùng kết quả phát qua OAuth để thay M4.

## Kiểm thử trên đúng mã

- [126 ca Java](cases.txt) trong 34 lớp, 0 lỗi, 0 bỏ qua. Giữ đủ 125 ca của lần trước, bổ sung kiểm tra mã người đăng ký nhất quán. Kiểm 182/182 tệp lớp và tài nguyên trong JAR khớp byte. [26 Python, 28 JS và hai lượt YouTube mẫu](tests.txt). Dựng sạch bằng Maven Wrapper qua `python Others/automation/verify.py --offline`, bật GOCTIN_TEST_BROWSERS và chỉ định CHROME_TEST_EXE cho thử chéo Edge/Chrome.

- [Lượt 1 Edge](edge.txt) và [lượt 2 Chrome for Testing](chrome.txt) qua CHAY_DEMO, CHAY_THUONG và MO_GOC_TIN_CA_NHAN tại checkout. Mỗi lượt gồm 66 lần duyệt trang ở 320, 390, 768 và 1280 px với JS bật và tắt. Chrome đảo thứ tự và thử thêm tìm → lưu → Đọc sau → bỏ lưu. Kiểm bằng check_goal_windows.py và tùy chọn --second. Các CMD trỏ cùng SHA-256. [Thử hồ sơ Windows](windows.txt) gồm portable, cổng bận, khóa giả, tối, cỡ chữ 22 px và mở lại demo.
- [Hai thẻ và mở lại](tabs.txt) xác nhận giữ 1/4, không tự đánh dấu đọc và mở được hộp đọc ở 2×. [Kiểm H2 riêng](libraries.txt) qua bốn thư viện, hồ sơ đồng thời, cookie, từ chối xung đột, CSRF, giữ 2/6 sau khi khởi động lại. [RSS lần hai](rss2.txt) có cùng kết quả với lần đầu. [Hai trình duyệt](public.txt) thử gián đoạn, thiếu giọng, dịch tắt, khôi phục cuộn và liên kết gốc.
- Khi dọn thư mục tạm sau khi thử tin công khai trong Chrome, Windows báo WinError 32 do boot.log còn bị giữ. Công cụ chờ JVM nhả tệp, tối đa 12 giây, rồi báo lỗi nếu vẫn bận. Một tiến trình Chrome khác đọc script đúng lúc ghi nên báo SyntaxError trước khi bắt đầu. Đã so phần thay đổi, kiểm cú pháp và chạy lại cả hai lệnh thành công. Không thay JAR giữa các lượt. Chưa tính là hai lượt nghiệm thu trọn vẹn do các dịch vụ còn thiếu.

## Đo phản hồi cùng dữ liệu

[Đo riêng](bench.json) bằng benchmark_latency.py với 15.000 bài và 3 mẫu trong lúc các thử nghiệm khác cùng chạy ghi nhận 580,8 ms ở trang hai lọc hiếm. [Đối chiếu cặp](paired.json) dùng compare_feed.py --before <đối-chứng> --after <ứng-viên> --output <tệp-mới>, một nguồn, hai H2 sao từ cùng bộ 15.000 bài. Kiểm tra ID, bỏ ba mẫu làm nóng, luân phiên thứ tự hai JAR khi tải trang và giữ 20 mẫu. Không tái hiện mức chậm trên. Các giá trị là trung vị theo ms, không đo thời gian sử dụng thực tế.

| Phép đo | Đối chứng 2366d775 | Ứng viên ea5031cc |
| --- | ---: | ---: |
| no_filter | 94.10 | 98.85 |
| common | 63.00 | 62.20 |
| rare | 167.15 | 157.55 |
| rare_second | 218.10 | 195.65 |
| session | 157.75 | 161.55 |

## Còn chờ

Chưa thể chốt M4 đến khi có khóa hoạt động và hai lần đồng bộ thành công trên cùng kênh. Còn thiếu dịch thật, âm thanh được nghe xác nhận, kiểm tra trình duyệt mặc định tự bật và bằng chứng bên ngoài máy này gồm CI, rà soát chéo, diễn tập máy khác. Không thay công nhận của người đánh giá bằng hai lượt chạy tại máy.

## Đối chiếu hồ sơ Windows ngày 20/12/2026

[Nhật ký hai lối mở](live-profiles.txt)

- Chạy python Others/automation/check_subscription_profiles.py --existing-readonly qua CHAY_THUONG.cmd và MO_GOC_TIN_CA_NHAN.cmd với OAuth chỉ đọc được phép. Hồ sơ thường trả 7 kênh, 350 video. Edge lưu một video, Chrome tắt JavaScript thấy trong Xem sau rồi ẩn, Edge tải lại thấy trong Đã ẩn và vẫn có nút bỏ lưu. Hồ sơ cá nhân trả cùng tập kênh, có video đó với nút lưu, Xem sau và Đã ẩn đều trống. Đếm được hai tệp H2 riêng trong thư mục tạm. Không thay đổi đăng ký.
- check_goal_windows.py chỉ cho phép dùng kết nối đã lưu khi bật tùy chọn riêng cho hai CMD này. Bỏ --existing-readonly thì công cụ từ chối trước khi đọc kết nối. 11 ca unittest của Others/automation đạt, git diff --check đạt. Đây là kiểm tra OAuth, chưa chứng minh M4 bằng khóa API.

## 20/12/2026 · Kiểm tra lại lỗi khóa và Windows

[Nhật ký kiểm tra bổ sung](recheck.txt) · [Mã băm các tệp kiểm thử](recheck.sha256). Không đổi JAR 7c. So 165 dòng trong inputs.sha256, chỉ YouTubeConnectionFlowTest.java thay đổi. Giữ nguyên bản ghi lúc dựng.

**Windows CI.** [Run 50518542408](https://github.com/hn69969669/DoAnJava/actions/runs/50518542408) theo push của 37b7abd3f6371c43f501cf9b214f4a162840f47b. Ubuntu đạt. [Job Windows 155878464690](https://github.com/hn69969669/DoAnJava/actions/runs/50518542408/job/155878464690) chạy 116 ca, một lỗi IOException tại WindowsOAuthVaultTest dòng 21 → save → dpapi dòng 94 sau 8,035 giây. Thời gian sát hạn 8 giây, chưa đủ phân biệt khởi động PowerShell chậm với lỗi DPAPI. Đây là CI của HEAD, không bao gồm thay đổi chưa commit.

- Chạy .\\mvnw.cmd -o "-Dtest=WindowsOAuthVaultTest,YouTubeApiKeyFlowTest,YouTubeClientTest,ArticleTranslationHttpTest,ArticleTranslationsTest" test trên Windows JDK 21. Đạt 17/17. Lặp .\\mvnw.cmd -o -Dtest=WindowsOAuthVaultTest test hai lần. Cả ba lượt dùng dữ liệu tổng hợp trong thư mục tạm, kiểm tra mã hóa, mở lại, xóa bản mới và đọc bản cũ. Không tái hiện lỗi. Giữ nguyên CurrentUser, giới hạn, cách xử lý lỗi và timeout.
- Chạy .\\mvnw.cmd -o -Dtest=YouTubeConnectionFlowTest test đạt. Ca mở rộng gọi POST /videos/sync có CSRF khi đã kết nối hai kênh giả lập. Transport giả trả 400 API_KEY_INVALID. Trang Video báo kiểm tra khóa, vẫn hiện cả hai video, API khám phá còn hai kênh, danh mục RSS vẫn mở. Ca này không kết nối Google thật.
- Chạy python Others/automation/check_public_isolation.py --existing-readonly qua CHAY_THUONG.cmd trên H2 tạm, Edge tắt JavaScript. Tệp thử chứa ký tự sai định dạng, ứng dụng vô hiệu hóa ô kênh công khai và từ chối đồng bộ trước khi gọi mạng. Đồng bộ thật VnExpress thành công, 20 thẻ ở trang đầu. Google chỉ đọc trả cùng tập 7 kênh và 350 video mỗi lần, có video chung trước và sau. Không phát video, không gửi khóa đã bị từ chối. Luồng đăng ký không cần Channel ID. Không có bằng chứng phải sửa mã ứng dụng. Chưa thử đồng thời lỗi 400 thật và OAuth thật trong cùng tiến trình.
- Chạy python Others/automation/check_local_translation.py --stub qua CHAY_THUONG.cmd. Đã mở Song ngữ trên Edge với RSS NASA thật, kiểm tra yêu cầu en → vi và hai trường hiển thị từ stub nội bộ. Không tính là dịch thật. Không tìm thấy cấu hình dịch trong biến môi trường, LibreTranslate hoặc Argos trong Python hiện hành, lệnh hay dịch vụ Windows tương ứng hoặc cổng 5000 đang nghe. Không loại trừ môi trường khác. Khi đã xác nhận có LibreTranslate nội bộ ngoại tuyến miễn phí được phép, dùng python Others/automation/check_local_translation.py --approved-local-port 5000 với đúng cổng của dịch vụ. Chỉ gửi tiêu đề và tóm tắt NASA công khai tới 127.0.0.1, không dùng OAuth hay khóa. Kiểm tra chất lượng tiếng Việt riêng.
- 11 ca Others/automation và 15 ca Others/tests/python đạt. Thiếu cờ cấp phép đọc và cổng 0 đều bị chặn. git diff --check đạt. Chưa nghiệm thu M4, dịch thật, âm thanh video, giọng đọc, trình duyệt mặc định tự bật, CI của bản hiện tại, rà soát chéo và máy thứ hai.
