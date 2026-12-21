# Tiến độ Góc Tin

## Bản đã dùng trước đợt chuẩn hóa

[Bàn giao 8013be0](https://github.com/hn69969669/DoAnJava/commit/8013be031b5da0e2e92668cddd9bcf2c96c4f788): 131 kiểm thử Java cục bộ; JAR đã chạy trên Windows và Linux. Kết nối Google chỉ đọc có sẵn trả 7 kênh, 350 video. Chưa nghiệm thu lần cấp quyền đầu trên máy mới.

## Đợt chuẩn hóa cấu trúc và Java

- Đóng gói, benchmark H2, kiểm tra JAR và danh mục gợi ý chuyển sang Java 21. Có thêm lối tạo bản nháp bộ lọc khi tắt JavaScript.
- Giữ Thymeleaf, CSS, JavaScript cho tương tác trình duyệt và SQL migration. Công cụ tùy chọn có thư mục riêng; Maven không ghi báo cáo vào thư mục tài liệu.
- Giữ kiểm tra thực tế bằng hộp thư viện và dữ liệu tạm. DPAPI vẫn dùng bảo vệ theo tài khoản Windows; lớp Java bổ sung giới hạn thời gian và kiểm tra lỗi của tiến trình.
- Sau khi có đợt kiểm tra CI trên đúng commit, đối chiếu hai hệ điều hành rồi mới nhập nhánh chính. Tỷ lệ chính thức là số GitHub cập nhật trên nhánh mặc định; phép đếm byte của nhánh thử không thay thế số đó.

[Lịch sử nghiệm thu cũ](docs/lich-su/nhat-ky-2026-12.md) · [Checklist](docs/maintenance/CHECKLIST.md)

## Bằng chứng đã có trên nhánh chính trước khi hợp nhất

- [Nghiệm thu gói chạy độc lập](docs/ban-giao/NGHIEM_THU_20261220.md), [ma trận câu hỏi bảo vệ](docs/BAO_VE_GOAL.md) và [log kiểm thử các mốc](Others/kiem-thu/goal/).
- Commit [48fc107](https://github.com/hn69969669/DoAnJava/commit/48fc1075737e4968f5d362dd8ab1573f8b04a6de) ghi nhận 133 kiểm thử Java trên Windows và giới hạn 30 giây cho tiến trình PowerShell DPAPI. Đây là bằng chứng cho bản cũ, không phải kết quả của bản hợp nhất.
