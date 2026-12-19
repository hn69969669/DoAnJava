# M5: nghiệm thu điều kiện tích hợp nguồn

## Đối chiếu ngày 16/12/2026

- Chưa xác minh được feed Lao Động từ truy vấn giới hạn theo tên miền và trang chủ của báo. Kết quả tra cứu chưa cung cấp URL XML chính thức để chạy nghiệm thu. [Báo Lao Động](https://laodong.vn/)
- Reddit yêu cầu phê duyệt trước khi dùng Data API và có kênh gửi yêu cầu nếu Devvit chưa hỗ trợ tình huống sử dụng. [Responsible Builder Policy](https://support.reddithelp.com/hc/en-us/articles/42728983564564-Responsible-Builder-Policy)
- X tính phí theo lượng sử dụng và dùng hạn mức chi tiêu trong Developer Console. Điều kiện quyền truy cập và ngân sách của Góc Tin vẫn chờ nhóm. [Giá và hạn mức X API](https://docs.x.com/x-api/getting-started/pricing)

## Biên bản khảo sát ban đầu

Đối chiếu ngày 10/12/2026 (giờ Việt Nam). Phạm vi M5 trong `KE_HOACH.md` phụ thuộc vào nguồn được nhà cung cấp công bố hoặc quyền truy cập và ngân sách. Không đánh dấu tích hợp live thành công khi chưa có dữ liệu thật.

| Nguồn | Kết quả đối chiếu | Quyết định hiện tại |
| --- | --- | --- |
| Báo Lao Động | Chưa tìm thấy danh mục hoặc liên kết RSS được công bố rõ trên trang của báo. Các trang chính thức được thử từ Windows trả mã 200 nhưng nội dung là trang trung gian JavaScript, không phải danh mục hoặc XML. | Chưa xác minh RSS. Không tự đoán đường dẫn để đồng bộ, không vượt trang kiểm tra truy cập và không thay bằng nguồn báo khác. |
| Reddit | [Responsible Builder Policy](https://support.reddithelp.com/hc/en-us/articles/42728983564564-Responsible-Builder-Policy) yêu cầu xin và nhận chấp thuận rõ ràng trước khi truy cập dữ liệu qua API. [Data API Wiki](https://support.reddithelp.com/hc/en-us/articles/16160319875092-Reddit-Data-API-Wiki) xác nhận OAuth, User-Agent nhận diện ứng dụng, quy trình xóa nội dung và xử lý rate limit. | Chờ phê duyệt và cấu hình OAuth. Không gọi live, không gửi hồ sơ và không thử truy cập qua RSS/JSON ẩn danh. |
| X | [Tài liệu giá](https://docs.x.com/x-api/getting-started/pricing) xác nhận tính phí theo sử dụng. [User Post Timeline](https://docs.x.com/x-api/posts/timelines/introduction) cung cấp lộ trình lấy bài của một tài khoản theo user ID. | Chờ app hợp lệ, quyền truy cập và ngân sách được duyệt. Không gọi API, không mua tín dụng hoặc bật tự nạp. |

## Lao Động: phép kiểm tra đã thực hiện

- Kiểm tra [trang chủ](https://laodong.vn/), [chuyên mục Công nghệ](https://laodong.vn/cong-nghe), đường dẫn danh mục thử `/rss`, `/rss.html`, và [phiên bản quốc tế](https://news.laodong.vn/cong-nghe). Phản hồi kiểm tra trên Windows là HTTP 200, kiểu `text/html`, 170 byte, chứa script kiểm tra truy cập và không có liên kết feed trong nội dung quan sát được. Kết quả chỉ mô tả môi trường kiểm tra, không chứng minh nhà xuất bản không có RSS.
- Một vài dự án bên ngoài nêu dạng đường dẫn `/rss/<chuyên-mục>.rss`; chúng không xác nhận công bố từ nhà xuất bản hoặc phản hồi RSS khả dụng cho ứng dụng này. Không dùng các đường dẫn đó làm cấu hình live. “Báo Người Lao Động” là nguồn khác với “Báo Lao Động”.
- Chỉ bật khi có liên kết chính thức từ nhà xuất bản và một lần đồng bộ đã ghi nhận HTTP 200, ROME đọc được XML, có mục tiếng Việt, URL mở bài hợp lệ và khóa ổn định. Tiếp tục lưu tiêu đề/trích đoạn ngắn và liên kết thay vì tải toàn văn. Không gặp được feed đủ điều kiện nên không có số mục để báo cáo.

## Điều kiện để mở từng kết nối

### Reddit

- Phải có xác nhận cho đúng mục đích của Góc Tin và thông tin OAuth được cấu hình qua biến môi trường. Giới hạn lần thử ban đầu ở một subreddit được phép, dùng Client ID, User-Agent nhận diện ứng dụng và endpoint được cấp quyền. Lưu ID bài theo nền tảng; phân biệt permalink thảo luận và liên kết bên ngoài.
- Khi mở tính năng, nghiệm thu ca lấy thật, khử trùng khi chạy lại, phản hồi 401/403/429 và hạn chế lưu dữ liệu. Theo chính sách, nội dung đã xóa ở Reddit phải được xóa khỏi ứng dụng; khi tài khoản bị xóa phải xóa các thông tin định danh liên quan. Wiki khuyến nghị dọn dữ liệu người dùng/nội dung đã lưu trong vòng 48 giờ để hỗ trợ tuân thủ; đó không phải thời gian gia hạn cho nội dung đã bị xóa.

### X

- Phải có app, quyền đọc timeline và giới hạn chi phí trong Developer Console trước khi bật. Chỉ một tài khoản công khai cho lần thử đầu, theo dõi `since_id` và giới hạn phân trang; chỉ tiến mốc sau khi commit thành công. Không suy ra chi phí thực tế của tài khoản từ bảng giá chung.
- Nghiệm thu ca gọi thật, bài trùng/đã sửa, lỗi phân quyền và quota. Không xem việc bài biến mất khỏi một trang kết quả là bằng chứng đã xóa; đối chiếu tình trạng qua cơ chế chính thức trước khi sửa/gỡ bản sao. [Developer Policy](https://docs.x.com/developer-terms/policy) yêu cầu không giữ hoặc hiển thị nội dung đã bị sửa/xóa/mất khả dụng như thể còn hiện hành; xử lý sớm nhất có thể và trong vòng 24 giờ sau khi nhận yêu cầu hợp lệ như mô tả trong chính sách.

## Cách hiện trạng thái trong ứng dụng

Các nguồn chưa đủ điều kiện nên nằm riêng ở mục “Nguồn mở rộng”, chỉ hiển thị trạng thái và lý do. Không có nút đồng bộ, hẹn giờ, yêu cầu mạng ngầm hoặc dữ liệu mẫu lẫn vào profile thường. Với buổi demo, dùng các fixture tự tạo và gắn nhãn “Dữ liệu mô phỏng”; trình diễn được luồng đọc nhưng không thay thế bằng chứng tích hợp từng nguồn.

## Tái kiểm tra ngày 10/12/2026

- Một GET có giới hạn tới `https://laodong.vn/rss/thoi-su.rss` và `https://laodong.vn/rss/cong-doan.rss` đều trả HTTP 200, `text/html`, không có tài liệu RSS. Vì vậy không thêm hai URL vào catalog.
- Với URL Atom của kênh YouTube Lao Động, HTTP 200 và XML có phần tử gốc Atom nhưng không thấy mục video trong phản hồi kiểm tra. Tài liệu Google mô tả [topic nhận thông báo](https://developers.google.com/youtube/data/guides/push_notifications), không chứng minh một nguồn lấy danh sách bằng GET hoạt động ổn định. Không thay adapter hoặc đánh dấu M4 live.
- Smoke test JAR ở profile thường xác nhận ba trạng thái M5 và YouTube không có key. Reddit và X vẫn chưa thử live do chưa đủ điều kiện.
