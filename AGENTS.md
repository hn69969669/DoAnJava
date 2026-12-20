# Hướng dẫn làm việc trong repo Góc Tin

Bắt đầu ở [README](README.md), [mục lục tài liệu](docs/README.md) và [quy trình duy trì](docs/duy-tri-du-an.md). Đối chiếu đặc tả sản phẩm, thiết kế kỹ thuật và tình trạng nguồn trước khi sửa hành vi. Xem [các hạng mục còn theo dõi](docs/maintenance/CHECKLIST.md) trước khi nhận một hạng mục mới.

- Giữ một ứng dụng Maven, Java 21, package `vn.goctin`. Nghiệp vụ nằm ở service; controller nhận HTTP và tạo model; repository lưu dữ liệu; adapter gọi nhà cung cấp. Không chuyển nghiệp vụ qua JS để né test.
- Tách template, CSS và JS trình duyệt khỏi nghiệp vụ Java. Dữ liệu mẫu chỉ chạy trong hồ sơ mẫu và phải có nhãn. Kiểm thử tự động dùng fixture, stub hoặc H2 tạm; không truy cập khóa hay dữ liệu riêng.
- Giữ hợp đồng CSRF, luồng đăng ký YouTube chỉ đọc, hồ sơ và đường dẫn dữ liệu. Sửa lược đồ bằng migration mới, không ghi đè migration đã chạy. Không phơi ứng dụng cục bộ ra Internet.
- Lấy `main` mới nhất vào nhánh riêng; không ghi đè thay đổi đang làm dở. `mvnw verify` là kiểm tra chính. Thử JS trình duyệt hoặc kiểm thử live riêng nếu có phép; ghi rõ phiên bản và phần chưa kiểm tra.
- Không thêm dependency, lớp rỗng, mã sinh hoặc override Linguist chỉ để thay tỷ lệ ngôn ngữ. Không để log, file build hoặc thông tin xác thực trong commit.
- Mỗi hạng mục ghi phạm vi, điều kiện nghiệm thu, người làm và reviewer. Chỉ push, mở PR hoặc merge khi được giao; không tự gắn trạng thái đã duyệt cho kết nối, tài khoản hay thao tác có chi phí.
