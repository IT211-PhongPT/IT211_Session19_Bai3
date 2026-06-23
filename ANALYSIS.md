# Phân Tích Bảo Mật & Tối Ưu Quy Trình Refresh Token - Bài Tập 3

## 1. Đánh giá cơ chế quản lý Refresh Token hiện tại

### Các hạn chế chính
1. **Thiếu liên kết định danh thiết bị (`deviceId`)**:
   - Ở cơ chế ban đầu, thực thể `RefreshToken` chỉ ánh xạ trực tiếp `1-1` với thực thể `User`. Điều này đồng nghĩa với việc mỗi tài khoản người dùng chỉ có duy nhất **một** Refresh Token hoạt động tại bất kỳ thời điểm nào.
   - Khi người dùng đăng nhập trên thiết bị thứ hai (ví dụ: máy tính bảng), token của thiết bị thứ nhất (ví dụ: điện thoại) sẽ bị ghi đè hoặc vô hiệu hóa. Người dùng buộc phải đăng nhập lại trên thiết bị cũ, gây trải nghiệm người dùng rất kém.
2. **Hạn chế của API đăng xuất đơn lẻ**:
   - Khi đăng xuất, hệ thống chỉ đơn thuần xóa dòng token tương ứng được gửi lên. Nếu người dùng bị mất thiết bị (ví dụ: mất điện thoại) và muốn đổi mật khẩu hoặc click "Đăng xuất khỏi tất cả thiết bị" từ máy tính để bảo vệ tài khoản, hệ thống cũ không có cách nào thu hồi các token trên các thiết bị khác vì không lưu trữ thông tin liên kết thiết bị.
3. **Lãng phí tài nguyên DB do tích tụ token hết hạn**:
   - Các Refresh Token đã hết hạn không tự động biến mất khỏi database mà vẫn tồn tại dưới dạng rác dữ liệu. Khi cơ sở dữ liệu lớn lên tới hàng triệu bản ghi, việc truy vấn tìm kiếm token sẽ bị chậm đáng kể và lãng phí bộ nhớ lưu trữ.

---

## 2. Giải pháp cải tiến đã triển khai

### Thay đổi cấu trúc cơ sở dữ liệu & Entity
* **Mở rộng `RefreshToken` với `deviceId`**: Thêm trường `deviceId` (kiểu dữ liệu `String`) vào bảng `refresh_tokens` để liên kết mỗi token phát hành với một phiên phần cứng/trình duyệt cụ thể.
* **Chuyển đổi quan hệ**: Thay đổi quan hệ giữa `RefreshToken` và `User` từ `@OneToOne` thành `@ManyToOne` để cho phép một tài khoản người dùng duy trì đồng thời nhiều phiên làm việc an toàn trên nhiều thiết bị khác nhau.

### Quy trình Đăng xuất tối ưu
1. **Đăng xuất thiết bị hiện tại (`/api/auth/logout`)**:
   - Nhận vào `userId` và `deviceId`.
   - Thực hiện xóa bản ghi Refresh Token khớp chính xác cặp khóa `(userId, deviceId)`. Phiên làm việc trên các thiết bị khác của người dùng vẫn hoạt động bình thường mà không bị ảnh hưởng.
2. **Đăng xuất tất cả thiết bị (`/api/auth/logoutAllDevices`)**:
   - Nhận vào `userId`.
   - Thực hiện xóa toàn bộ các bản ghi Refresh Token liên kết với `userId` trong database, ngay lập tức chấm dứt mọi phiên làm việc đang hoạt động của người dùng trên toàn bộ các thiết bị.

---

## 3. Phác thảo cơ chế tự động dọn dẹp Refresh Token hết hạn

### Tên phương thức & Vị trí triển khai
* **Tên phương thức**: `cleanupExpiredTokens()`
* **Vị trí**: Nằm trong `RefreshTokenService`.

### Logic triển khai
```java
@Transactional
public int cleanupExpiredTokens() {
    Instant now = Instant.now();
    return refreshTokenRepository.deleteExpiredTokens(now);
}
```
* **Câu lệnh truy vấn tương ứng trong Repository**:
```java
@Transactional
@Modifying
@Query("DELETE FROM RefreshToken r WHERE r.expiryDate < :now")
int deleteExpiredTokens(Instant now);
```

### Cách thức tích hợp chạy tự động
* Sử dụng bộ lập lịch công việc của Spring Framework (`@Scheduled`) để tự động kích hoạt tiến trình chạy ngầm dọn dẹp định kỳ vào ban đêm (ví dụ: lúc 2 giờ sáng mỗi ngày) khi lưu lượng hệ thống thấp để không ảnh hưởng đến hiệu năng:
```java
@Scheduled(cron = "0 0 2 * * ?")
public void scheduleCleanup() {
    int deletedCount = refreshTokenService.cleanupExpiredTokens();
    log.info("Đã dọn dẹp thành công {} refresh token hết hạn", deletedCount);
}
```
