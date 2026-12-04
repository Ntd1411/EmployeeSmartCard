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

### 1.8. Cơ sở dữ liệu quan hệ SQLite nhúng (10 bảng)
- **Kiến trúc nhúng (`sqlite-jdbc-3.42.0.0.jar` + `host/data/smartcard.db`):** Không cần cài server MySQL/SQL Server riêng; vẫn đảm bảo chuẩn quan hệ SQL (`PRIMARY KEY`, `FOREIGN KEY` với `PRAGMA foreign_keys = ON`, `INDEX`, truy vấn bằng `PreparedStatement` chống SQL Injection).
- **10 bảng chính:**
  - 8 bảng nghiệp vụ nền: `employees`, `virtual_cards` (lưu cả `status`, `pin_verified`, `crypto_verified`, `photo_blob` 16 KiB), `areas`, `access_rules`, `temporary_grants`, `accounts`, `attendance_records` (có `seq AUTOINCREMENT` giữ thứ tự khi trùng giây), `access_logs`.
  - 2 bảng bảo mật thẻ (US07–US09): `card_security_profiles` (quan hệ 1–1 với `virtual_cards`) và `security_test_logs`.

### 1.9. Bảo mật thẻ mô phỏng PIN, AES-GCM & RSA-2048 (US07–US09)
- **Xác thực & quản lý PIN thẻ ảo (`CardPinService`, US08):**
  - Không lưu PIN bản rõ; lưu `pin_salt_b64` (16 byte) + `pin_hash_b64` (`PBKDF2WithHmacSHA256`, 210.000 vòng).
  - Đếm ngược `pin_tries_remaining` từ `3 → 0`; sai 3 lần liên tiếp thì đặt `pin_locked = 1` và từ chối mọi xác thực cho tới khi `ADMIN` mở khóa PIN (`UNBLOCK_PIN`).
- **Bọc khóa 2 tầng KEK–DEK & Mã hóa AES-GCM (`AesCardCipher`, `CardCryptoService`, US09):**
  - **DEK (Data Encryption Key, AES 128-bit ngẫu nhiên):** dùng để mã hóa hồ sơ thẻ (`cardId|employeeId|fullName|department|position|issuedAt`) bằng **`AES/GCM/NoPadding`** (IV 12 byte ngẫu nhiên, tag xác thực 128-bit, **AAD = `cardId`**).
  - **KEK (Key Encryption Key, 128-bit):** dẫn xuất từ mã PIN qua `PBKDF2WithHmacSHA256` (100.000 vòng + `aes_salt_b64`) để **bọc DEK** (`wrapped_dek_b64`). Khóa riêng RSA cũng được bọc bằng DEK.
  - **Lợi ích thiết kế 2 tầng:** Khi người dùng **đổi PIN**, hệ thống chỉ cần giải bọc 16 byte DEK bằng KEK cũ và bọc lại bằng KEK mới — không phải giải mã/mã hóa lại toàn bộ dữ liệu hồ sơ/ảnh.
  - **Cơ chế chống giả mạo của AES-GCM (AEAD):** Nếu kẻ gian sửa dù chỉ 1 bit bản mã hoặc copy bản mã sang thẻ khác (sai AAD `cardId`), giải mã sẽ ném `AEADBadTagException` → ghi nhận `FORGERY_DETECTED` và đặt `cryptoVerified = false`.
  - **Phân biệt giả mạo vs. lệch hồ sơ hợp lệ:** Nếu giải mã AES thành công nhưng `fullName`/`department`/`position` khác bảng `employees` (do US05 mới cập nhật nhân sự), hệ thống báo *cần đồng bộ lại hồ sơ lên thẻ* chứ không báo oan là thẻ giả.
- **Xác thực khóa công khai RSA-2048 Challenge-Response (`RsaCardAuthenticator`, US09):**
  - Mỗi thẻ có cặp khóa `RSA-2048`: Public Key (`X.509`) lưu phía Host, Private Key được bọc AES-GCM bằng DEK.
  - Khi xác thực: Host sinh **nonce ngẫu nhiên** → thẻ giải bọc Private Key (sau khi xác thực PIN) ký bằng **`SHA256withRSA`** → Host xác minh chữ ký bằng Public Key. Nonce ngẫu nhiên mỗi phiên giúp chống tấn công phát lại (**replay attack**).

### 1.10. Quản lý nhân viên & Xuất báo cáo CSV an toàn (US05–US06)
- **Bảo toàn toàn vẹn tham chiếu (`EmployeeManagementService`, US05):** Không cho xóa cứng nhân viên đã có thẻ ảo hoặc dữ liệu lịch sử (chấm công, tài khoản, quyền tạm); bắt buộc chuyển sang trạng thái *"Ngừng làm việc"* (`active = false`).
- **Xuất CSV an toàn (`AttendanceReportService`, US06):**
  - Ghi đầu file **UTF-8 BOM (`\uFEFF`)** để Microsoft Excel mở không bị lỗi font tiếng Việt.
  - Escape đúng chuẩn **RFC-4180** (bọc dấu `"` khi có dấu phẩy, xuống dòng, dấu ngoặc kép) và ghi atomic (`.csv.tmp` → `ATOMIC_MOVE`).
  - **Chống CSV Formula Injection:** tự thêm tiền tố `'` trước ô bắt đầu bằng `=`, `+`, `@`, hoặc `-<chữ>` để ngăn Excel thực thi công thức độc hại khi mở file xuất.
  - Siết phạm vi `USER` qua `resolveScopedEmployeeId(...)`: tài khoản thường chỉ xem và xuất dữ liệu của chính mình.

---

## 2. Thứ tự đọc Codebase tối ưu (đủ 13/13 US)

Nên đọc theo chiều **từ lõi chip đi ra giao diện** (6 chặng, mỗi chặng gắn với khối lý thuyết ở Mục 1):

1. **Chặng 1 — Lõi Java Card Applet (Chip):**
   - `src/com/nhom11/smartcard/EmployeeCardApplet.java`
   - `configurations/EmployeeSmartCard.conf`
2. **Chặng 2 — Mô hình dữ liệu (Models):**
   - `host/src/com/nhom11/smartcard/host/model/` (`Employee`, `VirtualCard`, `CardStatus`, `CardSecurityProfile`, `SecurityTestLog`, `Area`, `AccessRule`, `TemporaryGrant`, `AttendanceRecord`, `WorkShift`, `AccessAttemptLog`)
3. **Chặng 3 — Tầng CSDL SQLite, Giao tiếp thẻ & Mật mã (`db/`, `provider/`, `crypto/`):**
   - CSDL: `SqliteDatabase.java` → `SqliteEmployeeProvider`, `SqliteVirtualCardProvider`, `SqliteAccessPolicyProvider`, `SqliteAttendanceRepository`, `SqliteAccessLogRepository`, `SqliteCardSecurityRepository`
   - Giao tiếp thẻ: `CardGateway.java` → `SwitchableCardGateway.java` → `VirtualStoreCardGateway.java` → `PhotoTransfer.java` → `ApduSimulatorCardGateway.java`
   - Mật mã: `AesCardCipher.java`, `RsaCardAuthenticator.java`
4. **Chặng 4 — Tầng nghiệp vụ cốt lõi (`service/`):**
   - Bảo mật Host & vòng đời thẻ: `AccountService.java`, `CardLifecycleService.java`
   - Nhân sự & báo cáo (US05–06): `EmployeeManagementService.java`, `AttendanceReportService.java`
   - Thẻ, PIN, AES/RSA & Ảnh (US07–09): `CardIssuanceService.java`, `CardPinService.java`, `CardCryptoService.java`, `PhotoPreparation.java`, `CardPhotoService.java`
   - Chấm công & ra vào (US10–13): `AttendanceService.java`, `ShiftPairingService.java`, `AttendanceStatisticsService.java`, `AccessControlService.java`
5. **Chặng 5 — Tầng giao diện Swing (`ui/`):**
   - Điểm vào & điều phối phiên/vai trò: `MainApp.java` → `LoginPanel.java` → `AccountPanel.java`
   - Các tab chức năng: `AttendancePanel`, `ShiftCalculationPanel`, `AttendanceReportPanel`, `StatisticsPanel`, `AccessSimulationPanel`, `EmployeeManagementPanel`, `CardManagementPanel`, `SecuritySimulationPanel`, `AccessPolicyPanel`, `EmployeePhotoWidget`, `PinDialog`
6. **Chặng 6 — 14 bộ kiểm thử tự động (`host/test/com/nhom11/smartcard/host/`):**
   - `AccountServiceTest`, `CardLifecycleServiceTest`, `PolicyAuthorizationTest`, `AccessPolicyManagementTest`, `PhotoPreparationTest`, `PhotoTransferTest`, `CardPhotoServiceTest`, `SqliteDatabaseTest`, `EmployeeManagementServiceTest`, `AttendanceReportServiceTest`, `CardIssuanceServiceTest`, `CardPinServiceTest`, `CardCryptoSecurityTest`, `AttendanceAndAccessTest`.

---

## 3. Bộ câu hỏi vấn đáp trọng tâm (ôn nhanh trước buổi báo cáo)

1. **Tại sao không `new` object trong `EmployeeCardApplet.process()` và tại sao phải dùng `JCSystem.beginTransaction()`?**
   - Thẻ thông minh có EEPROM rất nhỏ và hạn chế thu gom rác (GC); cấp phát động liên tục sẽ làm cạn bộ nhớ và hỏng thẻ. `beginTransaction()`/`commitTransaction()` bảo vệ tính nguyên tử khi rút thẻ đột ngột (card tear) để không lưu dở dang nửa chừng.
2. **Mã hóa thông tin trên thẻ dùng thuật toán gì? Tại sao dùng mô hình 2 tầng KEK → DEK thay vì dùng khóa từ PIN mã hóa trực tiếp?**
   - Dùng **AES-GCM 128-bit** (vừa mã hóa vừa xác thực toàn vẹn qua tag 128-bit + AAD=`cardId`). Dùng 2 tầng giúp khi người dùng **đổi PIN** chỉ cần giải bọc và bọc lại 16 byte DEK bằng KEK mới, không phải mã hóa lại toàn bộ hồ sơ/ảnh.
3. **Làm sao phát hiện thẻ giả mạo hoặc bị sửa dữ liệu?**
   - 2 lớp: (1) Sửa byte bản mã AES-GCM hoặc gắn sang thẻ khác (sai AAD `cardId`) sẽ lỗi `AEADBadTagException` → `FORGERY_DETECTED`; (2) Xác thực **RSA-2048 Challenge-Response** (`SHA256withRSA`) ký nonce ngẫu nhiên — thẻ giả không có Private Key khớp Public Key trên Host sẽ bị từ chối, đồng thời nonce chống replay attack.
4. **Phần nào đang chạy thật trên chip `jcsl`/`jcsw.exe`, phần nào đang mô phỏng ở tầng Host/SQLite?**
   - **Đã chạy thật trên chip (`smartcard.cap`):** 5 thẻ độc lập theo AID (`112233445501`..`05`), `VERIFY_PIN` 3 lần sai (`0x20`), đổi/đọc trạng thái thẻ (`0x30`/`0x34`), bitmask 32 khu vực (`0x32`), chấm công (`0x40`/`0x42`), kiểm tra ra vào (`0x50`), và lưu/đọc ảnh 16 KiB (`0x10`–`0x14`).
   - **Đang chạy mô phỏng ở Host/SQLite (dự kiến đồng bộ thêm xuống chip ở Mốc Lần 2):** đổi/mở khóa PIN mở rộng (`0x22`/`0x24`), lưu hồ sơ AES-GCM và ký RSA trực tiếp trên chip (`0x60..0x66`).
5. **Tại sao lưu ảnh tối đa 16 KiB và phải cắt thành từng mảnh 128 byte?**
   - EEPROM thẻ nhỏ (cài 5 thẻ × 16 KiB = 80 KiB vừa đủ trên `jcsw.exe`), còn gói Short APDU chỉ chở tối đa 255 byte nên phải phân mảnh 128 byte qua chuỗi `BEGIN → WRITE* → FINISH` và `INFO → READ*`.
6. **Tại sao khi đồng bộ trạng thái thẻ/ảnh với `jcsl` lại gửi xuống chip trước rồi mới lưu Host?**
   - Để tránh lệch trạng thái giữa 2 phía: nếu mất kết nối hoặc chip từ chối (VD `0x6985` khi cố mở lại thẻ `REVOKED`), Host không ghi đè dữ liệu cũ.
7. **Mật khẩu tài khoản Host (US04) và PIN thẻ ảo (US08) được bảo vệ thế nào? Chống chiếm quyền khi phiên `ADMIN` đang mở ra sao?**
   - Đều lưu bằng `PBKDF2WithHmacSHA256` (210.000 vòng + salt ngẫu nhiên 16 byte), so sánh constant-time `MessageDigest.isEqual`, không lưu bản rõ. Chống chiếm quyền bằng: (a) `ADMIN` không được đổi mật khẩu người khác (chính chủ tự đổi), (b) thao tác tạo/nâng-hạ quyền/xóa `ADMIN` bắt buộc **step-up re-authentication** (nhập lại mật khẩu `ADMIN` hiện tại), (c) cấm xóa `ADMIN` cuối cùng.
8. **Tại sao `ADMIN` có thể chọn mọi thẻ ở US10/US12, trong khi `USER` chỉ thấy dữ liệu của chính mình?**
   - Trong đồ án, màn hình `ADMIN` kiêm công cụ mô phỏng đầu đọc để demo nhanh các kịch bản (thẻ khóa, thu hồi, ca thiếu giờ) trên 1 cửa sổ; còn ở chế độ `USER`, hệ thống lọc chặt theo `employeeId` gắn với tài khoản và ẩn toàn bộ nút chỉnh giờ/tua ngày/đổi trạng thái. Ngoài thực tế, `ADMIN` chỉ xem báo cáo/thống kê (Separation of Duties).
