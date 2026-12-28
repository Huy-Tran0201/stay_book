# Kịch bản Demo StayBook (8–10 phút)

## Chuẩn bị trước khi trình bày

1. Chạy ứng dụng ở profile `dev` (`mvn spring-boot:run -Dspring-boot.run.profiles=dev`).
2. Mở sẵn 2 cửa sổ trình duyệt:
   - Cửa sổ chính (Khách `guest1@staybook.local` hoặc ẩn danh khi cần đổi tài khoản).
   - Cửa sổ ẩn danh (Lễ tân `staff1@staybook.local` / Quản trị `admin@staybook.local`, hoặc khách `guest2@staybook.local`).
3. Mật khẩu chung cho mọi tài khoản mẫu: `Staybook@123`.

Dữ liệu mẫu đã có sẵn 20 phòng (Standard 101–106, Deluxe 201–208, Family 301–304, Suite 401–402), mùa giá **Deluxe "Cao điểm cuối năm" 20/12–05/01 (1.000.000 ₫/đêm)** và 15 đặt phòng phủ đủ 8 trạng thái. Riêng Suite có `BK-DEMO-015` giữ phòng `401` từ `hôm nay + 1` đến `hôm nay + 4` để chỉ còn phòng `402` trống.

---

## (a) Khách tìm phòng và thấy giá cuối tuần (~1 phút)

1. Mở `http://localhost:8080`.
2. Trên form tìm phòng, chọn:
   - **Ngày nhận**: Thứ 6 gần nhất (hoặc một khoảng có chứa đêm Thứ 6/Thứ 7, ví dụ `hôm nay` đến `hôm nay + 3`).
   - **Số khách**: `2`.
3. Bấm **Tìm phòng**.
4. Trên trang `/rooms`, chỉ ra:
   - Mỗi loại phòng hiển thị tổng tiền cả kỳ ở và giá trung bình/đêm.
   - Bấm **Xem chi tiết / Chọn phòng** ở **Deluxe** để xem giá từng đêm: đêm Thứ 6/Thứ 7 tự cộng phụ thu **10%** (nếu rơi vào `20/12–05/01`, giá nền là `1.000.000 ₫` nên đêm cuối tuần là `1.100.000 ₫`).

## (b) Đặt phòng, thấy đếm ngược giữ chỗ (~1 phút)

1. Từ kết quả tìm phòng, bấm chọn loại **Standard** (hoặc **Deluxe**) để sang bước **Thông tin** (`/booking/new`).
2. Nếu chưa đăng nhập, hệ thống chuyển sang `/login`. Đăng nhập bằng `guest2@staybook.local` / `Staybook@123` → tự quay lại đúng lựa chọn phòng cũ.
3. Kiểm tra bảng giá từng đêm, tổng tiền, tiền cọc (**30%**, làm tròn lên đến `1.000 ₫`) và chính sách hủy. (Nếu ngày nhận cách hiện tại dưới 48 giờ, tích ô xác nhận cảnh báo không hoàn cọc.)
4. Bấm xác nhận **Đặt phòng**.
5. Hệ thống chuyển sang `/booking/{code}/payment`: chỉ ra thanh tiến trình bước **Chuyển cọc**, mã **VietQR**, thông tin tài khoản, nội dung chuyển khoản là mã đặt phòng và **đồng hồ đếm ngược giữ chỗ 30 phút**.

## (c) Báo đã chuyển khoản (~30 giây)

1. Trên trang `/booking/{code}/payment`, bấm nút **Tôi đã chuyển khoản**.
2. Trang tải lại với thông báo xanh đã ghi nhận chuyển khoản; trạng thái chuyển sang **Chờ xác nhận cọc** (`AWAITING_CONFIRMATION`).
3. Vào **Đặt phòng của tôi** (`/my-bookings`) để thấy đơn mới nằm đầu danh sách với huy hiệu cam **Chờ xác nhận cọc**.

## (d) Lễ tân xác nhận cọc (~1 phút)

1. Ở cửa sổ lễ tân, đăng nhập `staff1@staybook.local` / `Staybook@123`.
2. Hệ thống mở **Bảng việc hôm nay** (`/staff/today`).
3. Chỉ ra mục **4. Chờ xác nhận cọc**:
   - Đơn `BK-DEMO-006` (tạo cách đây 26 giờ) được tô màu vàng cảnh báo **BR-18** (quá 24 giờ chưa xử lý).
   - Đơn vừa báo chuyển khoản ở bước (c) cũng xuất hiện ở đây.
4. Bấm vào đơn vừa tạo → nhập **Số tiền thực nhận** ≥ tiền cọc, chọn **Hình thức** (`Chuyển khoản`), bấm **Xác nhận cọc**.
5. Trạng thái chuyển sang **Đã xác nhận** (`CONFIRMED`); lịch sử sự kiện và sổ thanh toán ghi nhận giao dịch `DEPOSIT`.

## (e) Minh họa chống trùng: hai tab cùng đặt phòng cuối (~1 phút)

1. Dùng hai cửa sổ/tab riêng đăng nhập `guest1@staybook.local` và `guest2@staybook.local`.
   - *(Lưu ý: `guest1` đang có 2 đơn chờ xử lý trong dữ liệu mẫu, giới hạn BR-24 là 3 nên vẫn tạo thêm được 1 đơn mới.)*
2. Cả hai mở trang tìm phòng với **Ngày nhận** = `hôm nay + 1`, **Ngày trả** = `hôm nay + 4`, **Số khách** = `2`.
3. Cả hai bấm vào **Suite** (chỉ còn duy nhất phòng `402` trống do phòng `401` đã bị `BK-DEMO-015` giữ).
4. Điền thông tin ở cả hai tab rồi bấm **Đặt phòng** liên tiếp (càng sát nhau càng tốt).
5. Kết quả:
   - **Chỉ 1 tab thành công** và được chuyển sang trang thanh toán `/booking/{code}/payment`.
   - **Tab còn lại bị từ chối** với thông báo *"Loại phòng này vừa hết phòng trong các ngày bạn chọn. Vui lòng chọn ngày hoặc loại phòng khác."* (nhờ khóa `PESSIMISTIC_WRITE` trên `RoomType` trong giao dịch).

## (f) Nhận phòng, thêm phụ phí, thu tiền, trả phòng, in hóa đơn (~2 phút)

1. Ở cửa sổ lễ tân (`/staff/today`), chọn đơn **nhận hôm nay** `BK-DEMO-001` (phòng `101`, `CONFIRMED`).
2. Bấm **Nhận phòng**, nhập loại giấy tờ và 4 số cuối (ví dụ: `CCCD 4321`) → trạng thái chuyển sang **Đang ở** (`CHECKED_IN`).
3. Để demo trả phòng trọn vẹn ngay trong buổi: quay lại `/staff/today`, mở đơn **trả hôm nay** `BK-DEMO-003` (hoặc tiếp tục trên `BK-DEMO-001`):
   - Ở mục **Phụ phí**, thêm `"Nước ngọt & snack"`, số tiền `60.000` ₫.
   - Chỉ ra số **Còn phải thu** tăng lên tương ứng (công thức `totalRoomAmount + Σ Surcharge − paid`).
   - Thử bấm **Trả phòng** khi còn nợ → hệ thống chặn và báo còn phải thu.
   - Ở mục **Thanh toán**, ghi nhận khoản `EXTRA_PAYMENT` đúng bằng số tiền còn lại (hình thức `Tiền mặt`).
   - Bấm **Trả phòng** → trạng thái chuyển sang **Đã trả phòng** (`CHECKED_OUT`).
4. Bấm **In hóa đơn** (`/staff/bookings/{code}/invoice`) → trình bày bản in gọn gàng gồm chi tiết từng đêm, phụ phí, các khoản đã thu.

## (g) Hủy sớm và hủy sát giờ để thấy khác biệt hoàn cọc (~1 phút)

1. Ở cửa sổ khách (`guest1` hoặc `guest2`), mở **Đặt phòng của tôi** (`/my-bookings`):
   - Mở `BK-DEMO-010` (đã hủy sớm, cách ngày nhận > 48 giờ): chỉ ra **Số tiền đủ điều kiện hoàn** bằng 100% tiền cọc và đã có bút toán `REFUND`.
   - Mở `BK-DEMO-011` (đã hủy sát giờ, dưới 48 giờ): chỉ ra **Số tiền đủ điều kiện hoàn** là `0 ₫`.
2. *(Tùy chọn live)* Trên `BK-DEMO-002` (nhận hôm nay) hoặc một đơn `CONFIRMED` khác, mở `/my-bookings/{code}` để xem trước thông báo số tiền hoàn trước khi xác nhận hộp thoại hủy.

## (h) Sơ đồ phòng (~30 giây)

1. Ở cửa sổ lễ tân, bấm menu **Sơ đồ phòng** (`/staff/room-grid`).
2. Chỉ ra ma trận **hàng = phòng (101–402), cột = 14 ngày**, màu sắc phân biệt trống / giữ chỗ / đã xác nhận / đang ở / khóa-bảo trì.
3. Bấm vào một ô có màu bất kỳ (ví dụ ô của phòng `101` hoặc `202`) để mở thẳng trang chi tiết đặt phòng tương ứng.

## (i) Báo cáo công suất và doanh thu (~1 phút)

1. Đăng xuất lễ tân, đăng nhập `admin@staybook.local` / `Staybook@123`.
2. Bấm menu **Báo cáo** (`/admin/reports`).
3. Chọn khoảng ngày bao gồm `hôm nay - 7` đến `hôm nay + 7`.
4. Trình bày:
   - Biểu đồ **Công suất phòng theo ngày** (Chart.js).
   - Biểu đồ **Doanh thu theo ngày/tháng** (tính từ sổ `Payment`: `DEPOSIT + EXTRA_PAYMENT + ADJUSTMENT − REFUND`).
   - Bảng thống kê trạng thái đặt phòng, tỷ lệ hủy/không đến/hết hạn và nguồn đặt.
5. *(Nếu còn thời gian)* Mở thêm **Đánh giá** (`/admin/reviews`) để thấy đánh giá 5 sao của `BK-DEMO-013` và nút ẩn/hiện nhận xét.
