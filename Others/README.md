# Others · Phần nội bộ của Góc Tin

Không cần mở thư mục này khi giới thiệu đồ án. Phần giảng viên xem vẫn ở
[trang chính](../README.md), [mã ứng dụng](../src/main/) và [tài liệu](../docs/).
Bản nộp, log và các gói chạy lưu riêng trên máy phát triển. Mã JavaScript được kiểm tra trong `src/test/js`.

| Thư mục | Dùng khi nào |
|---|---|
| `ban-giao/` | ZIP cho nhóm và bản phát triển trước đó; không phải bản nộp giảng viên. |
| `ban-giao-huong-dan/` | Hướng dẫn cài trên máy thành viên và phiếu thử YouTube. |
| `tests/` | Mã kiểm thử Java, tài nguyên test và các bài kiểm Python của công cụ đóng gói. POM đã trỏ tới vị trí mới. |
| `kiem-thu/` | Biên bản, log và báo cáo. Maven ghi báo cáo mới vào `bao-cao-maven/`. |
| `automation/` | Tự kiểm tra ứng dụng và điều phối công việc nhóm. |
| `cong-cu/` | Công cụ xác minh gói, đóng gói và kiểm tra YouTube. |
| `tai-lieu/`, `lich-su/` | Quy trình nội bộ, ma trận kiểm thử và tài liệu lịch sử. |

Chạy lệnh từ **gốc dự án**:

```text
python Others/automation/verify.py --offline
python -B -X utf8 -m unittest discover -s Others/automation -p "test_*.py"
python -B -X utf8 -m unittest discover -s Others/tests/python -p "test_*.py"
```

ZIP dành cho nhóm vẫn là `ban-giao/ban-nhom-1885b09a5d5a/Goc-Tin-nhom-1885b09a5d5a.zip`
**tính từ trong Others**; chuyển thư mục chứ không thay nội dung ZIP. Bản build
mới từ workspace này mới sử dụng bố cục Others. Dữ liệu thật và đường dẫn
khởi chạy bản cá nhân không di dời; không chạy Maven clean ở thư mục gốc cũ.
