# Build trên máy Linux hoặc máy ảo

Dùng checkout riêng, JDK 21 và Maven Wrapper. Không sao chép H2 hoặc tùy chọn của người dùng từ Windows lên cloud.

```sh
./mvnw -v
./mvnw verify
```

Lần đầu cần tải phụ thuộc; sau đó có thể dùng `./mvnw -o verify`. Giữ dịch vụ thật tắt khi chạy kiểm thử. Xem [quy trình duy trì](../../docs/duy-tri-du-an.md) để giao việc và [hướng dẫn sử dụng](../../docs/chay-goc-tin.md) để mở app khi cần kiểm tra giao diện.
