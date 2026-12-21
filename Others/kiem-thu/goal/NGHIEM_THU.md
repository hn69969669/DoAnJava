# Góc Tin · Đối chứng 24d73427 ngày 20/12/2026

**Bản đang chạy đã thay đổi.** Xem [biên bản ea5031cc](7c/NGHIEM_THU.md) để kiểm tra JAR hiện tại và kết quả Google thật. Phần dưới ghi bản trước khi phát hiện lỗi kênh chủ.

**Trạng thái chung còn mở.** Hai vòng kiểm tra cục bộ đã qua trên cùng JAR. RSS thật đã có kết quả. Thiếu bằng chứng thành công cho M4, OAuth cá nhân, dịch và âm thanh. Chưa có CI của thay đổi này, người rà soát chéo hay diễn tập máy khác. Không dùng kết quả phiên bản trước để ký nhận.

| Định danh | Giá trị |
| --- | --- |
| Checkout | Đ.A Java, main tại 37b7abd3f6371c43f501cf9b214f4a162840f47b và các thay đổi chưa commit, xem [checkpoint](../../../TIEN_DO.md) |
| JAR sử dụng | `target/goc-tin-0.1.0-SNAPSHOT.jar` |
| SHA-256 | `24d7342732c99e20236eed024eb6fefdc0e6cfb2bdcd70416878efcd9f08cc8b` |
| Đối chứng sạch trước đổi | `2366d775889e31386a1099b8c8db80ed5d06dec015657aec5585bbe002d770da` |
| JAR có sẵn trước phiên | `e1e7d744224c55a626f5ac23b48489462eb5dce3d7e2bd402f6ba6a09a822ff7`, giữ trong vùng thử cục bộ |
| Máy | Windows, Microsoft OpenJDK 21.0.13.1, Maven Wrapper 3.9.11, Edge 159.0.4402.55, Chrome for Testing 159.0.8154.112 |

[Kết quả tổng hợp từ bốn cây dựng](08-build.txt) và [mã băm tệp trên máy Windows](08-inputs.sha256) lưu riêng. Mã băm danh sách ca dùng xuống dòng gốc trên Windows. Đổi CRLF thành LF làm thay đổi mã băm văn bản.

## Cách mở và tái lập

Tại thư mục chứa pom.xml, dùng [CHAY_DEMO.cmd](../../../CHAY_DEMO.cmd) để chạy mẫu. [CHAY_THUONG.cmd](../../../CHAY_THUONG.cmd) và [MO_GOC_TIN_CA_NHAN.cmd](../../../MO_GOC_TIN_CA_NHAN.cmd) mở hai thư viện riêng. Các CMD đều gọi CHAY_HO_SO.cmd và chọn JAR trong target khi có pom.xml. Với bộ chạy tách rời không có pom.xml, CMD chọn JAR cùng thư mục. Không chuyển riêng CMD hoặc thay JAR giữa hai lượt kiểm tra.

Các lệnh dưới chạy từ gốc với JDK 21 riêng theo [README](../../../README.md). Kiểm mã băm trước khi dựng lại. Chạy phần dựng trên bản sao mã nguồn sạch, bỏ dữ liệu, kho khóa, cache dự án và target cũ. Không chạy clean trên thư mục đang chứa bản bàn giao. Kiểm thử trình duyệt dùng Python Playwright và đường dẫn trình duyệt đã có trong biến CHROME_TEST_EXE. Tệp [check_goal_windows.py](../../automation/check_goal_windows.py) đặt H2, LOCALAPPDATA, khóa thử, cổng và trình duyệt tạm, tắt tự bật trang và lịch lấy tin. Các lệnh gọi mạng công khai được tách ra dưới bảng RSS.

```powershell
$jar = 'target/goc-tin-0.1.0-SNAPSHOT.jar'
Get-FileHash -Algorithm SHA256 $jar
python Others/automation/check_goal_windows.py
python Others/automation/check_goal_windows.py --second
python Others/automation/check_windows_ui.py .
python Others/automation/check_session_windows.py
python Others/automation/verify_libraries.py
python Others/cong-cu/kiem_tra_youtube.py $jar --demo-check
```

Trong cây dựng sạch, đặt CHROME_TEST_EXE trỏ chrome.exe thử nghiệm trước khi bật GOCTIN_TEST_BROWSERS. Có thể chạy kiểm thử JVM mặc định khi không có trình duyệt, khi đó phải ghi rõ chưa thử chéo Edge và Chrome.

```powershell
$env:GOCTIN_TEST_BROWSERS='true'
python Others/automation/verify.py --offline
python -m unittest discover -s Others/automation -p 'test_*.py'
python -m unittest discover -s Others/tests/python -p 'test_*.py'
node --test src/test/js/article-languages.test.cjs src/test/js/interest-setup.test.cjs src/test/js/reading-history-store.test.cjs src/test/js/youtube-playback-history.test.mjs
```

## Kết quả kiểm tra tại máy

| Phạm vi | Kết quả kiểm chứng |
| --- | --- |
| Mốc 1–2, di chuyển Maven | [116 ca](01-cases.txt) thuộc 31 lớp trước và sau khi chuyển 32 tệp Java và 2 tài nguyên. SHA-256 của danh sách tên và kết quả cùng bằng `2b24315bf4a1eaf115d1823fb4d3627ce5b03af76ac80e32c2bff281f2bfd9b4`. application-test.yml và MockMaker khớp từng byte với target/test-classes. Python từ 10 + 14 thành 10 + 15 do có thêm thử gói cũ. JS giữ 28 ca. |
| Mốc 3, đọc | Cả trang đọc và hộp đọc mở được từ tiêu đề. Mẫu có ảnh và chú thích. Bài tiếng Anh giữ trích đoạn và liên kết. Có 400, 403 và 404. POST lưu giữ q, trang và nguồn khi áp dụng. Không tự đổi dấu đọc. |
| Mốc 4, dữ liệu và phiên | Hai feed mẫu, bốn bài, năm quan hệ. Lọc Java, khuyến mãi, JavaScript, pubg và PUBGMOBILE. Phiên nhận 1, 5, 6, 10, 20, từ chối 0 và 21. Nguồn đăng dồn, hòa ngày, bài cùng tên, lọc hết, đổi nguồn, gửi lặp và kết thúc sớm. [Thử lại ứng dụng](08-edge.txt) vẫn đúng thứ tự và 2/6. |
| Mốc 5, H2 và video | V1→V10, V9→V10, kiểm CRC và mở lại bản sao V9. Test gói lỗi và khôi phục V6–V9 trong H2 tạm. Tách H2 giữa các hồ sơ. Đổi A→B→A, thẻ cũ, ghi đồng thời, nhập lại, hai dấu và mở lại H2 bằng stub. Edge lưu và ẩn, Chrome tắt JS hiện lại và bỏ lưu, Edge thử nhập lại. Đã thử mã lỗi nhúng 101 giả lập. Đây là kiểm tra tích hợp Spring với Google giả. |
| Mốc 6, bản dựng | [121 ca Java](06-cases.txt) trước đóng gói. Một ca V1→V9 đổi tên và mở rộng tới V10, thêm năm ca. [Kết quả tích hợp](06-local.txt) gồm demo YouTube hai lượt với cùng hai ID và kiểm tách thư viện. Flyway cảnh báo bản H2 2.4.240 mới hơn 2.3.232 đã được thư viện xác minh. Các ca nâng cấp tại máy qua. |
| Mốc 8, kiểm tra bổ sung | Dùng `mvnw.cmd -o -ntp test` trên bản sao sạch sau khi thêm bốn ca ArticleReaderTest. [125 ca Java](08-cases.txt), 34 lớp, 0 lỗi, 0 bỏ qua. Kiểm lại 25 Python, 28 JS và cú pháp 8 tệp JS. 182 tệp trong target/classes của lần biên dịch này khớp từng byte với BOOT-INF/classes của JAR, không có tệp thừa. |

### Hai lượt trên cùng tệp 24d73427…

- **[Lượt 1, Edge](08-edge.txt)** mở lần lượt demo, thường và cá nhân, tắt JS trước rồi bật JS. Có thêm kiểm portable, cổng bận, giao diện tối, khóa giả, mở lại phiên và kiểm tra H2 cũ tách riêng bằng `check_release_restart.py <ứng-viên> <đối-chứng>`.
- **[Lượt 2, Chrome](08-chrome.txt)** mở H2 và trình duyệt mới, đảo thứ tự chế độ, trang, chiều rộng, bật JS trước rồi tắt. Thử thêm tìm Java → lưu → Đọc sau → bỏ lưu. [Đối chiếu JAR lần hai](08-repeat.txt) dùng demo_smoke, video mô phỏng và thử lại bốn H2, cookie và khóa lưu của trình duyệt.
- **[Thử hai thẻ và khởi động lại](08-session.txt)** mở cùng phiên, xem trước bốn bài khi chọn năm, thao tác ở thẻ tắt JS rồi gửi lại vị trí cũ từ thẻ bật JS. Tiến độ vẫn 1/4 và bài lưu chưa đọc. Khởi động lại cùng cổng, Lịch sử mở lại bài và phiên tiếp tục đúng vị trí, kết thúc sớm được. Lần phóng to 2× đầu tiên, công cụ bấm vào ảnh khi tự đưa tiêu đề vào vùng nhìn. Sau khi cuộn tiêu đề vào vùng nhìn, kiểm tra điểm trỏ đúng bằng elementFromPoint và :hover, nhấp chuột thật của trình duyệt thử đã mở hộp đọc. Chưa đo mọi điểm bấm dưới mọi mức phóng to.
- Mỗi lượt gồm 66 lần duyệt trang ở 320, 390, 768 và 1280 px. Có Bản tin, Phiên đọc, Nguồn, Video, Sao lưu, Bộ lọc, Đọc sau, đường dẫn /archive cũ, Lịch sử và Hướng dẫn. Demo thử thêm trang bài và hai đường tìm. Đã kiểm form POST có CSRF, Enter, Escape, tiêu điểm, ba bố cục Bản tin, chữ 22 px và giao diện tối khi bật JS. Không thấy lỗi mới trong các ca này. Đây là hai lượt tại cùng máy, chưa thay thế hai lượt nghiệm thu đủ dịch vụ hoặc diễn tập độc lập của thành viên khác.

### Vấn đề đã tái hiện và sửa

| Thao tác | Nguyên nhân và xử lý | Bằng chứng sau sửa |
| --- | --- | --- |
| Tắt JS rồi chọn tiêu đề | Nút cần JS, không có href. Thay bằng liên kết trang đọc. Đã loại một lượt trỏ nhầm JAR cũ. | Edge và Chrome mở được URL thật, quay lại vẫn còn q. |
| Mở hộp đọc bị 500 khi tích hợp | Tên fragment body trùng thẻ HTML. Đổi thành articleBody. | Mở được hộp, thoát bằng Escape, thử lại sau lỗi mạng. |
| Bấm Xem sau không gửi đúng URL | Nút tên action che thuộc tính form.action. Đọc bằng getAttribute. | Thử chéo hai trình duyệt qua YouTubeConnectionFlowTest. |
| Bản tin tràn 12 px tại 320 px khi tắt JS | Cột video giữ bề rộng tối thiểu trên màn hình hẹp trước khi JS gán bố cục. Dùng một cột khi thiếu data-layout. | Hai lượt không còn tràn ở bốn chiều rộng. |

## Mốc 7 · RSS thật

Chạy riêng `python Others/automation/check_release_rss.py $jar` và `python Others/automation/check_public_reading.py`, thêm `--chrome` cho lần thử đọc thứ hai. Dữ liệu là tin công khai được lấy lúc kiểm tra, số lượng có thể thay đổi. [Lần đầu](07-rss.txt) và [lần hai](08-rss.txt) cùng mã băm, mỗi lần mở H2 mới, đồng bộ từng nguồn hai lần, kiểm tra toàn bộ các trang theo nguồn và mở một bài mẫu.

| Nguồn | Số bài ở mỗi lần đồng bộ trong cả hai vòng | Mục chung giữ ID | Trang bài mẫu |
| --- | ---: | ---: | --- |
| VnExpress | 60 | 60 | 17 đoạn |
| Thanh Niên | 50 | 50 | 7 đoạn |
| Dân trí | 100 | 100 | 13 đoạn |
| Nhân Dân | 50 | 50 | 21 đoạn |
| NASA | 10 | 10 | Trích đoạn RSS |
| NIST | 40 | 40 | Trích đoạn RSS |
| NOAA | 10 | 10 | Trích đoạn RSS |

Không phát hiện trùng URL hoặc mã nội bộ trong từng nguồn. Cả bảy bài đều có đúng liên kết gốc. Đếm thẻ đoạn không xác nhận toàn văn đầy đủ. [Edge](07-public-edge.txt) và [Chrome](08-chrome.txt) đã ngắt yêu cầu bài Việt rồi thử lại, khôi phục vị trí cuộn sau khi tải lại Lịch sử, kiểm tra liên kết gốc khi trình phát bị chặn và thông báo khi dịch tắt hoặc giả lập thiếu giọng. Cả hai tìm thấy ba giọng tiếng Anh cục bộ và báo đang đọc NASA. Chưa nghe kiểm chứng đầu ra loa.

## Thời gian phản hồi kỹ thuật

Trên [đối chứng](01-bench.json) và [ứng viên](06-bench.json), dùng `benchmark_latency.py --rows 15000 --repetitions 3 --output <tệp-mới>`, HTTPS mô phỏng. Trung vị RSS khi một nguồn chậm là 2.425 → 2.376,8 ms. Lượt cố ý cho một nguồn quá hạn mất 10.508,2 → 10.170,6 ms. Trang hai của lọc hiếm có lần tăng từ 147,5 lên 361,3 ms trong lúc chạy nhiều tác vụ.

[Đối chiếu cặp](06-full.json) bằng `compare_feed.py --before <đối-chứng> --after <ứng-viên> --mixed --output <tệp-mới>`. Hai bản sao cùng H2 15.000 bài, bốn nguồn xen kẽ, mỗi bài thứ năm chia sẻ nguồn, kiểm ID và thứ tự, bỏ ba lần làm nóng và lấy 20 mẫu, luân phiên bản gọi trước. Số dưới đây là trung vị, đơn vị ms.

| Tác vụ | Đối chứng | Ứng viên |
| --- | ---: | ---: |
| Lọc hiếm | 262,4 | 257,55 |
| Trang hai lọc hiếm | 106,95 | 116,55 |
| Lọc hết | 81,65 | 91,8 |
| Trang sâu | 29,2 | 29,2 |
| Phiên năm bài | 96,2 | 130,5 |

[Đảo thứ tự với --repeat-rare](06-paired.json) cho lọc hiếm 249 → 242 ms và phiên 116,8 → 119,75 ms. Không lặp lại được mức tăng hơn gấp đôi của trang hai trong phép đo cặp. Vẫn có chênh lệch ở một số truy vấn. Đây là tải giả lập trên một máy, chưa đo hiệu quả sử dụng của người đọc.

## Điều kiện còn thiếu trước khi chốt

| Hạng mục | Cách kiểm lại khi được phép |
| --- | --- |
| M4 công khai | Với YOUTUBE_API_KEY đã được cấp cho thử nghiệm, dùng `python Others/cong-cu/kiem_tra_youtube.py $jar --channel UC_x5XG1OV2P6uZZ5FSM9Ttw`. Kiểm hai lượt trên cùng kênh thật, ID web trùng tập ID trong H2, mã nội bộ ổn định. Không dùng --demo-check làm bằng chứng thật. |
| Google cá nhân | Cần tài khoản được phép và quyền chỉ đọc sẵn có. `python Others/automation/check_private_video.py . thu-nghiem --existing-readonly` dùng thư viện tạm và kho Windows hiện tại. Kiểm đúng chủ, kênh, gợi ý, phát, nghe, lưu, ẩn, hiện lại. Không thay đổi đăng ký. Công cụ live chưa chạy, bản thân tín hiệu PLAYING chưa chứng minh có tiếng. |
| Dịch và nghe | Cần dịch vụ đã cấu hình được phép dùng không tốn phí mới. Mở trích đoạn tiếng Anh, kiểm bản dịch với bản gốc, giọng Anh và Việt và nút dừng. Chưa thu âm toàn máy hoặc đổi âm lượng. |
| Độc lập | Cần thành viên khác chạy từ hướng dẫn, rà soát chéo, ghi CI của đúng thay đổi và thử mở trình duyệt mặc định. Lặp hai lượt cuối với đủ điều kiện trên cùng JAR. |

Xem [kịch bản bảo vệ Q1–Q7](../../../docs/BAO_VE_GOAL.md), [hướng dẫn nhóm](../../../CONTRIBUTING.md) và [ma trận](../../tai-lieu/MA_TRAN_KIEM_THU.md). Không đưa tệp dữ liệu, thông tin kết nối hoặc log thô của JVM vào Git.
