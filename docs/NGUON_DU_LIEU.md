# Nguồn và cách tích hợp

Bản hợp nhất 19/12 đã thử bốn RSS trên H2 tạm. Xem [bài mẫu và số đoạn](../Others/kiem-thu/goal/subscriptions/live1901.txt). Chế độ personal đọc kênh đăng ký theo lô tối đa 10 kênh, chỉ đối chiếu khi danh sách đầy đủ. Cả thường và cá nhân đều có thể dùng cùng kết nối Google chỉ đọc của tài khoản Windows khi chạy tại 127.0.0.1. Demo và test không dùng kho quyền Windows. H2 và lựa chọn Xem sau, Đã ẩn tách theo hồ sơ. Xem [lần kiểm tra trên bản 7c trước khi đổi phạm vi](../Others/kiem-thu/goal/7c/NGHIEM_THU.md). [Thiết lập](ban-giao/HUONG_DAN_HOP_NHAT.md).

Đối chiếu danh mục và tài liệu chính thức ngày 09/12/2026. Các mục RSS đã có đường dẫn từ nhà xuất bản. Việc HTTP trả XML đúng, parser đọc được và dữ liệu mới xuất hiện cần được xác minh trong lúc triển khai.

| Nguồn | Mục theo dõi và dữ liệu dùng | Trạng thái đề xuất |
|---|---|---|
| VnExpress | RSS Khoa học công nghệ | Ứng viên M1 |
| Thanh Niên | RSS Công nghệ | Ứng viên M1 |
| Dân trí | RSS Công nghệ | Ứng viên M1 |
| Nhân Dân | RSS Khoa học – Công nghệ | Ứng viên M1 |
| Lao Động | Báo Lao Động tại laodong.vn | Đang khảo sát. Chưa xác minh feed chính thức. |
| YouTube | Danh sách đăng ký của tài khoản đã kết nối, video qua uploads playlist | OAuth chỉ đọc. Luồng kênh công khai M4 chỉ dành cho kiểm thử riêng. |
| Reddit | Một subreddit, danh sách bài mới | M5, cần quyền truy cập và OAuth |
| X | Một tài khoản công khai, bài mới theo mốc | M5, cần quyền truy cập và dự toán chi phí |

## Báo điện tử

`src/main/resources/source-catalog.yml` giữ URL cụ thể. Dùng một adapter RSS và ghi nguồn trên từng thẻ. Lấy tiêu đề, trích đoạn nếu có, ngày đăng và URL gốc. Tôn trọng phạm vi dữ liệu, ghi nguồn và điều kiện mà từng báo công bố khi demo hoặc triển khai.

- [VnExpress RSS](https://vnexpress.net/rss)
- [Báo Thanh Niên RSS](https://thanhnien.vn/rss.html)
- [Báo Dân trí RSS](https://dantri.com.vn/rss.htm)
- [Báo Nhân Dân RSS](https://nhandan.vn/rss.html)

Với một nguồn mới, kiểm tra feed được công bố chính thức, mã HTTP, kiểu nội dung, parser, số mục, dữ liệu tiếng Việt, URL bài và định danh. Lưu lại thời điểm thử và kết quả dùng thực tế trong TIEN_DO.md. Nguồn lỗi hiển thị trạng thái rõ và giữ nội dung đã lưu nếu còn khả dụng. Lao Động chỉ chuyển sang phạm vi tích hợp khi có phương án hợp lệ và chạy thử được.

## YouTube

Chế độ thường và cá nhân lấy kênh từ subscriptions.list với mine=true và kiểm tra đủ trang. Với từng mã kênh nhận được, gọi `channels.list` với `part=contentDetails`, lưu `relatedPlaylists.uploads`, rồi lấy mục bằng `playlistItems.list`. Định danh bằng video ID. Nếu cần thời lượng hoặc trạng thái, dùng `videos.list` theo nhóm ID. Hiển thị metadata, mở video gốc hoặc player chính thức theo thao tác người dùng. Nếu gọi API, lập lịch làm mới hoặc gỡ metadata theo chính sách và theo dõi quota của project.

- [Lấy video đã đăng của một kênh](https://developers.google.com/youtube/data/guides/implementation/videos)
- [Quota theo phương thức](https://developers.google.com/youtube/data/determine_quota_cost)
- [Chính sách dành cho nhà phát triển YouTube](https://developers.google.com/youtube/terms/developer-policies)

## Reddit

Thực hiện qua Data API khi được Reddit chấp thuận. Dùng OAuth và User-Agent mô tả ứng dụng. Giữ permalink thảo luận riêng với liên kết bên ngoài. Có quy trình làm mới và gỡ nội dung đã bị xóa. Trước khi được cấp quyền, nhóm vẫn có thể trình diễn luồng chính với RSS và dữ liệu tự tạo được ghi nhãn.

- [Responsible Builder Policy](https://support.reddithelp.com/hc/en-us/articles/42728983564564-Responsible-Builder-Policy)
- [Reddit Data API Wiki](https://support.reddithelp.com/hc/en-us/articles/16160319875092-Reddit-Data-API-Wiki)

## X

Theo dõi một tài khoản công khai cụ thể. API tính phí theo lượng sử dụng, nên đặt ngân sách, kiểm tra giá trong Developer Console, giới hạn số tài khoản và dùng mốc bài mới. Nếu lưu bản sao, xử lý bài sửa, mất quyền truy cập hoặc bị xóa theo chính sách.

- [X API timelines](https://docs.x.com/x-api/posts/timelines/introduction)
- [X API pricing](https://docs.x.com/x-api/getting-started/pricing)
- [X Developer Policy](https://docs.x.com/developer-terms/policy)


## Tình trạng bàn giao M4–M5

YouTube đã đồng bộ thật và đồng bộ lặp kênh Google for Developers ngày 10/12/2026. Các ca gỡ video chuyển riêng tư và API lỗi đã được thử bằng stub. Bản nộp yêu cầu xác nhận lại M4 theo [kịch bản bàn giao](BAN_GIAO_2026-12-17.md#m4--youtube-live). Với Lao Động, Reddit và X, xem [biên bản M5](../Others/tai-lieu/NGHIEM_THU_M5.md). Cả ba đang tắt trong ứng dụng.

## Danh mục bổ sung

Xem `source-catalog.yml` cho NASA, NIST và NOAA. Ba nguồn này được chọn riêng trong Nguồn. Nút theo dõi bốn báo vẫn chỉ lấy các nguồn tiếng Việt. Kiểm thử chạy bằng fixture. Cần xác minh từng nguồn trực tuyến trước khi kết luận khả dụng.
