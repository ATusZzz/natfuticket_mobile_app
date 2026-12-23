# NATFU Ticket cho Android

Ứng dụng dùng Kotlin, Jetpack Compose Material 3, ViewModel, StateFlow và Coroutines. Dữ liệu được lưu trên PostgreSQL qua API HTTPS tại `https://api.natfuticket.phucng.dev`. Ứng dụng không lưu mật khẩu, cookie hoặc mã QR vào tệp.

## Chạy dự án

Mở thư mục `mobile_app` trong Android Studio với JDK 17 hoặc 21 và Android SDK 36. Thiết bị chạy Android 8.0 (API 26) trở lên. Gradle Wrapper đã có sẵn.

```powershell
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
.\gradlew.bat :app:connectedDebugAndroidTest
```

Lệnh thứ hai dùng thiết bị Android hoặc trình giả lập. Tệp cài đặt nằm tại `app/build/outputs/apk/debug/app-debug.apk`. Đây là bản debug để kiểm thử.

## Phạm vi sử dụng

- Organizer xem và lọc sự kiện của mình, lịch diễn, lượng vé, trạng thái bán, đơn và chi tiết đơn, doanh thu, thống kê, nhân viên, tiến độ và soát vé. Đặt lại mật khẩu, vô hiệu hóa nhân viên và hủy sự kiện đều yêu cầu xác nhận. Các thay đổi có hiệu lực trên máy chủ.
- Staff vào thẳng sự kiện duy nhất được phân công. Khi có nhiều suất, phải chọn một suất trước khi soát. Chuyển suất chỉ xóa mã đang chờ xác nhận. Vé vẫn thuộc suất đã phát hành.
- Có thể quét QR hoặc nhập mã, sau đó nhấn **"Xác nhận check-in"**. Mỗi vé chỉ được vào một lần. Không ghi nhận lượt ra. Nếu mạng bị gián đoạn khi xác nhận, ứng dụng không tự gửi lại yêu cầu.
- Chỉ Organizer được tạo tài khoản Staff (UC32) qua **"Quản lý sự kiện"** → **"Nhân viên"** → **"Tạo tài khoản nhân viên"**. Tài khoản mới gắn với đúng sự kiện đang mở. Staff chỉ soát vé và xem tiến độ cho sự kiện được giao.
- Ứng dụng không có đăng ký công khai hoặc tạo sự kiện. Các vai trò khác được hướng dẫn về web.
- Nhấn **"Quên mật khẩu?"** để nhận OTP qua email đã xác thực. App dùng thời hạn OTP và thời gian gửi lại do máy chủ trả về. Đặt lại mật khẩu xong, người dùng đăng nhập lại bằng mật khẩu mới.
- Phiên chỉ được giữ trong bộ nhớ. Khi máy chủ trả về 401, người dùng cần đăng nhập lại. Cần kết nối mạng khi soát vé.

## Phụ thuộc máy chủ

Cần triển khai backend có các thay đổi nhánh `staff` trước khi dùng chức năng Staff. Dùng `database/natfu_ticket.sql` trong backend cho cả khởi tạo và nâng cấp Staff. Với database NATFU có sẵn, script bỏ qua dữ liệu mẫu và dừng nếu phát hiện tài khoản Staff được phân công nhiều lần.

| API | Mục đích |
| --- | --- |
| GET /api/auth/csrf, POST /api/auth/login, GET /api/auth/me | Nhận cookie và xác định vai trò |
| POST /api/auth/forgot-password, POST /api/auth/reset-password | Yêu cầu OTP và xác nhận mật khẩu mới |
| GET /api/staff/event | Lấy một sự kiện và lịch suất theo phiên |
| GET /api/staff/event/check-in-progress | Xem toàn sự kiện hoặc thêm tham số showId cho một suất |
| GET /api/organizer/events | Lấy danh sách sự kiện thuộc quyền quản lý |
| POST /api/organizer/events/{eventId}/staff | Organizer tạo tài khoản Staff cho sự kiện đang quản lý |
| POST /api/check-in | Gửi eventId, showId và một trong hai trường qrToken hoặc ticketCode |
| POST /api/auth/logout | Kết thúc phiên |

Kiểm thử hợp đồng dùng MockWebServer. Kiểm thử Compose dùng dữ liệu giả lập cho khôi phục mật khẩu, Organizer và Staff. Các kiểm thử này không gửi email, dùng vé thật hay đổi mật khẩu trên máy chủ.

Giao diện dùng Be Vietnam Pro như web. Giấy phép SIL Open Font License đi kèm trong `app/src/main/assets/licenses/BeVietnamPro-OFL.txt`.
