# Kịch bản bảo vệ Góc Tin · 7 phút

**Người trình bày** thao tác theo bảng. **Người hỗ trợ** canh giờ, mở sẵn bằng chứng và ghi sự cố. Hai vai có thể do cùng một người đảm nhiệm nếu buổi bảo vệ chỉ có một người trình bày. Mở bản demo từ thư mục sạch và đặt sẵn [hướng dẫn](HUONG_DAN_DEMO.md), checksum và báo cáo thử nguồn trong cùng hồ sơ.

| Thời gian | Thao tác | Nội dung trình bày và dấu hiệu đạt |
| --- | --- | --- |
| 0:00–0:45 | Giới thiệu Bản tin và Nguồn. | “Góc Tin tập hợp tin công nghệ theo nguồn người dùng chọn và giúp kết thúc phiên đọc theo số mục đã định.” Chỉ nhãn dữ liệu mô phỏng và tên nguồn. |
| 0:45–2:00 | Theo dõi hai nguồn mẫu, đồng bộ hai lần. | Bốn bài riêng qua cả hai lượt. Chỉ bài Java thuộc hai nguồn. Mở bằng chứng thử lỗi fixture để chỉ một nguồn lỗi, nguồn kia vẫn cập nhật và bốn ID cũ còn nguyên. |
| 2:00–3:15 | Lọc `Java`, loại `khuyến mãi`, xem lý do rồi lưu bài. | Một bài phù hợp, có lý do khớp. Mở **Đọc sau**, xác nhận bài đã lưu. |
| 3:15–5:15 | Tạo phiên 5 mục với bộ lọc hiện tại. Dừng và mở lại demo. | Phiên có số mục thực tế `0/1`. Mở lại đúng phiên, trạng thái đã lưu còn. Đánh dấu đã đọc và cho thấy phiên hoàn thành `1/1`. |
| 5:15–6:30 | Trình bày Video và bằng chứng M4. | Giải thích JAR, mã kênh và hai lượt đối chiếu giao diện với H2. Dùng kết quả live của chính JAR khi đã nghiệm thu. Có thể chiếu bằng chứng đó nếu mạng phòng bảo vệ gặp lỗi. |
| 6:30–7:00 | Tóm tắt triển khai và phạm vi. | Các luồng HTML qua controller và service Java, dữ liệu H2 và migration Flyway. Tóm tắt điều kiện nghiệm thu đang chờ nếu có. |

Trong thư mục phát hành, `DIEN_TAP_CUC_BO.txt` ghi ca HTTP trên JAR và ca kiểm thử tích hợp riêng về nguồn lỗi. Phiếu diễn tập của nhóm ghi riêng thời lượng người trình bày, máy thành viên thứ hai và kết quả trên JAR đã phát.

## Khi một RSS thật lỗi

1. Giữ nguyên trạng thái trên màn hình Nguồn. Ghi giờ, tên nguồn, trạng thái, số mục đọc được nếu có và SHA-256 JAR. Có thể thử lại **một lượt riêng nguồn đó** sau phần demo chính.
2. Nếu đã có bài trước lỗi, đối chiếu số lượng và ID bài trong nguồn đó. Nếu bắt đầu từ DB trắng, ghi số bài quan sát được và dùng kết quả lần đồng bộ đã lưu để minh họa.
3. Tiếp tục ca M1–M3 ở profile demo. Gọi lỗi timeout là kết quả của lượt kiểm tra đó. Ghi rõ kết quả mỗi lượt để theo dõi nguồn có lặp lỗi hay không. Bằng chứng M4 live có hồ sơ riêng.
