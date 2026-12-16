# Chạy Góc Tin và lấy nội dung thật

## 1. Mở ứng dụng từ mã nguồn

Cài **JDK 21** và mở terminal tại thư mục có `pom.xml`. Maven Wrapper tải công cụ và thư viện cần thiết ở lần build đầu; không cần cài Maven hoặc H2 riêng. Trên Windows PowerShell:

```powershell
.\mvnw.cmd -v
.\mvnw.cmd verify
java -jar target/goc-tin-0.1.0-SNAPSHOT.jar --app.sync.scheduled-enabled=true --app.youtube.public-sync-enabled=true
```

Trên Linux/macOS, thay hai lệnh Wrapper bằng `sh ./mvnw -v` và `sh ./mvnw verify`. Nếu Wrapper báo phiên bản khác Java 21, đặt `JAVA_HOME` và thêm thư mục `bin` của JDK 21 vào đầu `PATH` trong terminal đang dùng.

Đợi ứng dụng khởi động rồi mở [http://127.0.0.1:8080](http://127.0.0.1:8080) và chọn **Hướng dẫn**. Nếu cổng bận, nối `--server.port=8081` vào lệnh Java và mở cổng 8081. Để terminal mở trong lúc dùng; nhấn Ctrl+C để dừng. Bản chạy từ nguồn lưu tin thật vào thư mục `data/` ngay tại thư mục làm việc; đổi cổng không xóa dữ liệu.

**Bộ chạy Windows x64 phát riêng (tùy chọn):** Nếu đã nhận bộ chạy, mở `chay-goc-tin.cmd` trong bộ đó; có thể dùng `.\chay-goc-tin.cmd 8081` để đổi cổng. Không tải kèm JDK/JAR trên GitHub. Bộ chạy giữ DB ở `%LOCALAPPDATA%\GocTin-Portable\normal\data`, tách khỏi bản chạy từ nguồn. Không chạy hai tiến trình cùng ghi vào một thư viện.

## 2. Bắt đầu đọc báo

- Bấm **Theo dõi 4 báo và tải tin** trên Bản tin, hoặc chọn từng nguồn ở **Nguồn** rồi bấm **Đồng bộ các nguồn theo dõi**. Chờ trạng thái hoàn tất. [Danh sách nguồn RSS](../src/main/resources/source-catalog.yml) ghi địa chỉ từng báo. Tin chỉ đến từ nguồn đang theo dõi.
- Khi đã theo dõi nguồn, bấm **Cập nhật RSS ngay** trên **Bản tin** để đồng bộ ngay. Trong **Nguồn**, mở **Cập nhật RSS tự động**, chọn **Tắt** hoặc 5, 10, 15, 30, 60 hay 120 phút, rồi bấm **Lưu chu kỳ**. Mặc định 30 phút khi lịch được bật; không phải cập nhật tức thì và không đồng bộ khi ứng dụng đã đóng. Nếu một báo báo lỗi, xem chi tiết trong **Nguồn** và thử lại riêng báo đó. Bài đã tải không bị xóa vì một lần cập nhật lỗi.
- Dùng **Bộ lọc** để nhập mỗi dòng một cụm muốn xem hoặc loại. Sau khi lưu, kiểm tra hai danh sách từ khóa đã lưu. Thêm gợi ý hoặc chỉnh ô nhập chưa làm đổi bộ lọc nếu chưa lưu. Ô tìm trên **Bản tin** tìm trong các nguồn đang theo dõi và theo bộ lọc hiện tại. **Đọc sau** tách khỏi đánh dấu đã đọc. **Phiên đọc** giữ danh sách đã chọn lúc bắt đầu.

## 3. Cài khóa YouTube cho kênh công khai

1. Mở [Google Cloud Console](https://console.cloud.google.com/) và chọn dự án ở đầu trang. Nếu chưa có, mở [New project](https://console.cloud.google.com/projectcreate), đặt tên, bấm **Create** rồi chọn lại dự án vừa tạo. Khóa sẽ dùng quota của dự án này.
2. Trong đúng dự án, mở [YouTube Data API v3](https://console.cloud.google.com/apis/library/youtube.googleapis.com) ở **APIs & Services → Library**, chọn **Enable**.
3. Mở [Credentials](https://console.cloud.google.com/apis/credentials), chọn **Create credentials → API key**. Ở **API restrictions**, chọn **Restrict key**, chỉ giữ **YouTube Data API v3** rồi lưu. Nếu đã có khóa, mở khóa đó để chỉnh giới hạn. Xem [các bước chính thức](https://docs.cloud.google.com/docs/authentication/api-keys).
4. Trong **Video → Khóa API YouTube**, mở **Cách tạo và giới hạn khóa API** nếu cần nhắc lại các bước. Dán khóa, bấm **Lưu khóa**. Lưu chưa gọi Google. Nhập **Channel ID công khai** bắt đầu bằng `UC` (ví dụ `UC_x5XG1OV2P6uZZ5FSM9Ttw`), không nhập `@handle` hay URL, rồi bấm **Đồng bộ kênh** để thử. Nếu bị từ chối, kiểm tra đúng dự án đã bật API, giới hạn khóa và quota. Có thể bấm **Thay khóa** hoặc **Xóa khóa khỏi máy**.

Xem thẻ tại **Video đã đồng bộ**. Với lệnh ở trên hoặc bộ chạy phát riêng, Góc Tin thử cập nhật các kênh đã thêm khoảng 30 phút một lần, chỉ khi có khóa và ứng dụng còn mở. Có thể bấm **Cập nhật kênh**; nếu trạng thái báo chờ hoặc vượt quota, đợi đến lượt sau. Một số video không cho nhúng; có thể mở liên kết YouTube. Nếu đã có liên kết một video, **Mở liên kết YouTube** không cần đồng bộ kênh hoặc nhập khóa.

**An toàn:** khóa nhập trong app là tệp cục bộ ngoài repo, được bảo vệ bằng quyền tài khoản hệ điều hành chứ không mã hóa; không nằm trong gói sao lưu đọc tin. Không gửi khóa qua chat, ảnh chụp hay Git. Nếu đã đặt `YOUTUBE_API_KEY` trong môi trường, ứng dụng dùng khóa đó trước và không cho thay ngay trong giao diện. Xóa khóa cục bộ không thu hồi khóa trên Google.

**Kênh bạn đã đăng ký:** khóa API chỉ đọc dữ liệu công khai, không kết nối tài khoản. Mục **Dành cho bạn** yêu cầu thiết lập OAuth chỉ đọc riêng. Sau khi bật, ứng dụng kiểm tra danh sách đăng ký khoảng 15 phút một lần khi đang chạy. Tự đăng ký hoặc hủy đăng ký trên YouTube; thao tác không thay đổi các kênh nhập tay. Bộ chạy không kèm token hay cấu hình của một tài khoản Google.

## 4. Mở lại nội dung và đổi giao diện

- Trong **Lịch sử**, mở lại bài hoặc video đã xem trong Góc Tin. Có thể tiếp tục khi còn vị trí đã lưu và trình phát hỗ trợ. Tab YouTube bên ngoài app không ghi tiến độ vào đây.
- Lịch sử nằm trong trình duyệt, tách theo địa chỉ/cổng, chế độ và thư viện. Không nằm trong H2 hoặc gói sao lưu. Đổi trình duyệt, đổi cổng hoặc xóa dữ liệu trang có thể làm lịch sử cũ không hiện; đổi cổng không xóa dữ liệu đọc trong H2.
- Chọn **Giao diện** trên thanh điều hướng để tùy chỉnh cách hiển thị. Nếu không có JavaScript, giao diện mặc định vẫn đọc được.

## 5. Chế độ mẫu để học hoặc trình diễn không mạng

```text
java -jar target/goc-tin-0.1.0-SNAPSHOT.jar --spring.profiles.active=demo --server.port=8081
```

Sau khi build, dùng lệnh trên và mở địa chỉ cổng 8081. Chế độ này không gọi báo hoặc YouTube thật, lưu DB tách biệt với tin thật. Nếu đã nhận bộ chạy riêng, lệnh tương đương là `.\chay-goc-tin.cmd 8081 --mau`.

- Đồng bộ hai nguồn mẫu. Bản tin có bốn bài, đồng bộ lần nữa vẫn bốn. Bài **Thực hành Java với dữ liệu RSS** chỉ hiện một lần và có dấu vết từ hai nguồn.
- Trong **Bộ lọc**, nhập `Java` ở ô muốn xem và `khuyến mãi` ở ô loại trừ. Thử lưu bài phù hợp vào **Đọc sau**. Xóa hai từ khóa rồi bắt đầu một phiên 5 bài để quan sát tiến độ với số bài thực có.
- Trong **Video**, bấm **Nạp video mô phỏng** để thấy hai thẻ mẫu. Không có phát video thật hay gọi khóa API.

## Chia sẻ mã nguồn hoặc bộ chạy

GitHub nhận mã nguồn. Nếu chia sẻ bộ chạy Windows riêng, giữ `chay-goc-tin.cmd` và cả thư mục `ung-dung/windows-x64/` đúng vị trí. Giữ `THIRD_PARTY.md`, `OPENJDK-RELEASE.txt` và `java-21-runtime/legal/` trong thư mục bộ chạy; xem thông báo phân phối để cung cấp mã nguồn OpenJDK tương ứng.

Không đưa `target/`, `data/`, cache, khóa YouTube hay cấu hình OAuth vào Git. JAR kèm bộ chạy là bản đã đóng gói; sửa Java thì dùng [lệnh build](../README.md#chạy-từ-mã-nguồn) và tự thử JAR trong `target/` trước khi thay bộ chạy.
