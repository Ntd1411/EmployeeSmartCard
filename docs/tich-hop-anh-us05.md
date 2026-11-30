# Hướng dẫn tích hợp ảnh thẻ 16 KiB cho US05 (Hồ sơ nhân viên) & US07 (Quản lý thẻ)

**Nhánh:** `feat/photo-integration` · **Giới hạn dung lượng:** tối đa **16.384 byte (16 KiB)** định dạng JPEG.

> **Lưu ý bảo mật:** Ảnh và đường truyền APDU hiện **chưa mã hóa AES** (phần mã hóa dữ liệu trên thẻ thuộc US09 của Hoàng). Chỉ dùng ảnh demo không chứa dữ liệu cá nhân thật trước khi ghép US09.
>
> **Giới hạn đồng bộ khi cài mới `jcsl`:** Ảnh nạp ở chế độ **Thẻ ảo nội bộ** được lưu bền tại `host/data/photos/<cardId>.jpg`. Tuy nhiên, nút **Cài 5 thẻ lên jcsl** (`deployMultiCards`) cài 5 instance applet **trắng** (chưa tự động đẩy ảnh từ `host/data/photos/` lên chip). Khi đang kết nối `jcsl`, `CardPhotoService.loadPhoto(...)` đọc trực tiếp từ chip nên sẽ báo `"chưa lưu ảnh"` cho đến khi nạp ảnh trong lúc đang kết nối `jcsl` (file ảnh trên host vẫn giữ nguyên khi ngắt kết nối quay về thẻ ảo).

---

## 1. Các thành phần đã chuẩn bị sẵn (dùng trực tiếp)

| Thành phần | File | Chức năng |
|---|---|---|
| Applet 16 KiB | `src/com/nhom11/smartcard/EmployeeCardApplet.java` | Lưu mảng cố định `16384` byte trên chip, yêu cầu thẻ `ACTIVE` và đã `VERIFY_PIN`. Đã build sẵn `deliverables/.../smartcard.cap` (cài được đủ 5 thẻ độc lập trên `jcsw.exe`). |
| Giao thức APDU | `host/src/com/nhom11/smartcard/host/provider/PhotoTransfer.java` | Các hàm `writePhoto`, `readPhoto`, `getPhotoSize`, `roundTrip` (chunk 128 byte). |
| Gateway `jcsl` | `host/src/com/nhom11/smartcard/host/provider/ApduSimulatorCardGateway.java` | `writeCardPhoto(cardId, jpegBytes)` và `readCardPhoto(cardId)` (hỗ trợ đa thẻ `CARD-001`..`CARD-005`). |
| Nén ảnh | `host/src/com/nhom11/smartcard/host/service/PhotoPreparation.java` | `prepare(Path file)` — đọc JPG/PNG/BMP/GIF (≤ 10 MiB), tự thu nhỏ và nén JPEG vừa `≤ 16.384 byte`. |
| **Service dùng chung** | `host/src/com/nhom11/smartcard/host/service/CardPhotoService.java` | Lưu bền tại `host/data/photos/<cardId>.jpg` ở chế độ thẻ ảo; tự động đồng bộ **chip trước → host sau** khi đang kết nối `jcsl`. |
| **Widget UI tái sử dụng** | `host/src/com/nhom11/smartcard/host/ui/EmployeePhotoWidget.java` | Khung ảnh 3×4 + nút chọn/lưu ảnh (chỉ `ADMIN`) + nút đọc lại ảnh + hiển thị dung lượng `x / 16384 byte`. |

---

## 2. Cách Nhi (US05) nhúng vào màn hình Hồ sơ nhân viên

`MainApp` đã khởi tạo sẵn `cardPhotoService` (`CardPhotoService`). Để hiển thị và cập nhật ảnh trên form hồ sơ nhân viên (US05), chỉ cần 3 dòng:

```java
// 1. Tạo widget (truyền cardPhotoService và callback updateSimulatorTrace nếu có)
EmployeePhotoWidget photoWidget = new EmployeePhotoWidget(cardPhotoService, updateSimulatorTrace);
profilePanel.add(photoWidget, BorderLayout.EAST);

// 2. Khi chọn nhân viên (hoặc đăng nhập USER), gắn thẻ tương ứng:
String cardId = cardPhotoService.findCardIdForEmployee(employee.getEmployeeId()).orElse(null);
photoWidget.setTargetCard(cardId, isAdmin); // isAdmin=true cho phép chọn/lưu ảnh; false chỉ xem
```

Nếu cần gọi trực tiếp tầng nghiệp vụ (không qua widget):
- Lưu ảnh từ file: `byte[] saved = cardPhotoService.prepareAndSave(cardId, imagePath);` *(yêu cầu quyền `ADMIN`, thẻ không `REVOKED`)*
- Đọc ảnh hiện tại: `Optional<byte[]> bytes = cardPhotoService.loadPhoto(cardId);`
- Chuyển thành `ImageIcon`: `ImageIcon icon = CardPhotoService.toPreviewIcon(bytes, 120, 150);`

---

## 3. Giao thức APDU ảnh 16 KiB (CLA = `0x80`, yêu cầu `ACTIVE` + `PIN`)

| Lệnh | INS | P1 / P2 | Data gửi | Phản hồi / Ghi chú |
|---|---|---|---|---|
| `INS_PHOTO_BEGIN` | `0x10` | Tổng độ dài ảnh (big-endian, `1..16384`) | rỗng | Bắt đầu phiên ghi mới (xóa trạng thái ảnh cũ). Sai độ dài → `0x6700`. |
| `INS_PHOTO_WRITE` | `0x11` | Offset hiện tại (big-endian) | Tối đa 128 byte/chunk | Phải ghi tuần tự đúng offset; sai thứ tự → `0x6985`. |
| `INS_PHOTO_FINISH` | `0x12` | `0x00` / `0x00` | rỗng | Chốt ảnh để cho phép đọc; ghi thiếu byte → `0x6985`. |
| `INS_PHOTO_READ` | `0x13` | Offset cần đọc (big-endian) | `Le` (tối đa 128) | Trả tối đa 128 byte ảnh; chưa có ảnh → `0x6985`. |
| `INS_PHOTO_INFO` | `0x14` | `0x00` / `0x00` | `Le = 2` | Trả 2 byte big-endian độ dài ảnh hiện có (`0x0000` nếu chưa lưu ảnh). |

**Status Words chung:** `0x9000` (OK), `0x6982` (chưa verify PIN), `0x6983` (thẻ `LOCKED`/`REVOKED`), `0x6985` (chưa có ảnh / sai thứ tự ghi).

---

## 4. Kiểm thử nhanh (2 phút cho An)

1. Mở Host App (refresh Eclipse trước), đăng nhập `ADMIN` → mở tab **`US04 · Tài khoản`**.
2. Ở khung **Ảnh thẻ nhân viên (JPEG ≤ 16 KiB)** phía dưới, chọn `CARD-001`, bấm **Chọn & lưu ảnh (≤ 16 KiB)** và chọn 1 ảnh demo bất kỳ → ảnh hiện lên khung 3×4 kèm số byte (`≤ 16384 byte`).
3. Đăng xuất và đăng nhập tài khoản `USER` gắn `EMP001` → vào tab **`US04 · Tài khoản`** xác nhận thấy đúng ảnh thẻ `CARD-001` (không có nút sửa/nạp ảnh).
4. *(Tùy chọn với `jcsl`)*: Đăng nhập `ADMIN`, bấm **Cài 5 thẻ lên jcsl**, nạp ảnh cho `CARD-001` → thanh APDU trace báo `PHOTO WRITE ... -> SW=9000`, bấm **Đọc lại ảnh** báo `PHOTO READ ... -> SW=9000`.
