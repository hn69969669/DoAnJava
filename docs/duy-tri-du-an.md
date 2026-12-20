# Duy trì Góc Tin

## Điểm vào của nhóm

- **Chạy và build:** [README](../README.md). Maven Wrapper là lệnh chuẩn cho nguồn; bên Windows, `CHAY_HO_SO.cmd` là điểm vào chọn thư viện. Các CMD còn lại ở gốc dành cho thao tác nhanh hoặc giữ tương thích kho cũ, không có bản sao trong thư mục tài liệu.
- **Kiểm thử thường kỳ:** `mvnw verify` với JDK 21 và dữ liệu tạm. Khi sửa CSS, JS, bố cục hay lịch sử trình duyệt, phải thử trên trình duyệt thật hoặc ghi rõ chưa thử. Không chạy tài khoản thật trong CI.
- **Nghiệm thu:** ghi commit, lệnh, máy/hệ điều hành, tên ca và kết quả. Tách kiểm thử mở ứng dụng, kiểm thử luồng và thử dịch vụ bên ngoài. Kết quả cũ nằm trong [tiến độ](../TIEN_DO.md), không dùng để chứng nhận commit mới.

## Luồng làm việc

1. Mở issue/PR hoặc chốt phạm vi với người phụ trách. Ghi tiêu chí nghiệm thu trước khi sửa.
2. Tạo nhánh từ `main` mới nhất. Kiểm tra `git status`; tránh viết chung một thư mục nếu người khác đang làm dở.
3. Đặt thay đổi đúng tầng: nghiệp vụ trong Java; Thymeleaf cho mẫu trang; CSS cho bố cục; JS chỉ cho tương tác cần trình duyệt; SQL là hợp đồng migration. Không thêm framework để thay vài dòng mã đơn giản.
4. Chạy test trọng điểm rồi chạy kiểm tra gói. Mọi thao tác có thể ghi dữ liệu đều dùng H2 tạm. PR không kèm log, cache, khóa, ZIP hoặc file DB.
5. Một người khác review. Chỉ merge khi các kiểm tra bắt buộc đạt hoặc đã ghi nhận và chấp thuận rõ phần không thể xác minh.

## Quy tắc khi dùng tác tử

Đọc [AGENTS.md](../AGENTS.md) và điều kiện nghiệm thu. Giao một người viết cho mỗi nhóm file, người khác đọc kết quả độc lập. Không cấp quyền dịch vụ live, chi phí, ghi đè nhánh hay đổi dữ liệu nếu chưa được giao. Thay vì giữ một script cho mỗi lượt debug, cập nhật bộ test đang duy trì nếu lỗi có khả năng lặp lại.
