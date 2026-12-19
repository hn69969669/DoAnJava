# Hướng dẫn cho coding agent

Đọc `README.md`, `docs/SAN_PHAM.md`, `docs/THIET_KE_KY_THUAT.md`, `docs/KE_HOACH.md`, `docs/NGUON_DU_LIEU.md` và `TIEN_DO.md` trước khi sửa. Ưu tiên yêu cầu mới của người dùng và ràng buộc môn học.

- Làm mốc được giao trong `docs/KE_HOACH.md`. Nếu các phần của mốc đã có, kiểm tra hiện trạng rồi hoàn thành phần thiếu. Giữ các thay đổi sẵn có của nhóm.
- Giữ một dự án Maven. Dùng gói gốc `vn.goctin`. Controller xử lý HTTP, service xử lý nghiệp vụ, repository truy cập dữ liệu. Giao diện dùng tiếng Việt.
- Dữ liệu mẫu chỉ chạy ở profile demo và được ghi nhãn. Giữ cấu hình chạy thường, demo và kiểm thử tách biệt. Kiểm thử tự động dùng fixture hoặc stub local.
- Dùng cấu hình đã xác minh cho nguồn live. Bảo vệ form ghi dữ liệu và tránh tự phát hành ứng dụng ra Internet. Đọc khóa API từ biến môi trường nếu mốc cần đến.
- Dùng migration mới khi đổi lược đồ đã được áp dụng. Không tự xóa cơ sở dữ liệu, reset lịch sử Git, ghi đè thay đổi của người dùng hoặc đưa bí mật vào repo.
- Chạy lệnh kiểm tra phù hợp và xem diff nếu có Git. Cập nhật `TIEN_DO.md` với mốc, file/lược đồ chính, kiểm tra thực tế, hạn chế, bước tiếp theo. Chỉ ghi tích hợp live thành công khi đã gọi và kiểm tra dữ liệu thật.

## Chọn nơi sửa theo tính năng

- Tra bảng package và tài nguyên trong `docs/THIET_KE_KY_THUAT.md`. Dùng `source` cho theo dõi nguồn và RSS, `reader` cho Bản tin, Bộ lọc và Đọc sau, `session` cho phiên đọc, `video` cho video và `content` cho dữ liệu bài dùng chung. Đặt test dưới cùng package tính năng.
- Controller xử lý form, model, view và redirect. Service giữ nghiệp vụ, giao dịch và khóa. Repository chứa truy vấn JPA, `JdbcClient` và `EntityManager`. Adapter chứa HTTP nguồn ngoài và parser. Ánh xạ lỗi nghiệp vụ sang HTTP ở lớp web. Tác vụ định kỳ gọi cùng service với thao tác thủ công nếu chúng thực hiện cùng nghiệp vụ.
- Khi sửa luồng qua nhiều tính năng, gọi service của tính năng sở hữu hành vi. Ví dụ, nút đồng bộ RSS đi qua `SourceController` và `FeedSync`. Tách package con khi có nhóm mã cùng trách nhiệm.
- Khi sửa một màn hình, tra `templates/<tính năng>/` và `templates/fragments/`. Kiểm tra route, tên view, tham số form và CSRF cùng thay đổi. Giữ các lối chạy Maven, `CHAY_DEMO.cmd`, `Others/automation/` và đường dẫn dữ liệu hiện có.
- Chạy kiểm thử trọng điểm bằng Maven Wrapper của dự án và `python Others/automation/verify.py --offline` khi kho Maven đã có dependency. Chạy `python -m unittest discover -s Others/automation -p 'test_*.py'` khi sửa runner hoặc đường dẫn dùng chung. Cập nhật mô tả kiến trúc khi quyền sở hữu hoặc vị trí mã thay đổi.

Xem [CONTRIBUTING.md](CONTRIBUTING.md) để nhận thẻ, phân quyền sửa điểm vào build và bàn giao PR. Dùng JDK 21 dành riêng cho dự án theo README, giữ cache và dữ liệu người dùng ngoài repo.

## Tự tiếp tục theo lộ trình

Khi yêu cầu là tiếp tục tự động, mở `Others/tai-lieu/QUY_TRINH_AI.md`, `Others/tai-lieu/MA_TRAN_KIEM_THU.md` và `Others/automation/backlog.json`. Chỉ làm thẻ đủ điều kiện, duy trì kiểm thử và checkpoint; không tự đánh dấu thẻ manual, tự cấp quyền, dùng ngân sách, push hay merge. Nếu ở phiên do runner điều phối thì chỉ làm đúng một thẻ đã giao; runner chọn thẻ kế tiếp.