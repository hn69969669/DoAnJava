# Đặc tả sản phẩm Góc Tin

**Tên đề tài đề xuất** — Xây dựng ứng dụng tổng hợp và sàng lọc nội dung cá nhân bằng Java.

**Mục đích** — Một sinh viên theo dõi các nguồn về công nghệ muốn mở một nơi, tìm được các mục đúng chủ đề, lưu bài cần nghiên cứu và kết thúc phiên đọc sau một số mục đã định. Mỗi tin giữ tên nguồn và liên kết gốc.

## Phạm vi nộp bài

| Ưu tiên | Nội dung |
|---|---|
| Cốt lõi đến M3 | Bốn báo có catalog RSS chính thức. Một hồ sơ local. Chọn nguồn theo dõi, đồng bộ, xem danh sách, lọc, đánh dấu, lưu đọc sau, phiên đọc và demo offline. |
| YouTube | Chế độ thường và cá nhân chỉ lấy video từ kênh tài khoản Google đã đăng ký. Chỉ đọc. Demo dùng video mô phỏng. Kiểm thử kênh công khai của M4 được giữ riêng trong profile m4. |
| Có điều kiện M5 | Lao Động khi xác minh được phương thức thu thập, Reddit khi có quyền API, X khi có quyền và ngân sách. |
| Có thể bổ sung sau | Nhiều tài khoản, nhóm sự kiện, tìm kiếm nâng cao, lưu toàn văn ngoại tuyến và AI. |

Theo dõi ở cấp RSS chuyên mục, kênh YouTube, subreddit hoặc tài khoản X. Dữ liệu của từng nguồn có thể giới hạn ở metadata và trích đoạn. Hệ thống giải thích quy tắc chọn nội dung theo nguồn, từ khóa và thứ tự thời gian.

## Màn hình và hành vi

| Màn hình | Mốc | Hành vi |
|---|---|---|
| Nguồn | M1 | Danh mục nguồn, theo dõi/bỏ theo dõi, cập nhật thủ công, trạng thái và thời điểm đồng bộ thành công. Nguồn chưa kết nối nếu xuất hiện phải có nhãn phù hợp. |
| Bản tin | M1–M2 | Chọn Kết hợp, Chỉ đọc hoặc Chỉ xem. Mở bài tại chỗ cùng ảnh, chú thích, lưu và chuyển bài kế tiếp. Giữ trích đoạn khi nguồn không trả nội dung. Có tên nguồn, tiêu đề hoặc trích đoạn, ngày đăng nếu biết, liên kết gốc. Sắp mới trước và có phân trang. M2 thêm bộ lọc, lý do chọn và hành động đọc/lưu. |
| Bộ lọc | M2 | Một bộ quy tắc mặc định cho hồ sơ. Người dùng chọn gợi ý theo chủ đề hoặc nhập từng từ/cụm từ muốn xem và muốn loại, xem thử kết quả trên các mục đã thu thập. |
| Đọc sau | M2 | Xem mục đã lưu và bỏ lưu. Lưu và đã đọc là hai trạng thái độc lập. Bài lưu vẫn truy cập được trong ứng dụng khi bỏ theo dõi hoặc đổi bộ lọc, miễn nội dung còn được phép hiển thị. |
| Phiên đọc | M3 | Xem trước và bắt đầu phiên 1–20 mục, xử lý từng mục, xem tiến độ và kết thúc. |
| Video | M4 | Thẻ video có tiêu đề, kênh, ảnh hoặc thời lượng nếu có. Bấm thẻ của kênh đã đăng ký để xem trong Góc Tin qua trình phát YouTube khi cho phép nhúng. |

## Quy tắc lọc M2

1. Phạm vi là các bài thuộc ít nhất một nguồn đang theo dõi. Có thể chọn hẹp hơn bằng bộ chọn nguồn.
2. So khớp trên tiêu đề và trích đoạn thuần văn bản. Chuẩn hóa Unicode NFC, không phân biệt hoa thường, giữ dấu tiếng Việt, khớp từ/cụm từ theo ranh giới từ. Chuỗi rỗng bị loại khỏi cấu hình. Mỗi trường được xét riêng.
3. Danh sách từ khóa muốn xem dùng điều kiện OR. Nếu trống, các bài trong phạm vi nguồn được xét tiếp.
4. Danh sách từ khóa loại trừ cũng dùng OR và được ưu tiên. Bài khớp “Java” và “khuyến mãi” sẽ bị ẩn nếu “khuyến mãi” nằm trong danh sách loại trừ.
5. Giải thích kết quả bằng quy tắc thực sự khớp, ví dụ “Tiêu đề khớp Java” hoặc “Trích đoạn khớp từ loại trừ khuyến mãi”. Với danh sách muốn xem để trống, lý do có thể là “Thuộc nguồn đang theo dõi”.
6. Thay đổi bộ lọc chỉ thay đổi kết quả đọc. Lưu và đã đọc được giữ riêng. Trang xem thử có thể hiển thị bài bị ẩn trong phạm vi đã chọn để người dùng điều chỉnh quy tắc.

Ví dụ, nếu cấu hình lấy “Java” và loại “khuyến mãi”, fixture được giữ “Thực hành Java với dữ liệu RSS”, loại “Khuyến mãi khóa Java” và bỏ qua “JavaScript cho trang đọc tin”.

## Quy tắc phiên đọc M3

- Ban đầu sao chép nguồn và quy tắc Bản tin. Đổi nguồn, chủ đề hoặc xóa từ khóa chỉ tác động đến phiên. Không nhập ô tìm kiếm tạm. Chọn mục chưa đọc, còn hiển thị được, sắp theo thời gian đăng giảm dần. Dùng lần đầu nhận nếu thiếu ngày đăng, rồi dùng ID nội bộ để ổn định thứ tự khi trùng thời gian.
- Chốt danh sách ID và thứ tự tại thời điểm tạo. Bài mới hoặc thay đổi bộ lọc được áp dụng ở phiên kế tiếp. Thành phần bị bên nguồn gỡ hiện trạng thái không khả dụng nếu được phép giữ dấu vết tham chiếu.
- Mỗi hồ sơ có tối đa một phiên đang mở. Nếu nhấn tạo khi có phiên mở, trở lại phiên đó. Có nút kết thúc sớm. Nếu chỉ có ba bài phù hợp thì phiên có ba bài. Danh sách trống có hướng dẫn chỉnh nguồn hoặc bộ lọc.
- Mở liên kết giữ nguyên trạng thái đọc. “Đã đọc” cập nhật trạng thái bài và mục phiên. “Để đọc sau” lưu bài và xử lý xong mục phiên. “Bỏ qua” chỉ xử lý mục của phiên hiện tại.
- Hiển thị “đã xử lý N/M”. Phiên hoàn thành khi mọi mục đã được xử lý hoặc không còn khả dụng. Danh sách có điểm kết thúc rõ.

## Backlog sản phẩm ngoài đợt chuẩn hóa

Các đề xuất thay đổi hành vi sản phẩm đi qua backlog này. Đợt chuẩn hóa giữ phạm vi nộp bài ở trên. Khi nhóm chọn một đề xuất, ghi tình huống người dùng, tiêu chí nghiệm thu và mốc thực hiện trước khi đưa vào hàng đợi kỹ thuật.

## Trải nghiệm cá nhân mở rộng

Bản cá nhân ưu tiên video từ các kênh đã đăng ký bằng tài khoản Google đã kết nối. Không yêu cầu chọn lại sở thích. Tìm kiếm chung không phân biệt hoa thường và dấu. Có thể xem theo kênh, xếp mới nhất, lưu xem sau, ẩn và hiện lại, hoặc chuyển sang video tiếp theo. Các thao tác này chỉ điều chỉnh Góc Tin, không thay đổi đăng ký của tài khoản.

Liên kết cũ `/archive` vẫn mở được, không còn mục riêng trên thanh điều hướng. Đường dẫn này dùng tiêu đề và trích đoạn của bài RSS khả dụng trong thư viện hiện hành. Người đọc có thể tìm bài từ nguồn đã bỏ theo dõi hoặc bài nằm ngoài bộ lọc Bản tin. Sau khi đánh dấu hoặc lưu, màn hình giữ cụm tìm kiếm và số trang.

## Bản hợp nhất sau kỳ nộp

Bản tin tự mở Thiết lập ở lần đầu cho mỗi hồ sơ trên trình duyệt. Người đọc có thể mở lại, chọn giao diện và chủ đề, theo dõi bốn báo Việt hoặc ba nguồn tiếng Anh, dịch và nghe khi có dịch vụ phù hợp. Lịch sử lưu cục bộ. Phiên đọc cho chọn 1–20 bài, nguồn và từ khóa tạm. Bộ lọc đã lưu áp dụng cho RSS, YouTube hoặc cả hai. Không đưa thư viện kênh công khai cũ vào Bản tin hay Video. Không xóa thư viện này.

Phiên chỉ gồm các bài RSS chưa đọc. N là số bài tối đa, không đặt giới hạn thời gian. Khi bật JavaScript, tiêu đề mở hộp đọc. Khi tắt, liên kết mở trang đọc có nút quay lại. Mỗi hồ sơ có một bộ từ khóa với phạm vi đã chọn. Video của kênh đăng ký có hai dấu độc lập trong H2, theo cả hồ sơ và chủ kênh đã xác minh. Các dấu chỉ thay đổi trong Góc Tin. Xem [tình huống minh họa và phản biện](BAO_VE_GOAL.md).
