# Ma trận nghiệm thu

| Mốc | Nghiệm thu lặp lại không cần dịch vụ ngoài | Điều kiện để ghi nhận live |
|---|---|---|
| M1 | 2 nguồn demo, 4 bài và 5 quan hệ; đồng bộ lặp; nguồn lỗi giữ bài cũ | 4 RSS đã thử với bản M1, số mục và URL ở TIEN_DO; kiểm tra thật là ca riêng |
| M2 | Unicode, ranh giới từ Java/JavaScript, loại trừ trước, hiển thị lý do; trạng thái đọc/lưu độc lập | Không cần mạng |
| M3 | 5/10/20; không tạo hai phiên mở; không đổi danh sách khi có bài mới; giữ tiến độ khi khởi động lại; kết thúc sớm | Lịch RSS opt-in, chỉ gọi nguồn theo dõi ở profile thường |
| M4 | Hai video mẫu, không gọi mạng khi thiếu khóa, giữ dữ liệu khi API lỗi, kiểm tra gỡ kênh và dọn video cũ | Bắt buộc cho bản nộp. Hai lượt đồng bộ cùng kênh công khai trên JAR bàn giao. So khớp ID giao diện và DB tạm, không trùng ID và giữ ID nội bộ của các video chung giữa hai lượt. |
| M5 | Ba trạng thái chờ đúng và không tự gọi nguồn | Lao Động công bố nguồn; Reddit phê duyệt OAuth; X có quyền và ngân sách. Mỗi nguồn duyệt/test riêng |

## Trước khi đánh dấu verified

- Đối chiếu mã phiên bản giữa CI, JAR demo và biên bản theo [hồ sơ bàn giao](../../docs/BAN_GIAO_2026-12-17.md). Ghi người chạy và người review. M1–M3 có diễn tập độc lập bằng JAR khi ngắt Internet. M4 có hồ sơ live riêng.
- `python Others/automation/verify.py --offline` pass sau khi cache Maven đã có, báo số bài và đường đi UI demo. `python -m unittest discover -s Others/automation -p 'test_*.py'` pass cho bộ điều phối.
- Ghi những ca chỉ được thử bằng fixture. Không nâng fixture thành bằng chứng live. Khi đổi lược đồ, test DB trắng và sao chép DB cũ; giữ checksum các migration đã áp dụng.
- Nếu đụng URL/đầu vào, kiểm thử form, dữ liệu sai, giới hạn, quyền và nội dung ngoài; không test phá hoại trên trang thật.
- Biên bản chỉ cần: mã thẻ, commit/bản mã, lệnh, kết quả, dữ kiện chưa kiểm tra, điểm dừng.
