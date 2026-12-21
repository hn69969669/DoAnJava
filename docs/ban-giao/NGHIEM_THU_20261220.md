# Góc Tin: nghiệm thu bản chạy ngày 20/12/2026

## Bản có thể mở

Gói cục bộ: `ban-giao/Goc-Tin-Windows-JDK21-20261220.zip` (56.402.096 byte).
Giải nén vào thư mục **riêng** và mở `CHAY_HO_SO.cmd`. Cần Java 21; gói này không chứa Java, Maven, mã nguồn, quyền Google hoặc H2 cá nhân. Đừng giải nén đè lên cây mã nguồn: nếu thấy `pom.xml`, launcher chọn JAR trong `target` thay vì JAR cạnh launcher.

- ZIP SHA-256: `30755d0c962b37ca3f02202f5fc3852d5480c304b8e9c05e9b0665667c45ab85`
- JAR SHA-256: `c75ef4ca86294da5f527d080951228321029a04bd251355b4c154f8a9b16acee`

## Bằng chứng trên đúng JAR

| Hạng mục | Kết quả | Phạm vi |
|---|---|---|
| Kiểm thử tự động | 131 Java, 26 Python, 28 JavaScript | Cục bộ; fixture hoặc stub khi kiểm tra dịch vụ trong test |
| RSS thật | 7/7 nguồn, đồng bộ hai lần với số bài ổn định | VnExpress, Thanh Niên, Dân trí, Nhân Dân, NASA, NIST, NOAA |
| Nghiệm thu giao diện | Hai lượt trên Demo, Thường và Cá nhân | H2 riêng; luồng lọc, lịch sử, phím tắt và hành vi form/CSRF |
| Hết phiên | Gửi form khi mất cookie bị từ chối, có đường quay lại Bộ lọc | Đã thử trên Edge khi tắt JavaScript, không sửa dữ liệu đã lưu |
| Video từ đăng ký | 7 kênh, 350 video trong Thường và Cá nhân bằng kết nối chỉ đọc đã có | Kiểm tra trên máy Windows hiện tại; hai H2 tạm, Edge và Chrome. Không thay đổi đăng ký thật |
| Gói chạy độc lập | Giải nén mới, đường dẫn tiếng Việt có dấu cách, `/` (trang chủ) trả 200 trong Thường và Demo | Cùng máy; chủ động tắt dịch, đồng bộ nền và YouTube trong lượt kiểm tra gói |
| Dịch Anh–Việt | Có tiêu đề và trích đoạn song ngữ với máy chủ thử cục bộ | Chưa gọi dịch vụ trả phí hoặc kiểm chứng nhà cung cấp thật |

## Chưa dùng làm bằng chứng đã hoàn tất

- Chưa nghiệm thu kết nối Google **lần đầu** trên máy thứ hai. Bản đọc danh sách đã đăng ký không cần Channel ID hay API key YouTube; máy chưa cấu hình OAuth xem [hướng dẫn](../chay-goc-tin.md#3-youtube).
- Số liệu phát video và âm thanh từ bản dựng trước không thay cho nghiệm thu giọng đọc trên bản này.
- Chưa xác nhận CI trên đúng thay đổi cục bộ đang bàn giao. Không push, không bật dịch trả phí.

## Trình diễn ngoại tuyến trong một phút

Đã thử trên đúng ZIP giải nén, bằng Chromium chặn truy cập ngoài localhost và một H2 tạm riêng.

1. Mở `CHAY_HO_SO.cmd`, chọn **D**. Vào **Nguồn**, theo dõi hai nguồn mẫu rồi bấm **Đồng bộ** hai lần.
2. **Bản tin** vẫn có **4 bài** sau mỗi lần. Bài **Thực hành Java với dữ liệu RSS** hiện đúng một lần, nhưng mục **Có trong** vẫn ghi **Bản tin mẫu · Công nghệ** và **Bản tin mẫu · Trang chủ**. Khi giảng viên hỏi vì sao, mở [luồng đồng bộ](../doc-ma-nguon.md#2-lần-theo-thao-tác-thực-tế): bài chuẩn hóa nằm ở `ContentItem`, quan hệ bài và nguồn nằm ở `ItemSource`.
3. Mở **Phiên đọc**, nhập **5**, bấm **Xem trước** rồi **Bắt đầu phiên**. Với 4 bài mẫu chưa đọc, ứng dụng hiển thị 4 và tiến độ 0/4. Năm là giới hạn tối đa chứ không phải số bài bắt buộc.

Kịch bản này giải thích hai điểm của đồ án: **khử trùng nhưng không mất nguồn** và **đọc theo phiên hữu hạn**. Không cần đăng nhập Google khi trình bày.
## Gói mã nguồn cho nhóm

Dùng `ban-giao/Goc-Tin-Ma-Nguon-20261220.zip` (556.717 byte, 209 mục ZIP gồm bảng kiểm tổng).
SHA-256 của ZIP: `2ae22efc800d986708449e1f0c8284690e3b20bf673f8421f63a98dd7447ff60`.

Gói dành để đọc và sửa code, không kèm JAR, Java 21, dữ liệu cá nhân hay cấu hình Google. Giải nén riêng và đọc file bắt đầu trong gói. Trên máy Windows hiện tại, sau giải nén đã đối chiếu mã kiểm tổng rồi chạy `mvnw.cmd -o -B verify`: **131/131** kiểm thử Java đạt, không lỗi, không bỏ qua. Lượt này dùng kho Maven đã có trên máy; máy mới vẫn cần Java 21 và mạng để lấy các phụ thuộc còn thiếu.

Lượt dựng độc lập từ cây nguồn cho nội dung bên trong JAR trùng với gói chạy. Hai tệp JAR không có cùng SHA-256 toàn tệp; đây không phải xác nhận dựng được JAR trùng từng byte.


### Đọc gói nguồn theo thứ tự này
1. `BAT_DAU_MA_NGUON.md` tại thư mục gốc sau giải nén.
2. `docs/chay-goc-tin.md` để chạy và thiết lập; `docs/doc-ma-nguon.md` và `docs/HUONG_DAN_HOC.md` để đọc code.
3. `docs/ban-giao/NGHIEM_THU_20261220.md` để xem bằng chứng trên đúng bản bàn giao.

Đã đối chiếu đường dẫn trong ZIP: những trang trên có trong gói. Đây không phải toàn bộ kho làm việc; một số liên kết lịch sử trong README, TIEN_DO và tài liệu kế hoạch trỏ sang biên nhận cũ không đóng gói. Tệp chạy hiện dùng `CHAY_HO_SO.cmd`; gói không có tệp `chay-goc-tin.cmd` được nhắc trong README cũ.

### Kiểm tra bổ sung trên Linux
Đã chạy đúng JAR từ ZIP trên Debian 13/OpenJDK 21 với H2 tạm. Trang chủ, Nguồn và Phiên đọc trả HTTP 200. Theo dõi hai nguồn mẫu và bấm đồng bộ qua các form thực bằng HTTP hai lượt: vẫn 4 bài và một bài trùng có đủ hai nguồn. Tắt và mở lại JAR cùng H2, phiên HTTP mới vẫn thấy 4 bài và 2 nguồn đã theo dõi. Lượt Linux không chạy trình duyệt đồ họa hoặc launcher Windows.
