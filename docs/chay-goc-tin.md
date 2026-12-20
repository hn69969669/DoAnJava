# Chạy Góc Tin và lấy nội dung thật

## 1. Mở ứng dụng từ mã nguồn

Cài **JDK 21** và mở terminal tại thư mục có `pom.xml`. Maven Wrapper tải công cụ và thư viện cần thiết ở lần build đầu; không cần cài Maven hoặc H2 riêng. Trên Windows PowerShell:

```powershell
.\mvnw.cmd -v
.\mvnw.cmd verify
java -jar target/goc-tin-0.1.0-SNAPSHOT.jar --app.sync.scheduled-enabled=true
```

Trên Linux/macOS, thay hai lệnh Wrapper bằng `sh ./mvnw -v` và `sh ./mvnw verify`. Nếu Wrapper báo phiên bản khác Java 21, đặt `JAVA_HOME` và thêm thư mục `bin` của JDK 21 vào đầu `PATH` trong terminal đang dùng.

Đợi ứng dụng khởi động rồi mở [http://127.0.0.1:8080](http://127.0.0.1:8080) và chọn **Hướng dẫn**. Nếu cổng bận, nối `--server.port=8081` vào lệnh Java và mở cổng 8081. Để terminal mở trong lúc dùng; nhấn Ctrl+C để dừng. Bản chạy từ nguồn lưu tin thật vào thư mục `~/GocTin/v2/normal/library-mac-dinh`; đổi cổng không xóa dữ liệu.

**Thư viện Windows cũ.** Mở `chay-goc-tin.cmd` ở gốc dự án sau khi build, có thể dùng `.\chay-goc-tin.cmd 8081` để đổi cổng. Không tải kèm JDK/JAR trên GitHub. Bộ chạy giữ DB ở `%LOCALAPPDATA%\GocTin-Portable\normal\data`, tách khỏi bản chạy từ nguồn. Không chạy hai tiến trình cùng ghi vào một thư viện.

## 2. Bắt đầu đọc báo

- Bấm **Theo dõi 4 báo và tải tin** trên Bản tin, hoặc chọn từng nguồn ở **Nguồn** rồi bấm **Đồng bộ các nguồn theo dõi**. Chờ trạng thái hoàn tất. [Danh sách nguồn RSS](../src/main/resources/source-catalog.yml) ghi địa chỉ từng báo. Tin chỉ đến từ nguồn đang theo dõi.
- Khi đã theo dõi nguồn, bấm **Cập nhật RSS ngay** trên **Bản tin** để đồng bộ ngay. Trong **Nguồn**, mở **Cập nhật RSS tự động**, chọn **Tắt** hoặc 5, 10, 15, 30, 60 hay 120 phút, rồi bấm **Lưu chu kỳ**. Mặc định 30 phút khi lịch được bật; không phải cập nhật tức thì và không đồng bộ khi ứng dụng đã đóng. Nếu một báo báo lỗi, xem chi tiết trong **Nguồn** và thử lại riêng báo đó. Bài đã tải không bị xóa vì một lần cập nhật lỗi.
- Dùng **Bộ lọc** để nhập mỗi dòng một cụm muốn xem hoặc loại. Chọn áp dụng cho bài báo RSS, video YouTube hoặc cả hai. RSS khớp theo tiêu đề và trích đoạn; YouTube khớp theo tiêu đề và tên kênh trong danh sách video đã đồng bộ. Mục **Chỉ bài khớp từ loại trừ** xem thử bài RSS và nêu lý do. Khi chọn chỉ YouTube, xem kết quả trong **Video**; bộ lọc không hủy đăng ký kênh và không xóa lịch sử. Thêm gợi ý hoặc chỉnh ô nhập chưa làm đổi bộ lọc nếu chưa lưu. Ô tìm trên **Bản tin** tìm trong các nguồn đang theo dõi và theo bộ lọc hiện tại. **Đọc sau** tách khỏi đánh dấu đã đọc. **Phiên đọc** giữ danh sách đã chọn lúc bắt đầu.


### Đọc báo tiếng Anh, dịch và nghe

1. Vào **Nguồn**, theo dõi các nguồn có nhãn tiếng Anh: [NASA](https://www.nasa.gov/rss-feeds/) về không gian, [NIST](https://www.nist.gov/coo/nist-rss-feeds) về khoa học và công nghệ, hoặc [NOAA](https://www.noaa.gov/rss-feeds) về khí hậu và đại dương. Bấm **Đồng bộ các nguồn theo dõi**. Nút **Theo dõi 4 báo và tải tin** vẫn chỉ bật bốn báo tiếng Việt.
2. Mở **Đọc tại đây** trên một bài tiếng Anh. Chọn **Tiếng Anh**, **Tiếng Việt** hoặc **Song ngữ**. Góc Tin chỉ dịch tiêu đề và đoạn tóm tắt nhận được qua RSS, không tải toàn văn trang báo. Bấm liên kết nguồn để đọc bài đầy đủ. Bản dịch máy có thể dịch sai tên riêng hoặc sắc thái.
3. Bấm nút **Nghe** của ngôn ngữ bạn muốn, rồi dùng **Dừng** khi cần. Giọng do trình duyệt hoặc hệ điều hành cung cấp. Nếu không có giọng phù hợp, dùng một trình duyệt hoặc thiết bị có giọng tiếng Anh/tiếng Việt. Không cần khóa API để nghe phần văn bản đã hiển thị.

**Bật dịch bằng Google Cloud Translation Basic** (tùy chọn, mặc định tắt):

1. Chọn một dự án trong [Google Cloud Console](https://console.cloud.google.com/) và bật [Cloud Translation API](https://console.cloud.google.com/apis/library/translate.googleapis.com). Google yêu cầu thiết lập billing. Kiểm tra [chi phí và giới hạn sử dụng](https://docs.cloud.google.com/translate/docs/setup#set_usage_quotas) trước khi dùng; không dùng khóa YouTube cho dịch.
2. Mở [Credentials](https://console.cloud.google.com/apis/credentials) → **Create credentials → API key**, giới hạn khóa chỉ cho **Cloud Translation API**. Không gửi khóa qua chat, chụp ảnh hay lưu vào repo.
3. Dừng phiên Góc Tin cũ. Trong PowerShell tại thư mục Góc Tin, nhập lệnh sau. Khóa được hỏi riêng, không xuất hiện trong dòng lệnh:

```powershell
$env:GOCTIN_TRANSLATION_ENABLED = 'true'
$env:GOCTIN_TRANSLATION_PROVIDER = 'google'
$secret = Read-Host 'Khoa Cloud Translation API' -AsSecureString
$env:GOCTIN_TRANSLATION_GOOGLE_API_KEY = [System.Net.NetworkCredential]::new('', $secret).Password
.\chay-goc-tin.cmd
```

Nếu chạy thẳng từ mã nguồn, thay dòng cuối bằng lệnh `java -jar` ở mục 1. Khi dừng ứng dụng, đóng terminal hoặc dùng `Remove-Item Env:GOCTIN_TRANSLATION_GOOGLE_API_KEY` để gỡ khóa khỏi phiên; không đưa khóa trực tiếp vào dòng lệnh Java. Trên Linux/macOS, đặt cùng các biến môi trường trong phiên terminal chạy ứng dụng.

**Dùng LibreTranslate của bạn:** đặt `GOCTIN_TRANSLATION_ENABLED=true`, `GOCTIN_TRANSLATION_PROVIDER=libretranslate`, `GOCTIN_TRANSLATION_LIBRE_URL` là URL kết thúc bằng `/translate`, và `GOCTIN_TRANSLATION_LIBRE_API_KEY` nếu dịch vụ yêu cầu. Chỉ dùng một máy chủ bạn tin cậy và xác nhận nó có mô hình hỗ trợ Anh → Việt; HTTPS bắt buộc trừ địa chỉ loopback cục bộ. Ví dụ với máy chủ cài trên cùng máy: `http://127.0.0.1:5000/translate`. Không có máy chủ dịch đi kèm Góc Tin.

Ứng dụng chỉ gửi tiêu đề và trích đoạn của bài bạn chủ động yêu cầu dịch tới dịch vụ đã bật. Đồng bộ RSS không gửi nội dung đi dịch. Góc Tin giới hạn số yêu cầu dịch gửi đi trong phiên chạy; với Google, vẫn đặt quota trong dự án để kiểm soát chi phí kể cả khi khởi động lại ứng dụng. Không cấu hình dịch, hết quota hoặc mất mạng vẫn xem được nguyên văn. Chế độ mẫu không gửi yêu cầu ra dịch vụ dịch.

## 3. YouTube

### Xem video từ các kênh bạn đã đăng ký

Mở [Video → Kênh đã đăng ký](http://127.0.0.1:8080/videos#youtube-personal) trên **máy chạy Góc Tin** bằng trình duyệt có JavaScript. Nếu dùng cổng khác, thay `8080` bằng cổng đó. Giữ nguyên địa chỉ `127.0.0.1`, cổng, trình duyệt và phiên làm việc trong suốt quá trình kết nối.

Để đọc danh sách đăng ký của bạn, [YouTube yêu cầu OAuth](https://developers.google.com/youtube/data/reference/rest/v3/subscriptions/list) với `mine=true`. Bạn không cần công khai danh sách đăng ký.

- **Đã kết nối:** vào **Dành cho bạn**, chọn **Tất cả kênh** và **Mới nhất**. Xóa từ khóa tìm kiếm nếu muốn xem cả danh sách.
- **Đã dùng bản cá nhân trên Windows:** nếu thấy **Dùng kết nối đã lưu trên máy**, bấm để dùng lại hồ sơ cũ của chính bạn. Không cần mở bản cũ. Nếu Google báo hết hạn, kết nối lại.
- **Lần đầu:** nếu đã có tệp JSON loại **Desktop app** của dự án đã bật YouTube Data API v3, chuyển thẳng đến bước 4.

1. Trong [Google Cloud Console](https://console.cloud.google.com/), chọn dự án rồi bật [YouTube Data API v3](https://console.cloud.google.com/apis/library/youtube.googleapis.com).
2. Vào **Google Auth Platform → Branding**. Nếu chưa cấu hình, bấm **Get started** và điền tên ứng dụng, email liên hệ. Với Gmail cá nhân, chọn **External**. Khi ở chế độ **Testing**, vào **Audience → Test users → Add users**, thêm đúng email sẽ xem YouTube và lưu. Trong **Data Access → Add or Remove Scopes**, chọn `https://www.googleapis.com/auth/youtube.readonly`. Xem [hướng dẫn của Google](https://developers.google.com/workspace/guides/configure-oauth-consent).
3. Vào [Clients](https://console.cloud.google.com/auth/clients) → **Create client** → **Desktop app**, đặt tên, bấm **Create** và tải tệp JSON. Không chọn **Web application**. Giữ tệp ngoài thư mục mã nguồn, không gửi qua chat, Git hay gói chia sẻ nhóm.
4. Quay về **Kênh đã đăng ký → Thiết lập kết nối Google** (hoặc **Kết nối bằng tài khoản Google khác** nếu có hồ sơ cũ). Chọn một tệp ở **Cấu hình ứng dụng lần đầu · JSON OAuth (Desktop app)** (tối đa 16 KiB), bấm **Kết nối với Google**. Tự chọn tài khoản có danh sách đăng ký của bạn trên trang Google. Chỉ đồng ý quyền đọc YouTube (`youtube.readonly`); nếu thấy yêu cầu chỉnh sửa, hãy dừng. Không nhập mật khẩu Google vào Góc Tin. [Google trả kết quả về ứng dụng trên máy bạn](https://developers.google.com/identity/protocols/oauth2/native-app). Nếu phiên chờ quá 5 phút, bắt đầu lại từ bước này.
5. Khi trở về **Dành cho bạn**, mở **Tất cả kênh** để đối chiếu với YouTube. Danh sách kênh có thể hiện trước video. Góc Tin tải tối đa 10 kênh mỗi lượt và xem xét tối đa 50 video gần đây mỗi kênh, không tải toàn bộ kho video cũ.

**Cập nhật ngay** kiểm tra lại danh sách kênh đã đăng ký. Góc Tin chỉ bỏ kênh khỏi danh sách khi đọc đủ các trang và kiểm tra tổng số kênh. Video đã tải trong 5 phút qua được dùng lại. Mỗi lượt tải video của tối đa 10 kênh. Sau một lượt thủ công, đợi 30 giây trước khi yêu cầu lượt khác. Khi Google giới hạn yêu cầu, chờ theo thông báo. Lịch tự động kiểm tra danh sách khoảng 15 phút một lần và làm mới video sau một giờ.

**Kết nối lại** dùng cấu hình ứng dụng đã lưu, không cần ngắt kết nối hay chọn lại tệp. Nếu mạng lỗi tạm thời, đợi lượt tự thử lại. Chỉ cấp lại quyền khi Google yêu cầu. Để ngắt kết nối tại máy, mở **Thông tin kết nối và ngắt kết nối**. Góc Tin không sửa danh sách đăng ký trên YouTube.

**Máy dùng chung:** đây là ứng dụng cục bộ cho một người. Trên Windows, Góc Tin bảo vệ kết nối bằng tài khoản Windows hiện tại (DPAPI) và lưu ngoài mã nguồn. Trên hệ điều hành khác, kết nối từ giao diện chỉ tồn tại khi ứng dụng đang chạy. Khi trình chiếu, dùng chế độ mẫu và hồ sơ trình duyệt riêng. Nếu thiếu nút kết nối, kiểm tra đúng bản mới, đúng địa chỉ `127.0.0.1`, không chạy chế độ mẫu và không dùng cấu hình môi trường đã khóa việc kết nối.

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

## Đọc và đánh dấu ở bản V10

- Bấm tiêu đề hoặc **Đọc tại đây**. Tắt JavaScript vẫn mở được trang bài, lưu, đánh dấu và quay lại kết quả. Khi thiếu toàn văn, dùng **Bài gốc**. Hộp đọc, lịch sử trình duyệt, giọng đọc và phát nhúng cần JavaScript.
- Trong **Video**, chọn **Xem sau** hoặc **Đã ẩn**, rồi bấm **Xem** nếu tắt JavaScript. Hiện lại vẫn giữ dấu Xem sau. Những dấu này nằm trong H2 của hồ sơ và kênh chủ đang kết nối. Lọc có thể ẩn mục đã lưu. Chỉ hiện mục còn trong danh sách tải được. Mở YouTube gốc khi trình phát không hoạt động.
- Để nhập dấu cũ, dùng đúng trình duyệt, địa chỉ, cổng và hồ sơ từng lưu. Bật JavaScript, chọn **Xem trước danh sách cũ trên trình duyệt này**, kiểm tra chủ kết nối, chọn video và xác nhận. Không thấy nút khi không có dữ liệu cũ hợp lệ hoặc chưa nhận diện chủ. Mục không đối chiếu được và lựa chọn đã có sẽ được bỏ qua. Bản gốc, tiến độ phát, cuộn và lịch sử được giữ nguyên. Nếu kết nối vừa đổi, mở lại ứng dụng và kiểm tra tài khoản.
- Trước khi nâng cấp H2 đã có, ứng dụng tạo và kiểm tra bản sao `before-v…zip` cạnh tệp dữ liệu. Đây là bản phục hồi riêng của H2. Không gửi cho nhóm, không dùng làm tệp nhập qua màn hình Sao lưu. Gói xuất thông thường không mang theo hai dấu video đăng ký, khóa, kết nối hoặc lịch sử.
