# Kế hoạch xây dựng và nghiệm thu

Sau bản nộp, xem [biên bản gói chạy 20/12](ban-giao/NGHIEM_THU_20261220.md) và [biên bản bản 7c](../Others/kiem-thu/goal/7c/NGHIEM_THU.md) (nhật ký hợp nhất cũ trong `Others/kiem-thu/hop-nhat/` chỉ lưu cục bộ).

Một mốc chỉ chuyển sang hoàn thành khi có lệnh chạy, hành vi quan sát được và mục cập nhật trong `TIEN_DO.md`. Chọn thời lượng theo hạn nộp thực tế. M1–M3 là ba lượt giao việc cho AI có thể kiểm tra độc lập. Ưu tiên M1, M2 và phiên đọc của M3 nếu lịch ngắn.

Hạn bản nộp là 17/12/2026. Kế hoạch chốt nội bộ ngày 16/12/2026 yêu cầu cả demo offline M1–M3 và nghiệm thu YouTube live M4. Dùng [hồ sơ bàn giao](BAN_GIAO_2026-12-17.md) để xác định phiên bản, phân công và ghi bằng chứng.

| Mốc | Đầu việc giao cho AI | Điều kiện nghiệm thu |
|---|---|---|
| M0 · Khởi động | Xác nhận JDK/Maven, resolve POM, chạy app local. | Build thành công và mở được trang chào. |
| M1 · RSS và bản tin | Catalog, theo dõi nguồn, migration, một bộ đọc RSS, nhập và chuẩn hóa, trạng thái lỗi, danh sách bài, profile demo tách DB. | Hai fixture cho ra 4 nội dung và 5 quan hệ bài–nguồn sau khi theo dõi và cập nhật cả hai nguồn. Bài trùng chỉ hiện một lần. Lặp lại đồng bộ giữ nguyên số bản ghi. Nguồn lỗi không làm mất bài cũ hoặc chặn nguồn còn lại. |
| M2 · Lọc và đọc sau | Lưu quy tắc, xem trước và giải thích, đánh dấu đã đọc, lưu/bỏ lưu, truy vấn Đọc sau. | Khớp Java theo ranh giới từ, loại theo từ khóa, giải thích đúng. Lưu và đã đọc độc lập, còn hiệu lực sau reload và restart. |
| M3 · Phiên đọc và demo | Phiên hữu hạn, tiến độ, cập nhật có lịch trong profile live, hướng dẫn demo với dữ liệu cô lập. | Phiên giữ nguyên thứ tự khi có bài mới, chỉ có một phiên mở mỗi hồ sơ, hết mục thì hoàn thành. Có thể trình diễn không mạng sau khi đã tải dependencies. |
| M4 · YouTube | Định danh kênh, uploads playlist, metadata video, map vào ContentItem, refresh hoặc gỡ dữ liệu theo chính sách, thẻ video. | Đồng bộ một kênh công khai hai lượt trên JAR bàn giao, đối chiếu thẻ với DB tạm. Giữ ID nội bộ của video có trong cả hai lượt và không tạo bản ghi trùng. Thiếu khóa báo rõ trạng thái. |
| M5 · Nguồn có điều kiện | Xác minh Lao Động. Thêm Reddit sau khi được cấp quyền, X khi có ngân sách. | Từng connector có bằng chứng gọi live, nhận diện ID, phản hồi lỗi và quy trình xử lý dữ liệu không còn khả dụng. |

## Chặng phát triển sau bản nộp

Tích hợp sao lưu và khôi phục vào bản mã chính để chuyển thư viện đọc giữa các máy. Nghiệm thu tải ZIP, nhập gói V1 và V2 vào H2 thử cùng profile, giữ ảnh bìa của gói V2, nguồn, bộ lọc, Đọc sau và tiến độ phiên đọc. Kiểm tra tệp hỏng, form thiếu CSRF và thư viện fixture 15.000 bài. Bản mã cùng JAR đã dùng để nộp nằm trong gói bàn giao 17/12.

Đưa thư viện cục bộ theo tên vào bản mã chính. Nghiệm thu hai tên chạy song song, cùng tên ở hai chế độ, cookie và tùy chọn trình duyệt tách riêng, dữ liệu đọc còn nguyên khi mở lại.

Chuyển thao tác đồng bộ RSS trên giao diện sang chạy nền. Nghiệm thu phản hồi trang khi một nguồn đang chờ, tiến độ theo nguồn, chặn lượt trùng giữa thao tác tay và lịch, và bỏ qua nguồn bị bỏ theo dõi trong hàng đợi. Kiểm tra toàn bộ mục không hợp lệ và GUID xung đột giữ dữ liệu bài cùng thời điểm đồng bộ thành công trước.

Đo truy vấn Bản tin trước và sau khi thêm chỉ mục thứ tự và rút gọn dữ liệu đọc để lọc. Dùng bản sao cùng fixture 15.000 bài xen bốn nguồn, đối chiếu thứ tự ID theo từ phổ biến, từ hiếm, trang sâu, nguồn theo dõi và tìm kiếm không dấu. Thử nâng từ V6 và mở lại gói sao lưu V2 cũ.

Duy trì đường dẫn tương thích /archive để tìm trong toàn bộ tin RSS đã tải của thư viện đang mở. Không thêm lại mục riêng trên thanh điều hướng. Nghiệm thu tìm không dấu theo tiêu đề và trích đoạn, phân trang, bài từ nguồn đã bỏ theo dõi và giữ truy vấn sau khi lưu hoặc đánh dấu.

Phân trang thư viện video đã đồng bộ thủ công. Nghiệm thu thư viện có hơn 100 mục, thứ tự ổn định khi trùng ngày đăng, tổng chỉ tính video còn khả dụng, kiểm đủ các trang qua công cụ M4 và kết quả sau khi gỡ một kênh.

## Kịch bản nghiệm thu trong buổi demo

1. Chạy profile demo với hai nguồn mẫu. Mở danh sách, theo dõi hai nguồn, đồng bộ và chỉ ra bốn nội dung riêng. Mở mục “Thực hành Java với dữ liệu RSS” để thấy nó xuất hiện trong cả hai feed. Bấm cập nhật lần nữa.
2. Nhập từ khóa muốn xem “Java” và loại “khuyến mãi”. Màn hình xem thử hiển thị đúng lý do giữ/bỏ. Nhấn lưu bài Java và xác nhận nó xuất hiện ở Đọc sau.
3. Tắt quy tắc lọc để có đủ vài mục. Tạo phiên đọc 5 mục, ứng dụng hiển thị số mục thực có. Đánh dấu một mục đã đọc, một mục để đọc sau và bỏ qua một mục. Cho thấy phiên kết thúc đúng theo số mục.
4. Trình diễn tình huống một nguồn lỗi bằng stub/fixture lỗi hoặc minh chứng từ một lần chạy có ghi nhận. Nguồn khác vẫn hoạt động và bài từ lần đồng bộ tốt trước đó vẫn đọc được.
5. Nghiệm thu YouTube live trên JAR bàn giao ở profile thường theo [kịch bản M4](BAN_GIAO_2026-12-17.md#m4--youtube-live). Giữ bằng chứng của lượt thành công để trình chiếu nếu mạng tại buổi bảo vệ gặp sự cố. RSS live là ca riêng, ghi rõ từng nguồn đã kiểm tra. M5 chỉ triển khai khi đủ điều kiện.
6. Kiểm tra khởi động lại và trạng thái đã lưu. Nếu tính năng chạy theo lịch được bật, tiếp tục chứng minh UI không gọi tất cả nguồn khi tải trang.

## Chia việc linh hoạt

- Nếu nhóm hai người, một người phụ trách nguồn, chuẩn hóa và database. Người còn lại phụ trách màn hình bản tin, lọc, phiên đọc và dữ liệu demo. Thống nhất DTO và migration trước khi tách việc.
- Nếu nhóm ba người, tách phiên đọc và quy tắc thành một mảng riêng. Mỗi thay đổi lược đồ có một người chịu trách nhiệm tích hợp để tránh hai migration trùng tên.
- Khi chuyển sang model khác, gửi cùng snapshot code và `TIEN_DO.md`. Giao một mốc hoặc một lỗi có tiêu chí nghiệm thu. Ví dụ “Hoàn thành M2 theo tài liệu, kiểm tra M1 hiện có và cập nhật TIEN_DO.md”.

## Lệnh kiểm tra dự kiến

Chạy Maven Wrapper theo [lệnh Windows hoặc Linux](../README.md#bắt-đầu). Sau khi đóng gói, chạy JAR với `--spring.profiles.active=demo`. Các ca tự động ưu tiên khử trùng, cô lập lỗi, lọc, lưu trạng thái và danh sách phiên không tự thay đổi. Kiểm tra mạng thật là bước riêng, có thể chạy khi môi trường cho phép.
