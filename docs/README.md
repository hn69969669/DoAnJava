# Tài liệu Góc Tin

| Bạn muốn làm gì? | Đọc trước |
| --- | --- |
| Cài JDK, build, chọn hồ sơ và dùng thư viện cũ | [Hướng dẫn chạy](chay-goc-tin.md) |
| Hiểu bài toán và phạm vi thực tế | [Sản phẩm](SAN_PHAM.md), [nguồn dữ liệu](NGUON_DU_LIEU.md) |
| Hiểu kiến trúc, DB và trách nhiệm các package | [Thiết kế kỹ thuật](THIET_KE_KY_THUAT.md), [sao lưu và khôi phục](THIET_KE_SAO_LUU_KHOI_PHUC.md) |
| Từ màn hình tìm tới template, route và Java | [Đọc mã nguồn](doc-ma-nguon.md), [lộ trình học](HUONG_DAN_HOC.md) |
| Chuẩn bị trình bày trước giảng viên | [Kịch bản bảo vệ](ban-giao/KICH_BAN_BAO_VE.md), [phiếu diễn tập](ban-giao/PHIEU_DIEN_TAP.md) |
| Nhận việc, review và kiểm thử trước khi merge | [Đóng góp](../CONTRIBUTING.md), [quy trình duy trì](duy-tri-du-an.md) |
| Tra kết quả một lần bàn giao trước | [Tiến độ](../TIEN_DO.md) |

## Tìm mã theo trách nhiệm

| Việc sửa | Điểm bắt đầu |
| --- | --- |
| Theo dõi báo, đọc RSS, lịch đồng bộ | `source/`: `SourceController`, `FeedSync`, `RssReader` |
| Bản tin, từ khóa, trạng thái đọc và lưu | `reader/`: `ReaderController`, `ReaderFeed`, `ReaderRules` |
| Giới hạn, xem trước và tiến độ phiên đọc | `session/`: `SessionController`, `ReadingSessions` |
| Kết nối Google, video, lưu hoặc ẩn video | `video/`, tích hợp bên ngoài trong `video/youtube/` |
| Dịch trích đoạn và sao lưu | `translation/`, `backup/` |
| Màu, bố cục và tương tác bàn phím/trình duyệt | `templates/` và `static/` dưới `src/main/resources/` |
| Thay lược đồ | migration mới trong `src/main/resources/db/migration/` |

Luồng thông thường là **request → controller → service → repository hoặc adapter → model → Thymeleaf**. Khi sửa hành vi, đặt kiểm thử cạnh package tính năng trong `src/test/java`. Kiểm thử JS chỉ cho phần thật sự chạy trong trình duyệt.
