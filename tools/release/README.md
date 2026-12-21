# Công cụ đóng gói Góc Tin

Cần **JDK 21**. Dùng Maven Wrapper để tạo và kiểm tra JAR. Dùng Java 21 trực tiếp cho thao tác đóng gói, không cần Python hay cài thêm thư viện.

## Tạo gói bàn giao

Lấy một bản sao nguồn sạch, giữ cả kiểm thử, rồi chạy `./mvnw verify` (PowerShell: `.mvnw.cmd verify`). Không thay đổi mã nguồn sau khi kiểm thử. Khi dùng chính cây đã build làm đầu vào, từ thư mục dự án:

```powershell
java src/test/java/vn/goctin/tooling/DongGoiNhom.java make --root . --stage . --output-dir ban-giao
```

Cũng có thể dùng bản sao đã build riêng bằng `--stage <thư-mục>`. Công cụ đối chiếu tên và nội dung tệp build, JAR và `target/classes`, sau đó mới tạo ZIP. Không dùng bản đóng gói này để sao lưu cơ sở dữ liệu hay thiết lập riêng.

## Kiểm tra gói nhận được

```powershell
java src/test/java/vn/goctin/tooling/DongGoiNhom.java check <goi.zip> --sha256 <ma-nguoi-gui>
```

Có thể bỏ `--sha256` để kiểm tra manifest nội bộ. Dùng một bản công cụ tin cậy đã có; không chạy một công cụ vừa lấy từ gói chưa xác minh. Công cụ đọc kiểm tra mà không giải nén vào workspace. ZIP cũ chỉ được kiểm tra như dữ liệu, không chạy Python trong ZIP.

Khi đã kiểm tra xong, đọc `BAT_DAU.md`. Bản chạy có JAR, launcher, hướng dẫn và thư mục `source/`. Nguồn kiểm tra nằm trong `src/test/java/vn/goctin/tooling/`, không thêm vào JAR ứng dụng.

## Đối chiếu snapshot phát hành cũ

Nếu bộ bàn giao có hai danh sách `SHA256SUMS.txt` và `SNAPSHOT_FILES_SHA256.txt`, dùng:

```powershell
java src/test/java/vn/goctin/tooling/DongGoiNhom.java compare <thu-muc-snapshot> <thu-muc-ma-nguon>
```

Lệnh trả 1 nếu JAR hoặc mã nguồn thiếu/lệch, hay thấy tệp build thừa. Không sửa snapshot.


## Tiện ích YouTube cũ đã ngừng dùng

`kiem_tra_youtube.py` (M4 kênh công khai) và `mo_kenh_dang_ky.py` / `youtube_oauth_local.py` (lối Python chuyển tiếp) chỉ còn trong lịch sử Git tại `8013be0`. Không chuyển lệnh nhập Channel ID công khai thành điều kiện để đọc đăng ký. Bản hiện tại dùng launcher Java và trang **Video → Kênh đã đăng ký** theo [hướng dẫn](../../docs/chay-goc-tin.md).

Các ca được duy trì dưới JUnit: YouTubeConnectionFlowTest (HTTP callback), YouTubeEnrollmentTest (OAuth chỉ đọc, từ chối callback trạng thái sai), WindowsOAuthVaultTest (kho lưu quyền Windows bằng dữ liệu mẫu), YouTubeSyncTest và VideoLibraryTest (đồng bộ, ID, phân trang); DemoReadingWorkflowTest (fixture offline). M4 live chỉ đánh dấu khi đã kiểm tra tài khoản thật trên đúng bản phát hành.
