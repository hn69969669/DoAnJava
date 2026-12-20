# Đóng góp cho Góc Tin

## Phân công

| Phần | Nơi sửa | Kiểm tra bắt buộc |
| --- | --- | --- |
| RSS và đồng bộ | `source/`, catalog | Lặp đồng bộ không trùng; một nguồn lỗi không làm mất dữ liệu tốt |
| Đọc, lọc, phiên và dịch | `reader/`, `session/`, `translation/` | Lọc đúng phạm vi; lưu, tiến độ và dữ liệu cũ còn nguyên |
| Video và Google | `video/`, `video/youtube/` | Dùng stub để kiểm thử đăng ký, lỗi, kết nối lại và hồ sơ |
| Giao diện | thư mục `templates/`, `static/` | Kiểm tra màn hình hẹp/rộng và thao tác form khi tắt JS |
| Build, DB và phát hành | Maven Wrapper, Flyway, CI | JDK 21, thử H2 mới và nâng cấp từ dữ liệu mẫu cũ |

Mỗi thay đổi có một người làm và một người review. [Bản đồ mã](docs/doc-ma-nguon.md) chỉ đường từ nút bấm về Java. Không chỉnh cả phần không liên quan chỉ để đồng bộ tên.

## Quy trình một PR

1. Lấy `main` mới nhất vào checkout sạch, tạo nhánh cho một mục tiêu. Không ghi đè thay đổi người khác.
2. Kiểm tra JDK bằng `mvnw -v` rồi chạy Maven Wrapper `verify`. Có thể dùng `-o` sau khi Maven và phụ thuộc đã có trong cache. Chạy kiểm thử JS ở `src/test/js` khi sửa mã trình duyệt.
3. Xem `git diff --check`, giữ khóa, DB, log và sản phẩm build ngoài Git. Không sửa migration đã phát hành; thêm bản kế tiếp và thử với H2 tạm.
4. Ghi vào PR: hành vi trước/sau, cách chạy, dữ liệu kiểm thử, kết quả thực tế, phần chưa xác minh. Reviewer thử đúng luồng người dùng và kiểm tra CI trên Windows/Linux.
5. Khi giao bản chạy, ghi commit, SHA-256 của JAR và môi trường kiểm tra. Đừng dùng kết quả build cũ để xác nhận binary mới.

## Không cần tài khoản thật để kiểm thử

Dùng profile mẫu hoặc stub local, với thư mục H2 tạm. Nghiệm thu báo thật, đăng nhập Google lần đầu và nghe âm thanh là các bước riêng; không yêu cầu người khác chia sẻ khóa hoặc dùng tài khoản thật trong CI.
