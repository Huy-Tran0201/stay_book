# StayBook

Hệ thống đặt phòng trực tuyến và vận hành cho một cơ sở lưu trú (khách sạn/nhà nghỉ nhỏ). Hỗ trợ 3 vai trò: `GUEST` (khách), `STAFF` (lễ tân), `ADMIN` (chủ cơ sở).

Vòng đời chính: cấu hình phòng & giá → tìm phòng trống → đặt phòng & giữ chỗ → chuyển cọc VietQR → lễ tân xác nhận → nhận phòng → trả phòng & in hóa đơn → báo cáo công suất/doanh thu.

## Yêu cầu cài đặt

- **JDK**: JDK 17 trở lên (lưu ý: `pom.xml` hiện tại đang cấu hình `<java.version>25</java.version>` cùng Spring Boot 3.5.16).
- **MySQL 8** (khi chạy thực tế với profile `dev`; nếu không truyền `DB_URL`, profile `dev` mặc định dùng H2 in-memory để chạy thử nhanh).
- **Maven** (hoặc dùng Maven Wrapper có sẵn: `./mvnw` / `.\mvnw.cmd`).

## Tạo cơ sở dữ liệu (MySQL 8)

```sql
CREATE DATABASE staybook CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
```

Ứng dụng dùng `spring.jpa.hibernate.ddl-auto=update` ở profile `dev` nên bảng sẽ được tự tạo khi khởi động.

## Biến môi trường

| Biến | Mô tả | Mặc định (`dev`) |
| --- | --- | --- |
| `DB_URL` | JDBC URL của MySQL | `jdbc:h2:mem:staybook-dev;MODE=MySQL;NON_KEYWORDS=VALUE;DB_CLOSE_DELAY=-1` |
| `DB_USERNAME` | Tên đăng nhập CSDL | `sa` |
| `DB_PASSWORD` | Mật khẩu CSDL | *(rỗng)* |
| `MAIL_USERNAME` | Tài khoản Gmail SMTP (không bắt buộc; để trống sẽ ghi email ra log) | *(rỗng)* |
| `MAIL_PASSWORD` | App Password SMTP (không bắt buộc) | *(rỗng)* |
| `UPLOAD_DIR` | Thư mục lưu ảnh loại phòng | `uploads` |

Gợi ý: sao chép `src/main/resources/application-local.properties.example` thành `application-local.properties` (file này đã nằm trong `.gitignore`). Xem thêm [docs/GMAIL_SMTP_SETUP.md](docs/GMAIL_SMTP_SETUP.md) nếu cần cấu hình gửi email thật.

## Cách chạy (profile `dev`)

### Cách 1: Chạy nhanh với H2 mặc định

```bash
mvn spring-boot:run -Dspring-boot.run.profiles=dev
```

(Trên Windows PowerShell có thể dùng `.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=dev"`.)

### Cách 2: Chạy với MySQL 8

PowerShell:

```powershell
$env:DB_URL="jdbc:mysql://localhost:3306/staybook?createDatabaseIfNotExist=true&serverTimezone=Asia/Ho_Chi_Minh"
$env:DB_USERNAME="root"
$env:DB_PASSWORD="your_password"
mvn spring-boot:run -Dspring-boot.run.profiles=dev
```

Mở trình duyệt tại: `http://localhost:8080`

Ở profile `dev`, lớp `DevDataInitializer` tự động nạp dữ liệu mẫu (chỉ chạy một lần, chạy lặp không nhân đôi): 5 tài khoản, 8 tiện nghi, cấu hình mặc định, 4 loại phòng (tổng 20 phòng), 1 mùa giá Deluxe cuối năm và 15 đặt phòng phủ đủ 8 trạng thái.

## Tài khoản mẫu (môi trường `dev`)

Mật khẩu chung cho tất cả tài khoản mẫu: `Staybook@123`

| Vai trò | Email |
| --- | --- |
| Quản trị (`ADMIN`) | `admin@staybook.local` |
| Lễ tân (`STAFF`) | `staff1@staybook.local`, `staff2@staybook.local` |
| Khách (`GUEST`) | `guest1@staybook.local`, `guest2@staybook.local` |

## Cách chạy test

Test sử dụng H2 in-memory và `Clock` cố định (profile `test`), không cần MySQL:

```bash
mvn test
```

Hoặc trên Windows:

```powershell
.\mvnw.cmd test
```

## Cấu trúc thư mục

```text
staybook/
├─ docs/                        # SRS, ERD, kịch bản demo, AI log, hướng dẫn SMTP
├─ src/main/java/com/staybook/staybook/
│  ├─ StaybookApplication.java
│  ├─ config/                   # Security, Clock, Web, Scheduling, DevDataInitializer
│  ├─ common/                   # Exception handler, MoneyFormat
│  ├─ user/                     # User, Role, auth, profile, quên/đặt lại mật khẩu
│  ├─ room/                     # RoomType, Room, RoomBlock, SeasonPrice, Amenity, upload ảnh
│  ├─ pricing/                  # PricingService (tính giá đêm, cuối tuần, mùa, cọc)
│  ├─ booking/                  # Booking, StateMachine, CancellationPolicy, guest/staff controllers
│  ├─ payment/                  # Payment, Surcharge, PaymentLedger, InvoiceService
│  ├─ notification/             # EmailService & mẫu email
│  ├─ review/                   # Đánh giá sau trả phòng
│  ├─ report/                   # Báo cáo công suất, doanh thu, thống kê
│  ├─ audit/                    # AuditLog
│  ├─ setting/                  # Cấu hình hệ thống (tỷ lệ cọc, giữ chỗ, ngân hàng...)
│  └─ scheduler/                # BookingExpiryJob, CheckInReminderJob
├─ src/main/resources/
│  ├─ templates/                # Thymeleaf (layout, fragments, public, booking, staff, admin, error)
│  ├─ static/css/               # CSS tùy chỉnh (Bootstrap 5 & Chart.js qua WebJars)
│  ├─ messages.properties       # Chuỗi hiển thị tiếng Việt
│  └─ application*.properties   # Cấu hình chung, dev, test
└─ src/test/java/com/staybook/staybook/
```
