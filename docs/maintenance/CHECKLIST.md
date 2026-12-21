# Checklist duy trì

Dùng mẫu **Thay đổi Góc Tin** trong GitHub Issues khi giao việc. Mỗi thẻ có chủ sở hữu, reviewer, phạm vi và tiêu chí. PR hiển thị điều kiện nghiệm thu, thay vì bảng trạng thái riêng do script ghi đè.

| Hạng mục | Điều kiện nghiệm thu |
| --- | --- |
| QA hồi quy | JDK 21; đồng bộ RSS hai lượt không trùng; hồ sơ và migration cũ còn dữ liệu; phiên đọc, video mẫu và kết quả kiểm thử qua restart |
| Máy thành viên mới | Checkout sạch có dấu và khoảng trắng, cache Maven trắng, không có khóa; chạy offline sau lần build đầu |
| YouTube thật | Phạm vi chỉ đọc, OAuth lần đầu và kết nối lại; kiểm tra cả danh sách kênh và video thật trên phiên bản bàn giao |
| Dịch và giọng đọc thật | Dịch vụ dịch đã được duyệt; kiểm tra giọng khả dụng và nghe thực trên thiết bị khi được phép |
| Lao Động, Reddit, X | Ngoài phạm vi hiện tại; chỉ xem xét khi có nguồn chính thức, quyền và chi phí phù hợp |

Phiên cũ đã ghi QA-01 đến QA-03 trong [checkpoint lịch sử](https://github.com/hn69969669/DoAnJava/blob/8013be031b5da0e2e92668cddd9bcf2c96c4f788/Others/automation/completed.json). [Runner và hàng đợi cũ](https://github.com/hn69969669/DoAnJava/tree/8013be031b5da0e2e92668cddd9bcf2c96c4f788/Others/automation) còn trong Git để đối chiếu. Bản hiện tại không tự mở tác tử hoặc tạo checkpoint Git khi chạy kiểm thử: CI xác minh, reviewer quyết định phát hành.

## Kiểm tra phát hành tùy chọn

Mặc định Maven dùng H2 tạm và dữ liệu mẫu; không lấy RSS hoặc OAuth thật. Sau khi đóng gói JAR, nhóm có thể chạy riêng trên Windows:

```powershell
.\mvnw.cmd -DskipTests package
.\mvnw.cmd "-Dtest=ReleaseRssTest" "-Dgoctin.release.liveRss=catalog" test
.\mvnw.cmd "-Dtest=ReleaseRestartTest" "-Dgoctin.release.legacyJar=C:\ban-cu\goc-tin.jar" test
```

`catalog` kiểm tra JAR đủ bảy nguồn mà không gọi Internet; chỉ đổi thành `true` khi muốn gọi RSS công khai thật. Ca rollback luôn dùng H2 tạm. [Bộ trình duyệt Java](../../tools/browser-qa/README.md) và [benchmark](../../tools/bench/README.md) là công cụ tùy chọn, không bật theo mặc định.
