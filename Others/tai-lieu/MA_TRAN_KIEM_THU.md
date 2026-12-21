# Ma trận nghiệm thu

| Mốc | Nghiệm thu lặp lại không cần dịch vụ ngoài | Điều kiện để ghi nhận live |
|---|---|---|
| M1 | 2 nguồn demo, 4 bài và 5 quan hệ; đồng bộ lặp; nguồn lỗi giữ bài cũ | 4 RSS đã thử với bản M1, số mục và URL ở TIEN_DO; kiểm tra thật là ca riêng |
| M2 | Unicode, ranh giới từ Java/JavaScript, loại trừ trước, hiển thị lý do; trạng thái đọc/lưu độc lập | Không cần mạng |
| M3 | 1–20 bài RSS, thử 1, 5, 6, 10, 20 và từ chối 0, 21. 5/10/20 chỉ là nút chọn nhanh. Không tạo hai phiên mở; không đổi danh sách khi có bài mới; giữ tiến độ khi khởi động lại; kết thúc sớm | Lịch RSS chỉ gọi nguồn đang theo dõi khi bật ở thường hoặc cá nhân. Lịch tắt trong demo và test |
| M4 (profile kiểm thử riêng) | Hai video mẫu, không gọi mạng khi thiếu khóa, giữ dữ liệu khi API lỗi, kiểm tra gỡ kênh và dọn video cũ | Bắt buộc cho bản nộp. Hai lượt đồng bộ cùng kênh công khai trên JAR bàn giao. So khớp ID giao diện và DB tạm, không trùng ID và giữ ID nội bộ của các video chung giữa hai lượt. |
| M5 | Ba trạng thái chờ đúng và không tự gọi nguồn | Lao Động công bố nguồn; Reddit phê duyệt OAuth; X có quyền và ngân sách. Mỗi nguồn duyệt/test riêng |

## Trước khi đánh dấu verified

- Đối chiếu mã phiên bản giữa CI, JAR demo và biên bản theo [hồ sơ bàn giao](../../docs/BAN_GIAO_2026-12-17.md). Ghi người chạy và người review. M1–M3 có diễn tập độc lập bằng JAR khi ngắt Internet. M4 có hồ sơ live riêng.
- `python Others/automation/verify.py --offline` pass sau khi cache Maven đã có, báo số bài và đường đi UI demo. `python -m unittest discover -s Others/automation -p 'test_*.py'` pass cho bộ điều phối.
- Ghi những ca chỉ được thử bằng fixture. Không nâng fixture thành bằng chứng live. Khi đổi lược đồ, test DB trắng và sao chép DB cũ; giữ checksum các migration đã áp dụng.
- Nếu đụng URL/đầu vào, kiểm thử form, dữ liệu sai, giới hạn, quyền và nội dung ngoài; không test phá hoại trên trang thật.
- Biên bản chỉ cần: mã thẻ, commit/bản mã, lệnh, kết quả, dữ kiện chưa kiểm tra, điểm dừng.

## Bổ sung cho bản V10

| Luồng | Kiểm tra cục bộ | Đối chiếu thật hoặc độc lập |
| --- | --- | --- |
| Đọc | Tắt JS mở trang đọc, bật JS mở hộp. Kiểm tra 400, 403, 404, giữ nguồn, trang, q, ảnh, chú thích, lưu chưa đọc và quay lại. | Mỗi nguồn mở một bài, kiểm tra gốc, trích đoạn và thử lại khi lỗi. |
| Nguồn, lọc, phiên | Hai feed, bốn bài, năm liên kết. Nguồn lỗi giữ bài cũ. So cùng URL và cùng tiêu đề khác URL. Thử Java/JavaScript, pubg/PUBGMOBILE, phạm vi RSS/YouTube/cả hai, xem thử loại trừ, dồn nguồn, hòa ngày và hết bài. | Đồng bộ hai lần cho từng nguồn trong bảy RSS. Thử lại với hai thẻ, khởi động lại và kiểm danh sách ID. |
| Thường và cá nhân | Không lộ thư viện cũ ở Bản tin và Video. POST đồng bộ, gỡ, lưu và xóa khóa trả 404 dù có CSRF. Thử JSON lần đầu, kết nối lại dùng cấu hình đã lưu, danh sách thiếu trang, đổi thành viên cùng số lượng, giới hạn từng lượt và chờ theo Google. | Chỉ đọc từ kênh đăng ký. Không dùng quyền thật trong kiểm thử tự động. |
| Video đăng ký | Chủ A → B → A với kênh chung, thiếu quyền, hai dấu độc lập, thẻ cũ, ghi đồng thời, nhập chọn lọc và nhập lặp. Lưu/ẩn ở Edge, hiện lại/bỏ lưu ở Chrome tắt JS trên cùng hồ sơ. | Xác nhận đúng chủ, danh sách, gợi ý, tiếng, phát và lựa chọn bằng quyền Google chỉ đọc. Tách M4 kênh công khai. |
| H2 | Kiểm V9 → V10 trên bản tạm, CRC và mở lại bản sao V9. Khôi phục gói V6–V9, tệp hỏng và từ chối hồ sơ xung đột. | Người kiểm tra chéo dùng H2 riêng. Không dùng thư viện cá nhân để thử. |
| Giao diện | Ba chế độ, 320/390/768/1280 px, JS bật và tắt, chữ lớn, tối, bàn phím, quay lại, lỗi nhúng, tải lại, lịch sử. | Đối chiếu hai lượt trên một JAR, xác nhận dịch vụ dịch và âm thanh thực tế. |

[Biên bản theo SHA-256](../kiem-thu/goal/7c/NGHIEM_THU.md) ghi kết quả từng lượt. [Ma trận Q1–Q7](../../docs/BAO_VE_GOAL.md) nối câu hỏi bảo vệ với mã và ca kiểm thử.
