# Kiểm tra trình duyệt chuyên biệt

Các ca ở đây dùng Python Playwright để kiểm tra riêng launcher Windows, nhiều kích cỡ màn hình, thao tác đọc hoặc tài khoản Youtube thật khi được cho phép. Chúng **không phải phụ thuộc chạy Góc Tin**. Chỉ giữ những ca chưa có bản Java kiểm chứng tương đương. Xem [bộ Java Playwright](../browser-qa/README.md) cho các ca đã chuyển.

Chạy từ gốc repo, sau khi cài Java 21, Maven Wrapper tải đủ phụ thuộc và browser có sẵn. Tự chuẩn bị Playwright cho Python nếu cần các công cụ này:

```text
python -B -X utf8 -m unittest discover -s tools/browser-checks -p "test_*.py"
python -B -X utf8 tools/browser-checks/check_goal_windows.py
```

Ca tài khoản thật yêu cầu cờ cho phép rõ ràng và môi trường được duyệt; không dùng trong CI. Các script mặc định loại bỏ biến môi trường YouTube/dịch trước khi mở launcher.

Kiểm tra JAR, hồ sơ, rollback và RSS hiện dùng Java: `mvnw verify`; ca đọc nguồn công khai là opt-in theo [hướng dẫn duy trì](../../docs/duy-tri-du-an.md).
