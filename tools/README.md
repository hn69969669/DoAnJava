# Công cụ kỹ thuật

Ứng dụng chạy từ thư mục gốc. Các công cụ dưới đây phục vụ nhóm phát triển, không cài cùng bản chạy:

| Công việc | Điểm vào |
| --- | --- |
| Build, kiểm thử Java và kiểm tra JAR | Maven Wrapper ở gốc với `verify` |
| Tạo ZIP, so mã nguồn với bản bàn giao | [Công cụ Java đóng gói](release/README.md) |
| Đo bản tin, RSS và so trước/sau | [Benchmark Java](bench/README.md) |
| Xác minh giao diện trên Edge thật | [Kiểm thử trình duyệt Java](browser-qa/README.md), [ca chuyên biệt chưa chuyển](browser-checks/README.md) |

Không lưu ZIP, log, tệp DB hoặc kho trình duyệt vào Git. Cơ sở dữ liệu thử là tạm. Không dùng thư viện đọc thật để chạy benchmark.
