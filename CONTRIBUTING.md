# Đóng góp cho Góc Tin

## Nhận việc

Dùng `Others/automation/backlog.json` làm danh sách công việc kỹ thuật. Mỗi thẻ cần có người làm, một người review khác, phạm vi file, tiêu chí nghiệm thu và liên kết PR khi có. Khi cả nhóm chuẩn bị A và B, người phụ trách A giữ `pom.xml`, Wrapper và script khởi chạy. Nếu B cần sửa các tệp đó, chốt với A trước.

| Thẻ | Phạm vi chính | Khi nào bàn giao |
| --- | --- | --- |
| SETUP-A | JDK 21, Maven Wrapper, README và lối chạy | Build được từ cache mới, khi dùng Java 17 nhận được hướng dẫn sửa. |
| SETUP-B | Profile, an toàn dữ liệu và kiểm thử hành vi | Test dùng H2 tạm, các ca demo và nâng cấp DB giữ dữ liệu đều đạt. |
| SETUP-C | CI Windows/Linux và diễn tập máy thứ hai | Hai check CI chạy, một thành viên mới tự chạy README và ghi nhận kết quả. |

Đề xuất thay đổi hành vi sản phẩm đi vào [backlog sản phẩm](docs/SAN_PHAM.md#backlog-sản-phẩm-ngoài-đợt-chuẩn-hóa). [Thiết kế kỹ thuật](docs/THIET_KE_KY_THUAT.md) chỉ nơi đặt mã và kiểm thử. [TIEN_DO.md](TIEN_DO.md) lưu kết quả nghiệm thu theo commit hoặc snapshot.

## Nhánh, kiểm thử và PR

1. Kiểm tra `git status --short --branch` trên checkout của nhóm. Lấy `main` mới nhất, tạo nhánh ngắn theo thẻ như `setup/setup-a-wrapper` và giới hạn PR ở thay đổi của thẻ.
2. Chọn JDK 21 theo [README](README.md#bắt-đầu). Chạy kiểm thử trọng điểm, rồi dùng `python Others/automation/verify.py` trên Windows hoặc `python3 Others/automation/verify.py` trên Linux. Chạy thêm `python -m unittest discover -s Others/automation -p 'test_*.py'` nếu sửa Others/automation hoặc CI.
3. Kiểm tra `git diff --check` và xem diff. Giữ khóa, DB, log và JAR build ngoài repo. Với thay đổi lược đồ, thêm migration mới và thử trên DB trắng cùng bản sao có dữ liệu trước khi gửi PR.
4. Trong PR, ghi thẻ, phạm vi, lệnh đã chạy, hệ điều hành, commit hoặc snapshot, lỗi môi trường và kết quả thực tế. Gắn PR vào thẻ. Một người khác review. Người quản trị repo kiểm tra hai job **Java 21 verify (windows-latest)** và **Java 21 verify (ubuntu-latest)** trước khi merge và cấu hình required checks nếu có quyền.
5. Ghi bằng chứng nghiệm thu vào `TIEN_DO.md`. Khi cần quay lại, dừng triển khai và tạo PR hoàn tác commit gây lỗi từ bản đã qua CI. Với snapshot không có Git, khôi phục các tệp đã sửa từ snapshot trước. Giữ DB của thành viên và migration đã áp dụng khi quay lại; dùng bản sao DB nếu cần thử tương thích.

## Diễn tập độc lập

Một thành viên khác nhận checkout sạch, cài JDK 21 và tự làm theo README. Dùng git checkout đặt trong đường dẫn có dấu và khoảng trắng, cache Maven mới và không cấp khóa API. Sau lần build đầu, chạy JAR demo khi ngắt kết nối Internet. Bắt đầu tính giờ từ khi mở README tới lúc trang demo hiển thị và nhập được dữ liệu mẫu.

Ghi vào `TIEN_DO.md` người chạy, máy và hệ điều hành, commit hoặc snapshot, lệnh, thời gian, bước vướng, lỗi quan sát được và thay đổi tài liệu đã thử lại. Giữ mục này ở trạng thái chờ cho đến khi có lượt chạy của thành viên khác.

## Bàn giao V10

Nhóm ba người có thể chia nguồn và sao lưu, đọc và dịch, video và OAuth. Nhóm bốn người giao sao lưu, dịch và tích hợp cho người thứ tư. Mỗi phần có người khác kiểm tra chéo theo [ma trận](Others/tai-lieu/MA_TRAN_KIEM_THU.md). Khi bàn giao ghi rõ người chạy và người rà, commit cùng thay đổi chưa commit, SHA-256 JAR, hồ sơ tạm, lệnh và bằng chứng. Đổi JAR thì kiểm tra lại các luồng liên quan và hai lượt cuối. Xem [biên bản](Others/kiem-thu/goal/7c/NGHIEM_THU.md) trước khi báo kết quả cho nhóm.
