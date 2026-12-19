# Thiết kế đề xuất · Sao lưu và khôi phục Góc Tin

Người dùng một hồ sơ local cần chuyển máy hoặc lấy lại dữ liệu đọc sau sự cố. Phiên bản đầu tiên đề xuất tạo bản sao theo định dạng có phiên bản và khôi phục thử vào một DB H2 mới. Người dùng có thể đối chiếu dữ liệu trước khi quyết định chuyển sang DB đó.

## Dữ liệu cần bảo toàn

| Nhóm | Nội dung và quy tắc |
| --- | --- |
| Nguồn | Khóa catalog và nguồn RSS đang theo dõi. Giữ quan hệ bài và nguồn, các khóa URL chống trùng và ngày có bài. Sau khi khôi phục, một lần đồng bộ lại vẫn nhận ra bài đã có. |
| Bản tin và Bộ lọc | Bài RSS, tiêu đề và trích đoạn sẵn có, liên kết gốc, thời gian và trạng thái khả dụng. Giữ chính xác các cụm từ, nhóm quy tắc giữ và loại, cùng hành vi ưu tiên loại trừ của ứng dụng. |
| Dữ liệu người đọc | Giữ thời điểm đã đọc và lưu đọc sau độc lập. Bài được lưu từ nguồn đã bỏ theo dõi vẫn xuất hiện nếu còn khả dụng. |
| Phiên đọc | Giữ một phiên đang mở, danh sách mục đã chốt, vị trí, hành động và tiến độ. Giữ các phiên đã kết thúc nếu chúng nằm trong bản sao để đối chiếu lịch sử. |
| Video | Đề xuất lưu Channel ID do người dùng chọn. Dữ liệu video và mốc xác minh cần được lấy lại theo luồng M4. Khóa API thuộc môi trường tiến trình. |

Dữ liệu xuất lấy từ `source_target`, `subscription`, `content_item`, `item_source`, `rss_article_url`, `filter_rule`, `user_item_state`, `reading_session` và `reading_session_item`. Chỉ tham chiếu các bản ghi có trong gói. Nếu giữ kênh, ánh xạ riêng sang danh sách Channel ID, bỏ trạng thái thử, quota và nội dung video. Bản ứng dụng hiện có đặt dữ liệu thường và demo trong hai DB tách biệt.

## Luồng đề xuất

Ví dụ, người dùng đã lưu một bài từ nguồn vừa bỏ theo dõi và đang ở bước 2/5 của phiên đọc. Sau khi nhập bản sao vào DB mới, **Đọc sau** vẫn có bài đó, nguồn vẫn ở trạng thái bỏ theo dõi và **Phiên đọc** tiếp tục từ đúng vị trí.

1. **Xuất dữ liệu có phiên bản.** Đề xuất gói gồm `manifest.json` và tệp dữ liệu có SHA-256. Manifest có phiên bản định dạng, phiên bản ứng dụng, phiên bản lược đồ, profile thường hoặc demo, thời gian tạo và số lượng từng nhóm dữ liệu. Đọc nhất quán trong một giao dịch để thay đổi giữa lúc xuất không làm thiếu bài hoặc lệch tham chiếu. Ghi file tạm trước rồi công bố gói khi đủ dữ liệu và checksum.
2. **Kiểm tra trước khi nhập.** Kiểm checksum và phiên bản, kiểm tra giá trị bắt buộc, ID trùng và tham chiếu giữa bài, nguồn, dữ liệu đọc và phiên. Bản demo chỉ được nhập vào môi trường demo. Dùng thư mục đích mới có tên rõ ràng và chỉ ghi bên trong thư mục đó.
3. **Nhập vào H2 mới.** Flyway khởi tạo lược đồ của phiên bản đang chạy. Nhập cả gói trong một giao dịch. Ánh xạ khóa ổn định sang ID nội bộ của DB đích trước khi nối trạng thái đọc và các mục phiên. Để DB mới ở trạng thái dùng thử tới khi người dùng xác nhận các màn hình chính.
4. **Chuyển sang DB đã xác minh.** Dừng ứng dụng trước khi đổi đường dẫn DB. Lưu lại vị trí DB cũ để người dùng có thể mở lại. Tiếp tục nhận tin từ nguồn theo dõi và đồng bộ video theo hành vi M4 khi đã có khóa.

**Phương án nhỏ để kiểm tra sớm.** Có thể tạo một DB tạm bằng fixture, dừng ứng dụng, sao chép file H2 sang một vị trí tạm khác rồi mở bản sao bằng cùng JAR. Bài thử này đo khả năng chuyển dữ liệu giữa thư mục và thời gian khôi phục. Định dạng có phiên bản ở trên phù hợp hơn cho việc di chuyển qua các phiên bản và cho phép chọn phạm vi dữ liệu video rõ ràng.

Ngày 12/12/2026 đã thử phương án nhỏ trên H2 fixture. Bản sao mở bằng cùng JAR ứng viên và giữ hai nguồn đang theo dõi, bài đã lưu, bộ lọc và đúng phiên đang mở ở 1/4. SHA-256 của DB nguồn giữ nguyên sau khi mở bản sao. Khởi động và kiểm tra mất 15 giây trên máy thử. Kết quả áp dụng cho bản sao H2 cùng phiên bản với fixture. Luồng định dạng xuất và nhập có phiên bản vẫn ở bước thiết kế.

## Nghiệm thu trước khi đưa vào sử dụng

| Tình huống | Kết quả cần quan sát |
| --- | --- |
| Khôi phục dữ liệu fixture với bài có ở hai nguồn | Có cùng tập bài và quan hệ nguồn. Đồng bộ lại bằng stub và đối chiếu ổn định khóa bài. |
| Có từ khóa tiếng Việt, bài đã đọc và bài lưu từ nguồn đã bỏ theo dõi | Quy tắc chạy như trước. Trạng thái đọc và lưu giữ riêng. Trang Đọc sau hiển thị đúng tập bài. |
| Người dùng rời ứng dụng khi phiên đang mở | Phiên giữ thứ tự, số mục đã xử lý và mục tiếp theo. Tạo phiên mới khi phiên cũ còn mở vẫn chuyển về phiên cũ. |
| Gói bị sửa, sai phiên bản, lặp khóa hoặc thiếu bài tham chiếu | Báo lỗi cụ thể trước khi chuyển dùng DB. DB nguồn và đường dẫn DB người dùng vẫn ở trạng thái ban đầu. |
| Dừng giữa chừng hoặc chạy nhập lại | Gói xuất lỗi cần dấu hiệu chưa hoàn tất. Lượt nhập lại dùng DB đích mới hoặc từ chối đích đã tồn tại. |
| Gói có kênh YouTube hoặc lấy từ profile demo | Channel ID có thể lấy lại theo lựa chọn. Kiểm tra gói vắng khóa và metadata video. Profile đích phù hợp với profile nguồn. |

Trước khi giao việc triển khai, nhóm cần xác nhận chọn lưu Channel ID, chính sách hỗ trợ các phiên bản gói và cách người dùng bắt đầu thao tác. Đo kích thước gói, thời gian xuất và thời gian khôi phục trên DB fixture lớn hơn để chọn ngưỡng nghiệm thu hiệu năng.

## Bản tích hợp sao lưu

Mã chính xuất ZIP V2. Gói V2 giữ cả ảnh bìa RSS và nhận các gói V1 của bản
phát triển dùng lược đồ V5, V6 hoặc V7. Ảnh bìa để trống khi khôi phục gói
V1. Cả hai định dạng cần cùng profile, checksum và quan hệ dữ liệu hợp lệ.

Ứng dụng tạo lược đồ V7 mới trong `~/GocTin/v2/<mode>/library-<name>/restore-previews/` và nhận gói V2
từ lược đồ V6 hoặc V7. Cột thời gian sắp Bản tin được DB tính sau khi nhập.
Ứng dụng nhập trong
giao dịch và đặt dấu `READY` sau khi thành công. Trang Sao lưu cung cấp
tham số mở DB thử, tắt lịch RSS và đồng bộ YouTube cá nhân trong lần mở
kiểm tra. Dữ liệu video và quyền Google thuộc cấu hình chạy hiện hành.
