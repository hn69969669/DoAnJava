# Góc Tin hợp nhất · 20/12/2026

Mở **CHAY_HO_SO.cmd** trên Windows. Chọn D, T hoặc C rồi nhập tên hồ sơ. Nhấn Enter để dùng `mac-dinh`. Giữ cửa sổ lệnh mở, trình duyệt tự mở khi ứng dụng sẵn sàng. Nhấn Ctrl+C để dừng.

| Mở nhanh với hồ sơ mặc định | Địa chỉ | Dùng để |
|---|---|---|
| CHAY_DEMO.cmd | http://127.0.0.1:8080 | Thử hai nguồn mẫu và video mô phỏng, dùng ngoại tuyến |
| CHAY_THUONG.cmd | http://127.0.0.1:8080 | Đọc RSS thật, thêm kênh công khai khi đã cấu hình khóa |
| MO_GOC_TIN_CA_NHAN.cmd | http://127.0.0.1:8096 | Đọc báo và tùy chọn kết nối Google chỉ đọc |

Cần Java 21. Lối mở tự tìm Microsoft OpenJDK 21 trong thư mục cài cho người dùng nếu Java mặc định hoặc JAVA_HOME không phải Java 21. Nếu máy có nhiều Java, mở PowerShell trong thư mục này, đặt `$env:JAVA_HOME` trỏ tới thư mục JDK 21 và thêm `$env:Path = "$env:JAVA_HOME\bin;$env:Path"`. Đổi cổng bằng `$env:SERVER_PORT = '8081'` rồi chạy `.\CHAY_HO_SO.cmd`. Trên Linux có thể chạy `java -jar goc-tin-0.1.0-SNAPSHOT.jar --spring.profiles.active=demo --app.library=hoc-tap`. Dùng normal hoặc personal để đổi chế độ.

**Trên máy Windows đã kết nối từ bản trước**, mở MO_YOUTUBE_DA_KET_NOI.cmd để dùng quyền chỉ đọc có sẵn với hồ sơ youtube-ca-nhan và H2 mới. Ưu tiên kết nối v2 cùng tên nếu có. Lối này không sao chép vault hay dữ liệu đọc cũ. Nếu không có kết nối, bạn vẫn đọc báo được. Lối MO_GOC_TIN_CA_NHAN.cmd trong thư mục phát hành dùng hồ sơ mac-dinh riêng.

## Đọc thử trong vài phút

1. Trong Demo, mở **Nguồn**, theo dõi hai nguồn và đồng bộ. **Bản tin** có bốn bài, gồm một bài từ cả hai nguồn. Chọn Kết hợp, Chỉ đọc hoặc Chỉ xem. Nút Aa đổi phông và cỡ chữ.
2. Ở **Bộ lọc**, nhập Java vào Muốn xem và khuyến mãi vào Loại trừ. Bản tin còn một bài. Tìm trên Bản tin chỉ xét kết quả đã lọc. **Tìm bài cũ** tìm cả bài ngoài bộ lọc hoặc từ nguồn đã bỏ, hỗ trợ gõ không dấu.
3. Vào **Phiên đọc**, đổi Java thành JavaScript và bấm Xem trước. Chọn nguồn, gợi ý chủ đề hoặc nhập mỗi cụm một dòng. Xóa cả hai ô để lấy mọi bài chưa đọc từ các nguồn đã chọn. Chọn 1–20 bài. Khi bắt đầu, hệ thống xét lại nguồn và trạng thái đọc rồi chốt thứ tự. Bản tin vẫn giữ Java.
4. Chọn Đã đọc, Để đọc sau hoặc Bỏ qua. **Đọc sau** giữ bài đã lưu độc lập với trạng thái đọc. Rời trang rồi vào lại để tiếp tục. Kết thúc sớm nếu muốn tạo phiên khác.
5. **Video** tách các kênh thêm tay khỏi danh sách đăng ký. Cần YOUTUBE_API_KEY để đồng bộ kênh công khai trong chế độ thật. Video bị hạn chế có liên kết xem trên YouTube. Tự phát tiếp mặc định tắt.

## Hồ sơ và sao lưu

Tên dài 1–32 ký tự, bắt đầu bằng chữ thường hoặc số và chỉ chứa a–z, 0–9, dấu gạch ngang hoặc gạch dưới. H2 nằm dưới `%USERPROFILE%\GocTin\v2\<chế độ>\library-<tên>`. Lần đầu dùng thư viện mới. Mở lại đúng tên và chế độ để tiếp tục. Cỡ chữ, Xem sau và Đã ẩn phụ thuộc trình duyệt, địa chỉ và cổng. Mỗi chế độ có không gian lưu riêng.

**Sao lưu** xuất ZIP chưa mã hóa theo yêu cầu, tối đa 16 MiB dữ liệu trước nén. Gói chứa tin RSS và URL ảnh, nguồn, bộ lọc, trạng thái, phiên và mã kênh thủ công. Không có mật khẩu, nội dung ảnh, video, quyền Google hay tùy chọn trình duyệt. Nhập gói cùng chế độ để tạo H2 thử. Mở PowerShell ngay tại thư mục JAR bằng Java 21, bỏ biến APP_LIBRARY nếu có trong cửa sổ đó, dùng nguyên lệnh hiển thị và truy cập http://127.0.0.1:8097. Kiểm tra nguồn thiếu, bài và phiên. Bản thử không tự thay thế thư viện chính.

## Thiết lập trên Bản tin

Chọn **Thiết lập** để mở lại phần hướng dẫn lần đầu. Dùng **Giao diện** để chọn sáng, tối, giấy ấm hoặc theo hệ thống. **Aa** đổi cỡ và phông chữ. **Lịch sử** giữ vị trí đọc và xem trong trình duyệt hiện tại.

Mở **Nhập khóa API** nếu cần theo dõi riêng một kênh công khai. Muốn đọc danh sách đăng ký thì chọn **Kết nối Google** và làm theo [hướng dẫn](../chay-goc-tin.md). Windows bảo vệ quyền Google bằng DPAPI. Tài khoản hệ điều hành dùng chung kết nối cho hồ sơ cá nhân và thường. Khi muốn mở thư viện portable cũ, chạy `chay-goc-tin.cmd` ở gốc dự án. Giữ cùng địa chỉ, cổng và trình duyệt để thấy lịch sử trước đây.
