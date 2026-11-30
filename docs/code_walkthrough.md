# Code Walkthrough — Lý thuyết nền tảng & Thứ tự đọc Codebase

Tài liệu này tóm tắt **các khối lý thuyết cốt lõi** được dùng trong dự án `EmployeeSmartCard` và **thứ tự đọc codebase tối ưu** để nắm kiến trúc nhanh (đồng thời phục vụ ôn tập vấn đáp 4 điểm).

---

## 1. Các khối lý thuyết chi tiết cần nắm trước khi đọc code

### 1.1. Java Card Applet & Môi trường thực thi trên chip
- **Vòng đời Applet (`install` → `select` → `process` → `deselect`):**
  - `install(...)` chạy **1 lần duy nhất** khi cài đặt applet vào chip → toàn bộ bộ nhớ (`OwnerPIN`, mảng `areaPermissionMask`, `attendanceBuffer`, `photoBuffer`) được cấp phát cố định ngay trong constructor; **tuyệt đối không `new` object trong `process(APDU)`** để tránh cạn EEPROM và tránh GC trên thẻ thông minh.
  - `deselect()` tự động gọi `pin.reset()` để xóa trạng thái đã xác thực PIN khi rời khỏi thẻ/chuyển sang AID khác.
- **Bộ nhớ bền vững (EEPROM/Flash) & Giao dịch nguyên tử (`JCSystem.beginTransaction` / `commitTransaction`):**
  - Thẻ thật có thể bị rút đột ngột giữa chừng (card tear). Các thao tác cập nhật nhiều biến trạng thái liên quan nhau (như ghi chấm công vào vòng đệm + tăng `punchCounter` + đổi `currentShiftState`, hoặc `beginPhoto`/`finishPhoto`) được bọc trong `beginTransaction()` / `commitTransaction()` để đảm bảo **hoặc lưu trọn vẹn, hoặc không đổi gì**.
- **`OwnerPIN` (xác thực PIN có đếm ngược):**
  - Chuẩn `javacard.framework.OwnerPIN(tryLimit=3, maxSize=8)`. Nhập sai trừ bộ đếm, trả `0x63Cx` (`x` là số lần còn lại). Sai đủ 3 lần → `triesRemaining == 0`, khóa PIN (`0x6983`).
- **Bộ đệm vòng cố định (Circular Buffer) & Bitmask 32-bit:**
  - Lịch sử chấm công trên chip lưu trong mảng tĩnh `16 * 6 = 96 byte` (`MAX_ATTENDANCE_ENTRIES = 16`, mỗi bản ghi 6 byte: 1 byte loại sự kiện + 4 byte Unix timestamp big-endian + 1 byte mã khu vực), ghi đè xoay vòng bằng modulo `nextWriteIndex = (nextWriteIndex + 1) % 16`.
  - Quyền khu vực trên chip nén gọn thành **4 byte = 32 bit** (hỗ trợ tối đa 32 khu vực `1..32`): kiểm tra bit bằng dịch bit `byteIdx = (areaId - 1) >> 3`, `bitMask = 1 << ((areaId - 1) & 7)`.

### 1.2. Giao thức ISO 7816-4 APDU & Mã Status Word (SW)
- **Cấu trúc C-APDU (Command APDU):** `[CLA] [INS] [P1] [P2] [Lc] [Data...] [Le]`
  - `CLA = 0x00`: lệnh chuẩn ISO (VD `00 A4 04 00 <AID>` là `SELECT` applet).
  - `CLA = 0x80`: lệnh riêng của ứng dụng (proprietary) trong `EmployeeCardApplet`.
- **Cấu trúc R-APDU (Response APDU):** `[Response Data...] [SW1] [SW2]`
- **Bảng lệnh `INS` của dự án:**
  - `0x10..0x14`: Ghi/đọc ảnh 16 KiB (`BEGIN`, `WRITE`, `FINISH`, `READ`, `INFO`).
  - `0x20`: `VERIFY_PIN` (trên APDU trace của host luôn bị che thành `[REDACTED]`).
  - `0x30` / `0x34`: Đổi / đọc trạng thái thẻ (`ACTIVE=0x00`, `LOCKED=0x01`, `REVOKED=0x02`).
  - `0x32`: Ghi bitmask khu vực 32-bit.
  - `0x40` / `0x42`: Ghi chấm công / đọc bản ghi chấm công gần nhất.
  - `0x50`: Kiểm tra quyền vào khu vực trên chip.
- **Các mã SW quan trọng:**
  - `0x9000`: Thành công.
  - `0x63Cx`: Sai PIN, còn `x` lần thử.
  - `0x6700`: Sai độ dài dữ liệu (`SW_WRONG_LENGTH`).
  - `0x6982`: Chưa xác thực PIN (`SW_SECURITY_STATUS_NOT_SATISFIED`).
  - `0x6983`: Thẻ bị khóa/thu hồi hoặc khóa PIN.
  - `0x6985`: Điều kiện nghiệp vụ không thỏa (`SW_CONDITIONS_NOT_SATISFIED` — VD mở lại thẻ `REVOKED`, check-out khi chưa check-in, đọc ảnh khi chưa có ảnh).
  - `0x6A80`: Dữ liệu không hợp lệ (`SW_WRONG_DATA`).
  - `0x6A82`: Không tìm thấy applet/AID.
  - `0x6E00`: `CLA` không được hỗ trợ (VD lệnh `SELECT` `CLA=0x00` rơi vào applet cũ khi dò AID chưa cài).

### 1.3. Java Card Simulator (`jcsl`/`jcsw`), `javax.smartcardio` & Đa thẻ AID
- **Mô hình kết nối:** `jcsw.exe` mở socket TCP `127.0.0.1:9025` (chỉ nhận **1 client cùng lúc**). Host nạp động `socketprovider.jar` và `amservice.jar` qua `URLClassLoader` (reflection) để kết nối mà không phụ thuộc cứng đường dẫn lúc biên dịch.
- **Đa thẻ độc lập (Multi-instance AID):** 1 file `.cap` (package AID `112233445511`, applet class AID `1122334455`) được cài thành 5 instance độc lập có AID `112233445501`..`112233445505` tương ứng `CARD-001`..`CARD-005` thông qua GlobalPlatform `AMService`. Mỗi instance có bộ nhớ EEPROM, `OwnerPIN`, `cardStatus`, `photoBuffer` tách biệt hoàn toàn.
- **Mẫu thiết kế Gateway (`CardGateway` + `SwitchableCardGateway`):** Cho phép chuyển nóng giữa chế độ **Thẻ ảo nội bộ** (`VirtualStoreCardGateway`) và **Simulator `jcsl`** (`ApduSimulatorCardGateway`) mà không phải sửa code tầng nghiệp vụ (`AttendanceService`, `AccessControlService`).

### 1.4. Bảo mật phía Host (US04) — Mật khẩu, Phân quyền & Phòng thủ nhiều lớp
- **Dẫn xuất khóa mật khẩu (`PBKDF2WithHmacSHA256`):**
  - Không lưu mật khẩu bản rõ, không dùng hash nhanh (MD5/SHA-256 trần).
  - Sinh **salt ngẫu nhiên 16 byte** riêng cho từng tài khoản + **210.000 vòng lặp** + đầu ra 256 bit → chống rainbow table và làm chậm brute-force.
  - So sánh hash bằng `MessageDigest.isEqual(...)` (constant-time) để tránh timing attack; xóa sạch mảng `char[]` mật khẩu trong khối `finally`.
- **Phòng thủ nhiều lớp (Defense-in-Depth):**
  - **UI Gate:** `CardLayout` khóa ở màn hình `LoginPanel` trước khi vào `WORKSPACE`; tách giao diện `USER` (chỉ thấy dữ liệu của chính `employeeId` gắn kết, ẩn thanh công cụ/giả lập) và `ADMIN`.
  - **Service Guard:** mọi thao tác quản trị đều kiểm tra `requireAdmin` ngay trong service/provider (ném `SecurityException` dù bị gọi trực tiếp không qua UI).
- **Tự đổi mật khẩu & Step-up Re-authentication:**
  - `ADMIN` không được sửa mật khẩu tài khoản khác; chính chủ tự đổi qua `changeOwnPassword` (xác minh mật khẩu cũ).
  - Các thao tác nhạy cảm lên tài khoản `ADMIN` (tạo `ADMIN`, nâng/hạ quyền `ADMIN`, xóa `ADMIN`) bắt buộc nhập lại mật khẩu của `ADMIN` đang đăng nhập (`requireAdminPassword`) để chống chiếm quyền từ phiên mở sẵn.
  - Luôn bảo vệ **quản trị viên cuối cùng** (`adminCount() == 1`).
- **Atomic Write & Fail-Closed:**
  - Mọi file TSV/JPG (`accounts.tsv`, `card_statuses.tsv`, `access_policies.tsv`, `photos/*.jpg`) đều ghi ra file `.tmp` rồi `ATOMIC_MOVE` thay thế → tránh hỏng file nếu mất điện/crash.
  - File cấu hình bị hỏng sẽ **fail-closed** (báo lỗi và giữ nguyên file gốc, không âm thầm ghi đè).

### 1.5. Vòng đời thẻ (US03) & Đồng bộ Chip-trước, Host-sau
- **Máy trạng thái (State Machine):** `ACTIVE ↔ LOCKED`, `ACTIVE/LOCKED → REVOKED`. `REVOKED` là trạng thái cuối bất khả nghịch. Rời `ACTIVE` luôn reset PIN.
- **Chiến lược nhất quán 2 phía (`CardStatusSyncHook`, `PhotoSyncHook`):** Khi đang nối `jcsl`, luôn gửi APDU xuống chip **trước**; chỉ lưu xuống file Host khi chip trả `SW=0x9000`. Nếu chip lỗi/mất kết nối, Host giữ nguyên để không bao giờ lệch trạng thái.

### 1.6. Xử lý & Truyền ảnh 16 KiB qua APDU
- **Chuẩn bị ảnh (`PhotoPreparation`):** Kiểm tra kích thước file (≤ 10 MiB) và tổng điểm ảnh (≤ 20M pixel — chống decompression bomb), vẽ lại lên canvas RGB nền trắng (xử lý PNG trong suốt), lặp giảm cạnh (`256 → 192 → 144 → 108 → 80`) × mức nén JPEG (`0.85 → 0.7 → 0.55 → 0.4`) cho đến khi `bytes.length <= 16384`.
- **Phân mảnh (Chunking) 128 byte:** Do giới hạn gói APDU ngắn (Short APDU tối đa 255 byte data) và bộ đệm truyền trên thẻ, ảnh được cắt thành các mảnh `128 byte` theo chuỗi `BEGIN (0x10) → WRITE* (0x11) → FINISH (0x12)`, và đọc lại qua `INFO (0x14) → READ* (0x13)`. Dữ liệu chỉ mở đọc sau khi `FINISH` xác nhận đủ số byte kỳ vọng.

### 1.7. Nghiệp vụ Quyền truy cập (US01–02) & Chấm công (US10–13)
- **Thứ tự đánh giá ra vào (7 bước quyết định tất định trong `AccessControlService`):** Tồn tại thẻ → Trạng thái thẻ (`LOCKED`/`REVOKED`) → Kiểm tra PIN/AES-RSA mô phỏng + gọi `CardGateway` → Tồn tại nhân viên & khu vực → Quy tắc cố định theo Phòng ban/Chức vụ (`AND`/`OR`, US01) → Quyền tạm thời theo khung `[start, end]` bao gồm 2 biên (US02) → Từ chối mặc định (`NO_PERMISSION`).
- **Ghép cặp ca & chống quẹt đúp (`AttendanceService` / `ShiftPairingService`):** Chống debounce 60 giây, giữ đúng thứ tự bản ghi khi trùng giây, tự phân loại ca `COMPLETE`, `MISSING_CHECK_OUT`, `MISSING_CHECK_IN`, `INVALID_ORDER` để phục vụ tính giờ (US11) và thống kê (US13).

---

## 2. Thứ tự đọc Codebase tối ưu

Nên đọc theo chiều **từ lõi chip đi ra giao diện** (6 chặng, mỗi chặng hiểu xong lý thuyết tương ứng ở Mục 1):

1. **Chặng 1 — Lõi Java Card Applet (Chip):**
   - `src/com/nhom11/smartcard/EmployeeCardApplet.java`
   - `configurations/EmployeeSmartCard.conf`
2. **Chặng 2 — Mô hình dữ liệu (Models):**
   - `host/src/com/nhom11/smartcard/host/model/` (`Employee`, `VirtualCard`, `CardStatus`, `Area`, `AccessRule`, `TemporaryGrant`, `AttendanceRecord`, `WorkShift`, `AccessAttemptLog`)
3. **Chặng 3 — Tầng giao tiếp thẻ & Lưu trữ (Providers & Repositories):**
   - `CardGateway.java` → `SwitchableCardGateway.java` → `VirtualStoreCardGateway.java`
   - `PhotoTransfer.java` → `ApduSimulatorCardGateway.java`
   - `FileAccessPolicyProvider.java`, `FileAttendanceRepository.java`, `FileAccessLogRepository.java`
4. **Chặng 4 — Tầng nghiệp vụ cốt lõi (Services):**
   - Bảo mật & vòng đời: `AccountService.java`, `CardLifecycleService.java`
   - Ảnh 16 KiB: `PhotoPreparation.java`, `CardPhotoService.java`
   - Chấm công & ra vào: `AttendanceService.java`, `ShiftPairingService.java`, `AttendanceStatisticsService.java`, `AccessControlService.java`
5. **Chặng 5 — Tầng giao diện Swing (UI):**
   - Điểm vào & điều phối phiên/vai trò: `MainApp.java` → `LoginPanel.java` → `AccountPanel.java`
   - Các màn hình chức năng: `AttendancePanel.java`, `ShiftCalculationPanel.java`, `StatisticsPanel.java`, `AccessSimulationPanel.java`, `AccessPolicyPanel.java`, `EmployeePhotoWidget.java`
6. **Chặng 6 — Bộ kiểm thử tự động (Tests — cách nhanh nhất để xem kịch bản đầu vào/đầu ra):**
   - `host/test/com/nhom11/smartcard/host/`: `AccountServiceTest`, `CardLifecycleServiceTest`, `PolicyAuthorizationTest`, `AccessPolicyManagementTest`, `PhotoPreparationTest`, `PhotoTransferTest`, `CardPhotoServiceTest`, `AttendanceAndAccessTest`.
