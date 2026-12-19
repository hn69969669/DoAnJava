# Chạy Góc Tin và kiểm thử trên cloud

## Môi trường

Linux riêng cho dự án, Git, Python 3.10+, JDK 21 và Maven Wrapper trong checkout; không cần Docker, DB server hay khóa RSS. Có thể tải Maven dependencies một lần trong bước chuẩn bị, rồi nghiệm thu bằng `--offline`. Không chép lại `data/`, khóa API, log hoặc JAR cũ vào workspace. Link UI chỉ bind loopback. Không chạy đồng thời hai agent ghi chung một checkout.

## 1. Kiểm tra trên bất kỳ cloud VM nào

Đưa snapshot hoặc clone repo riêng do nhóm quản lý vào thư mục làm việc. Từ thư mục đó:

```bash
java -version
sh ./mvnw -v
python3 -m unittest discover -s Others/automation -p 'test_*.py'
python3 Others/automation/verify.py
python3 Others/automation/run.py status
python3 Others/automation/run.py run --offline --max-cards 1
```

`verify.py` build rồi mở JAR demo trên cổng ngẫu nhiên và DB tạm; đi qua các trang thật. Không gọi YouTube, các báo hay kênh social. Lệnh `run` mặc định không gọi model; chỉ chạy thẻ `verify` và ghi checkpoint.

## 2. Bật AI tự triển khai các thẻ đã duyệt

Dùng trên **checkout Git riêng** của Linux, nhánh `ai/*`, sạch, có Git identity cho commit nội bộ. Cài Codex CLI từ nguồn chính thức và đăng nhập bằng ChatGPT theo quyền workspace. Lần đầu cần người xác nhận đăng nhập; không lấy khóa API hoặc phiên đăng nhập của máy khác. Chế độ này dùng hạn mức Codex của tài khoản, không phải dịch vụ miễn phí vô hạn. Runner từ chối biến khóa OpenAI để không tự chuyển sang tính tiền API.

```bash
git switch -c ai/goctin-cycle
codex login status
python3 Others/automation/run.py status --agent
python3 Others/automation/run.py run --agent --offline --max-cards 3
```

Chọn tối đa 3 thẻ mặc định; mỗi thẻ coding có 35 phút cho model và 13 phút cho bộ kiểm tra. Model được ghi vào sandbox workspace, không dùng chế độ bỏ sandbox. Runner từ chối diff ngoài phạm vi khai báo, chỉ commit local sau verify, không push, merge hay deploy. Sau lỗi, giữ diff/log và dừng. `--offline` là cho Maven, không làm Codex CLI chạy không mạng. Nếu máy chết cứng và còn thư mục khóa, kiểm tra không còn runner/process trước khi xóa **thư mục khóa rỗng** và đánh giá diff. Không cấp secrets dịch vụ nội dung vào môi trường chạy agent.

Nếu nhóm dùng GitHub, file `.github/workflows/java-ci.yml` chạy kiểm thử trên PR, `main` hoặc khi bấm Run workflow. Workflow chỉ có quyền đọc mã; **không chạy model**. Repo chưa được tự tạo, push hoặc bật công việc trả phí. Sau khi group kết nối repo, có thể yêu cầu hai check **Java 21 verify (windows-latest)** và **Java 21 verify (ubuntu-latest)** trên nhánh chính. Chi phí/hạn mức GitHub tùy repo và gói.

## Bàn giao từ VM

Giữ nhánh và kết quả `Others/automation/completed.json`, các biên bản `Others/kiem-thu/evidence/` cùng phiên bản mã. So sánh với nhánh nhóm trước khi nhận thay đổi; không đồng bộ tự động từ example VM đè lên thư mục Windows. Nếu khởi động từ snapshot không có Git, chạy bộ kiểm tra trước; chỉ khởi tạo Git trên bản sao hoặc repo nhóm đã duyệt.

## Kết quả tương thích trong đợt thiết lập

Đã chạy kiểm thử tự động trên Linux cloud với JDK 21 đầy đủ, Maven 3.9.11 và bản sao nguồn; lưu báo cáo trong `Others/kiem-thu/evidence/`. Một số VM chỉ có JRE 21, cần kiểm tra cả `javac -version`. Nếu nhà cung cấp VM dùng proxy, cấu hình Maven theo proxy được cấp và dùng kho chứng chỉ tin cậy của VM; không tắt xác minh TLS.

Chế độ gọi Codex CLI lồng trong Dot Cloud của lần này dừng vì môi trường không cho trình chạy ghi dữ liệu phiên. Không nới quyền hoặc sao chép phiên đăng nhập để vượt chặn. Dot đã tự tiếp tục các thẻ QA còn lại trực tiếp trên bản sao đó. `--agent` vẫn là tùy chọn cho Linux riêng đã đăng nhập và cho phép CLI hoạt động; không đánh đồng với chế độ kiểm thử đã nghiệm thu.
