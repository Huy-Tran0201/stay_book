# Cấu hình Gmail SMTP cho StayBook (Windows PowerShell)

Hướng dẫn này không lưu App Password. Mỗi lần mở PowerShell mới, chạy các lệnh dưới đây trong thư mục gốc của dự án trước khi khởi động StayBook.

1. Nhập Gmail đã tạo App Password:

   ```powershell
   $env:MAIL_USERNAME = Read-Host "Nhập địa chỉ Gmail gửi"
   ```

2. Nhập App Password. Khi được hỏi, nhập đủ 16 ký tự rồi nhấn Enter một lần. Ký tự không hiện trên màn hình là bình thường.

   ```powershell
   $secure = Read-Host "Nhập App Password" -AsSecureString
   $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
   try {
       $env:MAIL_PASSWORD = [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) -replace '\s', ''
   } finally {
       [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr)
       $secure.Dispose()
   }
   ```

3. Kiểm tra mà không in mật khẩu:

   ```powershell
   if ([string]::IsNullOrWhiteSpace($env:MAIL_USERNAME)) { throw "MAIL_USERNAME chưa được nhập." }
   if ([string]::IsNullOrEmpty($env:MAIL_PASSWORD) -or $env:MAIL_PASSWORD.Length -ne 16) {
       throw "App Password phải đủ 16 ký tự, không tính dấu cách."
   }
   "MAIL_USERNAME đã đặt: True"
   "Độ dài MAIL_PASSWORD: $($env:MAIL_PASSWORD.Length)"
   ```

   Kết quả cần là `True` và độ dài `16`. Không gửi App Password vào chat, không ghi vào mã nguồn và không commit lên GitHub.

4. Trong cùng cửa sổ PowerShell, khởi động ứng dụng:

   ```powershell
   .\mvnw.cmd spring-boot:run
   ```

   Nếu ứng dụng đang chạy, dừng nó trước bằng `Ctrl+C`. Để kiểm tra gửi email, tạo booking mới với địa chỉ người nhận thật; booking cũ không tự gửi lại thư.

App Password có thể giữ trong Tài khoản Google để dùng lần sau; không cần tạo lại mỗi lần. Tuy nhiên, biến `$env:` chỉ tồn tại trong cửa sổ PowerShell hiện tại, nên cần nhập lại khi mở cửa sổ mới. Nếu không còn cần StayBook gửi email, thu hồi App Password trong Tài khoản Google; sau khi thu hồi, SMTP sẽ không đăng nhập được nữa.
