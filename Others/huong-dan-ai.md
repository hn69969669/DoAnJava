# Dùng AI cùng nhóm Góc Tin

AI hỗ trợ sửa mã và kiểm thử. Người phụ trách vẫn xác định phạm vi, kiểm tra bản vá và quyết định hợp nhất. Giao một đầu việc rõ ràng mỗi lần, không bảo AI “tối ưu toàn bộ”.

## Mẫu giao việc

```text
Đầu việc: [một lỗi hoặc một thay đổi nhỏ]
Hiện trạng và cách tái hiện: [...]
Kết quả mong đợi, gồm một ca không được phá: [...]
Phạm vi được sửa: [...]
Bắt đầu từ README và tài liệu luồng mã. Đọc Git status và kiểm tra thay đổi sẵn có trước khi sửa.
Dùng JDK 21, Maven Wrapper, dữ liệu mẫu hoặc stub và DB kiểm thử riêng.
Giữ thay đổi nhỏ; chạy kiểm thử phù hợp và báo rõ phần nào chưa xác minh.
Không đổi thông tin xác thực, DB cá nhân, tích hợp live, hoặc đẩy/hợp nhất nhánh.
```

## Lần theo mã trước khi sửa

1. Tìm màn hình tại `src/main/resources/templates` và script tại `src/main/resources/static`. Theo route đến controller rồi service/repository trong `src/main/java/goctin`.
2. Đọc ca liên quan trong `src/test/java/goctin`; với lịch sử hoặc phát video, xem cả `src/test/js`. Giữ tệp Maven Wrapper và cách phân nhóm hiện tại. Nếu cần đổi lược đồ, dùng migration mới và thử nâng bản DB cũ trong dữ liệu kiểm thử; không sửa migration đã áp dụng.
3. Chạy ca hẹp để tái hiện hoặc xác minh sửa, sau đó chạy Wrapper `verify`. Nếu sửa JavaScript lịch sử/trình phát, dùng Node 22 và lệnh trong [hướng dẫn thành viên](huong-dan-thanh-vien.md#gửi-thay-đổi-cho-nhóm). Đừng đổi test chỉ để hợp thức hóa kết quả sai.

## Các ranh giới cần giữ

- Dữ liệu mẫu và dữ liệu thật dùng profile khác nhau. Không tự bật API thật, vượt quota hay dùng khóa, token, vault hoặc DB cá nhân để kiểm thử.
- Key YouTube kênh công khai khác OAuth chỉ đọc tài khoản. Lịch sử nằm trong trình duyệt; không đưa thêm vào H2 hoặc gói sao lưu nếu chưa có yêu cầu thiết kế riêng.
- Không đưa giá trị khóa, thông tin tài khoản, dữ liệu đọc hoặc đường dẫn cá nhân vào câu trả lời, log, ảnh hay PR. Không xóa dữ liệu, reset thay đổi của người khác, tạo release, push hoặc merge ngoài phạm vi được giao.
- Giữ mã nguồn là đầu ra của repo. Không thêm runtime, JAR, bản dự án trùng, cache, log dài hay hồ sơ cá nhân để “cho đủ”.

## Khi nhận kết quả

Yêu cầu AI chỉ ra file đã sửa, lý do, lệnh thử, kết quả thật và phần còn chờ. Người review đọc diff và tự làm lại ít nhất một ca chính. Phân biệt kiểm thử unit, giao diện với dữ liệu mẫu và xác minh nguồn ngoài. Thiếu dữ liệu, quyền hoặc môi trường thì ghi **chưa xác minh**, không tự đánh dấu hoàn thành.
