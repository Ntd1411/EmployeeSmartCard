# Kế hoạch triển khai chi tiết — `US07`, `US08`, `US09` (Bản đã rà soát)

**Người phụ trách:** Nguyễn Huy Hoàng (`CT070221`)  
**Phạm vi phụ trách:** Tạo & quản lý thẻ nhân viên mô phỏng (`US07`), Xác thực thẻ bằng mã PIN (`US08`), Mô phỏng bảo mật thẻ bằng AES và RSA chống giả mạo (`US09`).  
**Tổng khối lượng:** `3 User Story` · `13 SP` (`Tuần 1: 8 SP` · `Tuần 2: 5 SP`).

---

## 1. Tổng quan mục tiêu, Yêu cầu & Hiện trạng dự án

### 1.1. Bảng tổng hợp User Story phụ trách (theo `docs/phan-cong-cong-viec.md`)

| ID | User Story | Sprint | SP | Tiêu chí nghiệm thu gốc | Liên kết tiêu chí chấm điểm (`docs/yeu-cau-de-tai-2026.md`) |
|---|---|---|---:|---|---|
| `US07` | Tạo và quản lý thẻ nhân viên mô phỏng | Tuần 1 | 5 | Tạo thẻ ảo gắn nhân viên, hiển thị mã thẻ và trạng thái; không dùng phần cứng | Khởi tạo thẻ (`0.5đ`), Giao diện quản lý thẻ & tích hợp ảnh 16 KiB |
| `US08` | Xác thực thẻ bằng mã PIN | Tuần 1 | 3 | Nhập PIN để xác thực thẻ ảo; từ chối khi PIN sai | Xác thực PIN, giới hạn số lần sai, thay đổi mã PIN & bảo vệ/mã hóa PIN (`0.5đ`) |
| `US09` | Mô phỏng bảo mật thẻ bằng AES và RSA | Tuần 2 | 5 | Mã hóa/xác minh bằng AES và RSA trong mô phỏng; phát hiện dữ liệu sai hoặc giả mạo theo kịch bản thử nghiệm | Mã hóa thông tin AES bằng khóa tạo từ PIN (`1.0đ`), Tạo cặp khóa RSA (`0.5đ`), Xác thực theo chức năng (`0.5đ`) |

### 1.2. Ranh giới mô phỏng & Nguyên tắc kiến trúc
- **Không dùng phần cứng:** Thẻ hoạt động hoàn toàn dưới dạng thẻ ảo trên máy tính (chế độ **Thẻ ảo nội bộ** mặc định trên CSDL SQLite `host/data/smartcard.db`) và tùy chọn kết nối **Java Card Simulator (`jcsl`/`jcsw.exe`)** thông qua `SwitchableCardGateway`. Không dùng thẻ vật lý/NFC hay đầu đọc phần cứng; không khẳng định mức độ an toàn phần cứng.
- **Tái sử dụng tối đa hạ tầng đã có trong repo:** Không viết lại những phần đã hoàn thành ở `US01`–`US04` và `US10`–`US13`; nối trực tiếp vào `VirtualCardProvider`, `CardLifecycleService`, `CardPhotoService`, `AttendanceService`, `AccessControlService` và `EmployeeCardApplet.java`.
- **Bảo mật dữ liệu (theo `AGENTS.md`):** Tuyệt đối không lưu PIN bản rõ, không lưu khóa AES/RSA riêng ở dạng thô không bảo vệ trong log hoặc CSDL, không ghi PIN/key/payload nhạy cảm vào console hoặc `WORKLOG.md`.

### 1.3. Kiểm kê chi tiết hiện trạng codebase (Đã có vs. Khoảng trống cần xử lý)

| Thành phần trong repo | Đã có sẵn | Điểm lệch / Khoảng trống cần xử lý khi triển khai `US07`–`US09` |
|---|---|---|
| `VirtualCard` & `SqliteVirtualCardProvider` | Lưu `card_id`, `employee_id`, `status`, `pin_verified`, `crypto_verified`, `issued_at`, `photo_blob` trong `virtual_cards` | `updateStatus(...)` mới chỉ cập nhật `status` và `pin_verified`, **chưa persist `crypto_verified`**; chưa có bảng lưu hash/salt PIN thẻ ảo, bộ đếm sai PIN, DEK bọc bằng PIN, ciphertext AES hồ sơ, Public Key RSA và log kiểm thử bảo mật |
| `MockSeedDataFactory` & `CardPhotoService` | Seed 5 thẻ (`CARD-001`..`005`, trong đó `EMP002` có cả `CARD-002 ACTIVE` và `CARD-005 REVOKED`) | Khi kiểm tra cấp thẻ mới (`US07`) phải **cho phép cấp nếu thẻ cũ đã `REVOKED`**, chỉ chặn khi nhân viên còn thẻ `ACTIVE`/`LOCKED`; hàm tìm thẻ theo `employeeId` phải ưu tiên thẻ chưa thu hồi |
| `CardLifecycleService` (`US03`) | Đổi `ACTIVE ↔ LOCKED → REVOKED` (kèm sync chip `0x30`, bắt buộc `ADMIN`) và reset `pinVerified` khi rời `ACTIVE` | Khi khóa/thu hồi thẻ (`!= ACTIVE`), cần reset **cả `pinVerified` và `cryptoVerified`** xuống DB để không sót phiên mật mã cũ |
| `AccessSimulationPanel` (`US12`) | Có `quickPinBox` và `quickCryptoBox` cho phép `ADMIN` tích tay rồi bấm *"Áp dụng trạng thái thẻ"* | Cho phép tích tay `cryptoVerified`/`pinVerified` trên RAM sẽ **bỏ qua quy trình `US08`–`US09`** và không đồng bộ DB. Cần chuyển sang hiển thị trạng thái thực từ `US08`–`US09` (hoặc nút mở nhanh dialog PIN / xác minh AES-RSA) |
| `CardPhotoService` & `EmployeePhotoWidget` | Nén & lưu ảnh JPEG ≤ 16 KiB (`photo_blob` + APDU `0x10..0x14`), đang đặt tạm ở `AccountPanel` | Giữ nguyên chữ ký public để không vỡ `CardPhotoServiceTest` (9/9) và `SqliteDatabaseTest` (13/13); gắn thêm `EmployeePhotoWidget` vào tab `US07` và đồng bộ làm mới giữa `US07` ↔ `US04` |
| `EmployeeCardApplet.java` | Có `OwnerPIN(3, 8)`, `DEFAULT_DEV_PIN="1234"`, `0x20` (`VERIFY_PIN`), `0x30/0x32/0x34`, `0x40/0x42`, `0x50`, `0x10..0x14` | Chưa có lệnh `INS` đổi PIN, mở khóa PIN, sinh/lấy khóa công khai RSA, ký challenge RSA và lưu/đọc khối hồ sơ mã hóa AES |
| `ApduSimulatorCardGateway` & `MainApp` | Hỗ trợ multi-card AID `112233445501..FF`; `deployMultiCards` nhận `cardProvider.findAll()` | `cachedPinBytes` hiện chỉ giữ **1 PIN chung** cho cả gateway (sẽ lỗi khi thẻ `CARD-002` đổi PIN khác `CARD-001` rồi chuyển thẻ qua lại); thông báo `deployBtn` trong `MainApp` đang hardcode đúng 5 dòng `CARD-001`..`005` |
| `AttendanceService` (`US10`) & `AccessControlService` (`US12`) | Chặn nếu `requireSecurityCheck == true` và `!pinVerified` hoặc `!cryptoVerified` | Đã sẵn sàng tích hợp trực tiếp ngay khi `US08`–`US09` cập nhật đúng `pinVerified` & `cryptoVerified` vào `VirtualCard` + SQLite |
| Bộ test (`host/test/...`) | 9 bộ test **Java thuần** (`main` + `check(...)`, **không dùng JUnit**) trong `host/.classpath` | Các test mới (`*Test`) phải tuân thủ đúng chuẩn Java 17 + `sqlite-jdbc-3.42.0.0.jar`, không thêm dependency JUnit |

---

## 2. Kiến trúc tích hợp & Thiết kế dữ liệu

### 2.1. Sơ đồ luồng tương tác tổng thể (`US07` → `US08` → `US09` → `US10`/`US12`)

```mermaid
flowchart TD
    EMP["EmployeeProvider (US05 / Seed)"] --> US07["US07: CardIssuanceService<br/>Tạo thẻ ảo, gắn NV, PIN đầu, ảnh 16 KiB"]
    US07 --> DB["SQLite: virtual_cards +<br/>card_security_profiles + security_test_logs"]
    US07 --> US03["US03: CardLifecycleService<br/>ACTIVE / LOCKED / REVOKED"]

    US07 --> US08["US08: CardPinService<br/>Verify PIN (sai 3 lần -> khóa PIN) & Đổi PIN"]
    US08 -->|"pinVerified = true"| US09["US09: CardCryptoService<br/>1) KEK từ PIN giải bọc DEK -> Giải mã AES-GCM hồ sơ<br/>2) Ký Challenge Nonce bằng RSA Private -> Verify Public Key"]

    US09 -->|"cryptoVerified = true"| GATE{"Cổng nghiệp vụ"}
    US08 -->|"pinVerified = false"| BLOCK["Từ chối: PIN_NOT_VERIFIED"]
    US09 -->|"Sai AES / Sai RSA"| ALERT["FORGERY_DETECTED<br/>cryptoVerified = false -> CRYPTO_INVALID"]
    GATE --> US10["US10: Chấm công vào/ra ca"]
    GATE --> US12["US12: Kiểm soát ra vào khu vực"]
```

### 2.2. Thiết kế khóa AES theo mô hình bọc khóa 2 tầng (`KEK` từ PIN → `DEK`)

Rà soát vấn đề nghiệp vụ khi tích hợp với `US05` (sửa thông tin nhân viên) và `US08` (đổi mã PIN):
- Nếu dùng trực tiếp khóa dẫn xuất từ PIN để mã hóa mọi dữ liệu lớn (kể cả ảnh 16 KiB nếu mở rộng), mỗi lần đổi PIN sẽ phải giải mã/mã hóa lại toàn bộ blob. Ngoài ra, khi `US05` sửa chức vụ/phòng ban trong CSDL trong khi chủ thẻ chưa nhập PIN tại quầy, hồ sơ trên thẻ có thể tạm cũ hơn CSDL (khác với hành vi **giả mạo sửa byte**).
- **Giải pháp chuẩn Smart Card (KEK–DEK Envelope):**
  1. Mỗi thẻ được sinh ngẫu nhiên một **DEK** (*Data Encryption Key*, AES 128-bit) dùng để mã hóa dữ liệu hồ sơ trên thẻ (`AES/GCM/NoPadding`, IV 12 byte, AAD = `cardId`).
  2. Khi người dùng nhập PIN (tạo thẻ / đổi PIN), hệ thống dẫn xuất **KEK** (*Key Encryption Key*, 128-bit) từ mã PIN bằng `PBKDF2WithHmacSHA256(pinChars, aesSalt, 100_000, 128)` để **bọc (AES-GCM wrap) DEK** thành `wrapped_dek_b64`. Khóa riêng RSA mô phỏng (`rsa_private_key_wrapped_b64`) cũng được bọc bởi cùng lớp bảo vệ này để chỉ dùng được khi đã xác thực đúng PIN.
  3. **Khi đổi PIN (`US08`):** Chỉ cần giải bọc 16 byte DEK bằng KEK cũ và bọc lại bằng KEK mới — toàn bộ bản mã hồ sơ (và bản mã ảnh nếu có) giữ nguyên, không mất dữ liệu.
  4. **Khi kiểm tra toàn vẹn (`US09`) — tách bạch 2 tình huống:**
     - **Lỗi giải mã AES / `AEADBadTagException` / sai `cardId` hoặc `employeeId` gốc:** Kết luận **phát hiện giả mạo hoặc chỉnh sửa trái phép dữ liệu (`FORGERY_DETECTED`)**, đặt `cryptoVerified = false`.
     - **Giải mã thành công nhưng `fullName`/`department`/`position` trong thẻ khác với bảng `employees` (do `US05` mới cập nhật hồ sơ):** Báo rõ trạng thái *"Hồ sơ thẻ cần đồng bộ lại sau khi cập nhật nhân sự"* và cung cấp nút **"Đồng bộ hồ sơ lên thẻ (yêu cầu PIN)"** để mã hóa lại bằng DEK hiện tại, không báo nhầm là thẻ giả.

### 2.3. Mở rộng Cơ sở dữ liệu SQLite (`SqliteDatabase.java`)

Giữ nguyên 8 bảng cũ để bảo toàn `SqliteDatabaseTest` và dữ liệu đang có; bổ sung 2 bảng mới và 1 phương thức cập nhật trên `SqliteVirtualCardProvider`:

1. **Bảng `card_security_profiles`** (1–1 với `virtual_cards`):

| Cột | Kiểu SQLite | Ràng buộc | Mục đích |
|---|---|---|---|
| `card_id` | `TEXT` | `PRIMARY KEY REFERENCES virtual_cards(card_id) ON DELETE CASCADE` | Liên kết 1–1 với thẻ ảo |
| `pin_salt_b64` | `TEXT` | `NOT NULL` | Salt 16 byte cho PBKDF2 xác thực PIN (`US08`) |
| `pin_hash_b64` | `TEXT` | `NOT NULL` | Hash PBKDF2-SHA256 (210.000 vòng) của mã PIN (không lưu bản rõ) |
| `pin_tries_remaining` | `INTEGER` | `NOT NULL DEFAULT 3` | Số lần nhập sai PIN còn lại (`3 → 0`) |
| `pin_locked` | `INTEGER` | `NOT NULL DEFAULT 0` | `1` khi sai PIN đủ 3 lần liên tiếp |
| `aes_salt_b64` | `TEXT` | `NOT NULL` | Salt 16 byte dẫn xuất KEK từ PIN |
| `wrapped_dek_iv_b64` | `TEXT` | `NOT NULL` | IV 12 byte của bản bọc DEK |
| `wrapped_dek_b64` | `TEXT` | `NOT NULL` | DEK 128-bit đã được bọc AES-GCM bằng KEK từ PIN |
| `profile_iv_b64` | `TEXT` | `NOT NULL` | IV 12 byte của bản mã hồ sơ thẻ |
| `encrypted_profile_b64` | `TEXT` | `NOT NULL` | Bản mã AES-GCM hồ sơ (`cardId\|employeeId\|fullName\|department\|position\|issuedAt`) với AAD=`cardId` |
| `rsa_public_key_b64` | `TEXT` | `NOT NULL` | Khóa công khai RSA (`X.509` Base64) lưu trên hệ thống Host |
| `rsa_private_key_iv_b64` | `TEXT` | `NOT NULL` | IV 12 byte dùng khi bọc Private Key RSA |
| `rsa_private_key_wrapped_b64` | `TEXT` | `NOT NULL` | Private Key RSA của thẻ ảo (được bọc AES-GCM bằng DEK) |
| `updated_at` | `TEXT` | `NOT NULL` | Thời điểm cập nhật hồ sơ bảo mật gần nhất |

2. **Bảng `security_test_logs`** + chỉ mục `idx_security_logs_card_time(card_id, created_at)`:

| Cột | Kiểu SQLite | Ràng buộc | Mục đích |
|---|---|---|---|
| `seq` | `INTEGER` | `PRIMARY KEY AUTOINCREMENT` | Bảo toàn thứ tự ngay cả khi trùng giây |
| `log_id` | `TEXT` | `NOT NULL UNIQUE` | Mã bản ghi (`SEC-yyyyMMdd-xxxx`) |
| `card_id` | `TEXT` | `NOT NULL` | Mã thẻ được kiểm tra |
| `operation` | `TEXT` | `NOT NULL` | `ISSUE_CARD \| VERIFY_PIN \| CHANGE_PIN \| UNBLOCK_PIN \| AES_VERIFY \| RSA_CHALLENGE \| TAMPER_SIMULATION \| PROFILE_SYNC` |
| `outcome` | `TEXT` | `NOT NULL` | `SUCCESS \| REJECTED \| FORGERY_DETECTED` |
| `detail` | `TEXT` | `NOT NULL` | Chi tiết tiếng Việt (tuyệt đối không chứa PIN hay khóa bí mật) |
| `created_at` | `TEXT` | `NOT NULL` | Thời điểm thực hiện (ISO-8601) |

3. **Khởi tạo tương thích cho dữ liệu seed (`CARD-001`..`CARD-005`) & `resetSeedBtn`:**
   - Cung cấp phương thức `ensureSeedSecurityProfiles(...)`: khi mở app hoặc nhấn *"Nạp lại dữ liệu mẫu"*, tự tạo `CardSecurityProfile` mặc định (PIN demo `"1234"`) cho các thẻ nào chưa có hồ sơ bảo mật, bảo đảm mọi thẻ mẫu đều test được ngay cả `US08` lẫn `US09`.
   - Bổ sung `SqliteVirtualCardProvider.updateVerificationFlags(String cardId, boolean pinVerified, boolean cryptoVerified)` và gọi cập nhật DB mỗi khi xác thực PIN (`US08`), xác minh AES/RSA (`US09`) hoặc khóa/thu hồi (`US03`).

### 2.4. Thiết kế mở rộng APDU trên `EmployeeCardApplet.java` & `ApduSimulatorCardGateway`

Các lệnh `INS` đã dùng trong applet: `0x10..0x14`, `0x20`, `0x30`, `0x32`, `0x34`, `0x40`, `0x42`, `0x50`. Bổ sung dải lệnh mới trên `CLA = 0x80`:

| Lệnh | `INS` | `P1` / `P2` | Payload vào (`Lc`) | Trả về (`Le`) | Hành vi & Kiểm tra trên Chip |
|---|---:|---|---|---|---|
| `INS_CHANGE_PIN` | `0x22` | `0x00` / `0x00` | `[oldLen(1B) \| oldPin \| newLen(1B) \| newPin]` | Trống (`0x9000`) | Chặn nếu `cardStatus != ACTIVE` hoặc `pin.getTriesRemaining() == 0` (`0x6983`); kiểm tra `oldPin` (sai trả `0x63Cx`), kiểm tra `newLen` (`4..8`), cập nhật `pin.update(...)` |
| `INS_UNBLOCK_PIN` | `0x24` | `0x00` / `0x00` | `[newLen(1B) \| newPin]` (`4..8`) | Trống (`0x9000`) | Chặn nếu `cardStatus == REVOKED` (`0x6983`); gọi `pin.resetAndUnblock()` và `pin.update(...)` |
| `INS_GET_RSA_PUBKEY` | `0x60` | `0x00` (modulus)<br>`0x01` (exponent) | Trống (`Lc=0`) | Bytes modulus hoặc exponent | Trả thành phần khóa công khai của cặp khóa `RSA-1024` trên thẻ (`0x6985` nếu chưa khởi tạo) |
| `INS_GEN_RSA_KEYPAIR` | `0x61` | `0x00` / `0x00` | Trống (`Lc=0`) | `2 bytes` độ dài modulus | Khởi tạo/tái tạo `KeyPair(KeyPair.ALG_RSA_CRT, KeyBuilder.LENGTH_RSA_1024)` trong `JCSystem.beginTransaction()` |
| `INS_RSA_SIGN_CHALLENGE` | `0x62` | `0x00` / `0x00` | `16..32 bytes` nonce challenge | `128 bytes` chữ ký RSA | Yêu cầu `ACTIVE` + đã `VERIFY_PIN` (`0x6982` nếu chưa); ký challenge bằng `Signature.ALG_RSA_SHA_PKCS1` |
| `INS_WRITE_ENC_PROFILE` | `0x64` | `0x00` / `0x00` | `1..240 bytes` bản mã AES (`IV + ciphertext + tag`) | Trống (`0x9000`) | Yêu cầu `ACTIVE` + đã `VERIFY_PIN`; lưu vào mảng tĩnh `encProfileBuffer` (`MAX=240B`) trong transaction |
| `INS_READ_ENC_PROFILE` | `0x66` | `0x00` / `0x00` | Trống (`Lc=0`) | `<= 240 bytes` đang lưu | Yêu cầu `ACTIVE` + đã `VERIFY_PIN`; trả dữ liệu đang lưu (`0x6985` nếu chưa ghi) |

**Cải tiến bắt buộc trên `ApduSimulatorCardGateway.java`:**
- Thay `cachedPinBytes` đơn lẻ bằng `Map<String, byte[]> cachedPinsByCard` để các thẻ `CARD-001`..`CARD-255` giữ đúng PIN riêng khi đổi PIN độc lập trên `jcsl` (tránh lỗi gửi nhầm PIN cũ khi tự động `SELECT` lại thẻ khác).
- Trong `EmployeeCardApplet`: cấp phát trước `encProfileBuffer = new byte[240]` trong constructor; phần `KeyPair` / `Signature` bọc `try/catch (CryptoException)` để giữ tương thích nếu bộ mô phỏng thiếu thuật toán, và tuyệt đối không làm hỏng các lệnh cũ (`0x10..0x50`).

---

## 3. Kế hoạch thiết kế & triển khai từng User Story

### 3.1. `US07` — Tạo và quản lý thẻ nhân viên mô phỏng (Tuần 1 · 5 SP)

- **Lớp dữ liệu & DAO mới:**
  - `CardSecurityProfile.java` (`host/src/com/nhom11/smartcard/host/model/`): mô hình lưu hồ sơ bảo mật thẻ.
  - `SecurityTestLog.java` (`host/src/com/nhom11/smartcard/host/model/`): mô hình bản ghi log bảo mật (`logId`, `cardId`, `operation`, `outcome`, `detail`, `createdAt`).
  - `SqliteCardSecurityRepository.java` (`host/src/com/nhom11/smartcard/host/db/`): CRUD cho `card_security_profiles` & `security_test_logs`.
- **Tầng Nghiệp vụ (`CardIssuanceService.java`):**
  - `issueCard(String employeeId, String customCardIdOrNull, char[] initialPin, Path optionalPhotoPath)`:
    1. Kiểm tra quyền `ADMIN` (`requireAdmin.run()`).
    2. Kiểm tra nhân viên tồn tại và `employee.isActive() == true`.
    3. Kiểm tra không tồn tại thẻ `ACTIVE` hoặc `LOCKED` nào đang gắn với `employeeId` *(cho phép cấp mới nếu các thẻ cũ của nhân viên đó đều đã `REVOKED`)*.
    4. Sinh mã thẻ dạng `CARD-NNN` tự động (tăng tiếp từ số lớn nhất hiện có, VD `CARD-006`) hoặc validate mã nhập tay (`CARD-xxx`, không trùng).
    5. Validate `initialPin` (4–8 ký tự số ASCII); băm PBKDF2-SHA256 + salt; sinh DEK AES-128 & bọc bằng KEK từ PIN; mã hóa AES-GCM hồ sơ nhân viên; sinh cặp khóa RSA-2048 & bọc Private Key bằng DEK.
    6. Lưu `VirtualCard` (`ACTIVE`, `pinVerified = false`, `cryptoVerified = false`, `issuedAt = now`) vào `SqliteVirtualCardProvider` và `CardSecurityProfile` vào `SqliteCardSecurityRepository`.
    7. Nếu có ảnh đính kèm: gọi `CardPhotoService.prepareAndSave(...)` (≤ 16 KiB).
    8. Ghi nhận log `ISSUE_CARD | SUCCESS`.
  - `findPreferredCardForEmployee(String employeeId)`: ưu tiên trả về thẻ `ACTIVE`/`LOCKED` trước thẻ `REVOKED` (sửa nhược điểm trả thẻ đầu tiên theo thứ tự tên).
- **Tầng Giao diện (`CardManagementPanel.java` — Tab `US07·08 · Thẻ & PIN`):**
  - **Khu vực `ADMIN`:**
    - Bảng danh sách thẻ: `Mã thẻ | Mã NV | Họ tên | Phòng ban | Chức vụ | Trạng thái thẻ | PIN (Còn lại / Xác thực) | AES/RSA | Ngày cấp`.
    - Bộ lọc trạng thái (`Tất cả`, `ACTIVE`, `LOCKED`, `REVOKED`) + ô tìm kiếm theo mã thẻ/tên NV.
    - Form/Dialog **Cấp thẻ ảo mới**: chọn nhân viên, mã thẻ (tự sinh/nhập), PIN khởi tạo + xác nhận PIN, chọn ảnh thẻ tùy chọn.
    - Thanh thao tác thẻ đang chọn: **Khóa thẻ**, **Mở khóa thẻ**, **Thu hồi thẻ** (gọi `CardLifecycleService.changeStatus(...)` đồng bộ chip-trước-host-sau khi nối `jcsl`), **Đặt lại PIN (Admin)**, và khung `EmployeePhotoWidget` bên phải.
  - **Khu vực chung (`ADMIN` & `USER`):**
    - Hiển thị chi tiết thẻ đang chọn (hoặc thẻ cá nhân của `USER`), trạng thái `PIN` & `AES/RSA`, nút **Xác thực PIN**, **Đổi mã PIN**, **Kết thúc phiên thẻ (Lock PIN session)**.
  - **Điều chỉnh `MainApp.java`:**
    - Đặt `tabs.setTabLayoutPolicy(JTabbedPane.SCROLL_TAB_LAYOUT)` để không bị tràn/vỡ dòng trên cửa sổ `1120x720`.
    - Cập nhật popup `deployBtn` động theo số lượng & danh sách thẻ trong `cardProvider.findAll()`.
    - Cập nhật `resetSeedBtn` để gọi `ensureSeedSecurityProfiles(...)` sau khi khôi phục dữ liệu mẫu.
    - Đồng bộ làm mới tab `AccountPanel` khi ảnh thay đổi từ `US07`.

---

### 3.2. `US08` — Xác thực thẻ bằng mã PIN (Tuần 1 · 3 SP)

- **Tầng Nghiệp vụ (`CardPinService.java`):**
  - `verifyPin(String cardId, char[] pinChars)`:
    1. Kiểm tra thẻ tồn tại; nếu `card.getStatus() != CardStatus.ACTIVE` → từ chối ngay (`SW = 0x6983`), ghi log `VERIFY_PIN | REJECTED`.
    2. Kiểm tra độ dài PIN (`4..8` ký tự); sai độ dài trả `SW = 0x6700`.
    3. **Nếu đang kết nối `jcsl`:** gửi `ApduSimulatorCardGateway.verifyPin(cardId, pinChars)` → đồng bộ trạng thái `pinVerified` xuống SQLite (`updateVerificationFlags`) theo kết quả `0x9000` / `0x63Cx` / `0x6983`.
    4. **Chế độ Thẻ ảo nội bộ:**
       - Nếu `pinLocked == true` hoặc `pinTriesRemaining <= 0` → từ chối (`SW = 0x6983`).
       - Kiểm tra PBKDF2-SHA256 bằng `MessageDigest.isEqual(...)`.
       - **Sai PIN:** giảm `pinTriesRemaining` đi `1`; nếu về `0` đặt `pinLocked = true`, `pinVerified = false`, `cryptoVerified = false`; lưu DB và trả `"Sai mã PIN! Còn X lần thử"` (`SW = 0x63C0 | remaining`).
       - **Đúng PIN:** đặt `pinTriesRemaining = 3`, `pinLocked = false`, `card.setPinVerified(true)`, lưu DB (`updateVerificationFlags`) và ghi log `VERIFY_PIN | SUCCESS`.
    5. Xóa sạch mảng `char[] pinChars` trong `finally`.
  - `changePin(String cardId, char[] oldPin, char[] newPin, char[] confirmNewPin)`:
    1. Chặn nếu thẻ `LOCKED`/`REVOKED` hoặc `pinLocked`.
    2. Validate `newPin` (`4..8` chữ số ASCII, khớp `confirmNewPin`, khác `oldPin`).
    3. Xác minh `oldPin` (nếu sai trừ `pinTriesRemaining` như `verifyPin` để chống dò PIN qua màn hình đổi PIN).
    4. Giải bọc **DEK** bằng KEK cũ (từ `oldPin`), sinh `pinSalt` + `aesSalt` mới, tạo KEK mới từ `newPin`, bọc lại **DEK** và cập nhật `pinHash` mới vào `card_security_profiles`.
    5. Nếu đang nối `jcsl`, gửi thêm `INS_CHANGE_PIN (0x22)`.
  - `adminResetPin(String cardId, char[] newPin)` *(chỉ `ADMIN`, thẻ không `REVOKED`)*:
    - Mở khóa `pinLocked`, đặt lại `pinTriesRemaining = 3`, cập nhật `pinHash`, tái tạo DEK mới & mã hóa lại hồ sơ nhân viên hiện tại từ `EmployeeProvider` + bọc lại Private Key RSA mới hoặc bảo lưu Public/Private Key nếu chọn giữ cặp khóa (khuyên: tái mã hóa hồ sơ + sinh lại cặp khóa RSA mới khi admin reset PIN vì admin không có PIN cũ để giải bọc DEK/Private Key cũ — rất hợp lý về mặt mật mã học!).
  - `lockSession(String cardId)`: đặt `pinVerified = false` và `cryptoVerified = false` trong RAM + SQLite.
- **Tích hợp UI (`PinDialog.java` & `AccessSimulationPanel.java`):**
  - `PinDialog`: nhập PIN qua `JPasswordField` (ẩn ký tự), xóa `char[]` sau khi dùng, hiển thị rõ số lần thử còn lại.
  - Ở `AccessSimulationPanel`: giữ điều khiển `CardStatus` (`US03`), còn trạng thái PIN và AES/RSA hiển thị dạng **chỉ đọc** kèm nút **"Xác thực PIN (`US08`)"** và **"Xác minh AES/RSA (`US09`)"** để luồng `US12` luôn đi qua xác thực thật.

---

### 3.3. `US09` — Mô phỏng bảo mật thẻ bằng AES và RSA (Tuần 2 · 5 SP)

- **Tầng Mật mã (`AesCardCipher.java` & `RsaCardAuthenticator.java`):**
  - `AesCardCipher`:
    - `deriveKeyFromPin(char[] pinChars, byte[] salt)` (`PBKDF2WithHmacSHA256`, `100_000` vòng, `128-bit`).
    - `generateDek()` (`KeyGenerator("AES", 128)`).
    - `encryptGcm(byte[] key16, byte[] plaintext, byte[] aad)` / `decryptGcm(byte[] key16, byte[] iv12, byte[] ciphertext, byte[] aad)` dùng `AES/GCM/NoPadding` (Tag 128-bit).
  - `RsaCardAuthenticator`:
    - `generateKeyPair()` (`RSA`, `2048-bit` trên Host; `1024-bit` trên chip `jcsl`).
    - `signChallenge(PrivateKey priv, byte[] challenge)` / `verifyChallenge(PublicKey pub, byte[] challenge, byte[] signature)` dùng `SHA256withRSA`.
- **Tầng Nghiệp vụ (`CardCryptoService.java`):**
  - `verifyCardSecurity(String cardId, char[] pinChars)`:
    1. Kiểm tra thẻ `ACTIVE` và `card.isPinVerified() == true` (nếu chưa verify PIN → trả lỗi `PIN_NOT_VERIFIED`).
    2. Dẫn xuất KEK từ `pinChars` → giải bọc DEK → giải mã `encrypted_profile_b64` với AAD = `cardId`:
       - Nếu lỗi `AEADBadTagException` hoặc `cardId`/`employeeId` trong payload không khớp → ghi log `AES_VERIFY | FORGERY_DETECTED`, đặt `cryptoVerified = false`, dừng và báo lỗi.
       - Kiểm tra đối chiếu thêm với `EmployeeProvider`: nếu `fullName`/`department`/`position` khác DB → thông báo rõ *"Hồ sơ nhân sự đã thay đổi, cần đồng bộ lại dữ liệu thẻ"*, không nhầm thành giả mạo.
    3. Giải bọc `PrivateKey` RSA của thẻ (hoặc gọi `INS_RSA_SIGN_CHALLENGE` nếu đang kết nối `jcsl`), sinh nonce ngẫu nhiên 32 byte (`SecureRandom`), ký và xác minh bằng `rsa_public_key_b64` đã đăng ký của thẻ.
    4. Nếu cả AES và RSA đều đạt → `card.setCryptoVerified(true)`, lưu DB (`updateVerificationFlags`), ghi log `RSA_CHALLENGE | SUCCESS`.
  - **4 phương thức thử nghiệm kịch bản giả mạo / sai dữ liệu (`SecuritySimulationPanel.java` — Tab `US09 · Bảo mật AES/RSA`):**
    1. **Kịch bản 1 — Xác thực chuẩn (AES + RSA):** Nhập PIN → giải mã AES hồ sơ + xác minh chữ ký Challenge RSA → `cryptoVerified = true` (cho phép `US10`/`US12`).
    2. **Kịch bản 2 — Giả lập thẻ giả mạo (Clone / Sai Private Key RSA):** Dùng một `KeyPair` RSA giả mới sinh để ký challenge gửi về Host → Host kiểm tra với `rsa_public_key_b64` gốc thất bại → `FORGERY_DETECTED`, đặt `cryptoVerified = false`, ghi `security_test_logs`.
    3. **Kịch bản 3 — Giả lập chỉnh sửa bản mã AES (Tampering):** Đảo 1 bit trên bản sao `encrypted_profile_b64` (kèm tùy chọn lưu mẫu hỏng để test sang `US10`/`US12` và nút **Khôi phục dữ liệu hợp lệ**) → `AEADBadTagException` → `FORGERY_DETECTED`, `cryptoVerified = false`.
    4. **Kịch bản 4 — Giả lập tráo dữ liệu giữa 2 thẻ / Sai khóa PIN:** Đưa ciphertext của thẻ khác vào giải mã với AAD/DEK của thẻ hiện tại → phát hiện sai thẻ (`FORGERY_DETECTED`).

---

## 4. Lộ trình thực hiện chi tiết (14 ngày)

| Giai đoạn | Ngày | Công việc kỹ thuật (`US07`–`US09`) | Kiểm thử & Tích hợp | Đầu ra & Báo cáo Word |
|---|---|---|---|---|
| **Chuẩn bị** | **1–2** | Rà soát & cập nhật schema 2 bảng SQLite (`card_security_profiles`, `security_test_logs`), bổ sung `updateVerificationFlags` ở `SqliteVirtualCardProvider` | Chạy `9/9` bộ test hiện có để giữ baseline xanh | Chốt đặc tả dữ liệu & giao thức (`Ngày 2`) |
| **Sprint 1 (`US07`)** | **3–5** | Cài đặt `CardSecurityProfile`, `SecurityTestLog`, `SqliteCardSecurityRepository`, `CardIssuanceService`, tab `CardManagementPanel` (`US07·08 · Thẻ & PIN`) và nối `MainApp` | Viết & chạy `CardIssuanceServiceTest` (Java thuần, `check(...)`) + test `SqliteDatabaseTest` | Cập nhật tiến độ Tuần 1 |
| **Sprint 1 (`US08`)** | **6–7** | Cài đặt `CardPinService`, `PinDialog`, sửa `ApduSimulatorCardGateway` (`cachedPinsByCard`), cập nhật `AccessSimulationPanel` & `CardLifecycleService`; bổ sung `0x22`/`0x24` trên `EmployeeCardApplet` | Viết & chạy `CardPinServiceTest` + test liên thông `US08 ↔ US10/US12`; **Demo Tuần 1** | Chụp ảnh màn hình `US07` & `US08`, bàn giao sơ đồ dữ liệu (`Ngày 8`) |
| **Sprint 2A (`US09`)** | **8–10** | Cài đặt `AesCardCipher` (KEK–DEK + AES-GCM), `RsaCardAuthenticator` (RSA-2048 + SHA256withRSA), `CardCryptoService` và `SecuritySimulationPanel` (`US09 · Bảo mật AES/RSA`) với 4 kịch bản phát hiện giả mạo | Viết & chạy `CardCryptoSecurityTest` (tamper AES, swap thẻ, giả mạo RSA, đổi PIN re-wrap DEK, sync hồ sơ `US05`) | Bàn giao mô tả kỹ thuật + ảnh chụp `US09` (`Ngày 11`) |
| **Sprint 2B (`jcsl` & Tích hợp)** | **11–12** | Bổ sung `0x60..0x66` trên `EmployeeCardApplet.java`, build lại `smartcard.cap` bằng JCDK Converter và test trên `jcsw.exe` (giữ nguyên tương thích `0x10..0x50`) | Test đầu-cuối `US07 → US08 → US09 → US10/US12` cả Thẻ ảo nội bộ & `jcsl`; chạy lại `9/9` bộ test cũ | Bàn giao test case & kết quả thử nghiệm giả mạo (`Ngày 12`) |
| **Hoàn tất** | **13–14** | Rà soát giao diện tiếng Việt, kiểm tra xóa sạch mảng `char[]`/`byte[]`, kiểm tra `WORKLOG.md` | Regression toàn bộ `12/12` bộ test đạt 100% | Rà soát Báo cáo Word (`.docx`) cùng nhóm trước `Ngày 14` |

---

## 5. Ma trận kiểm thử chi tiết (Test Plan cho `US07`–`US09`)

Tạo 3 bộ test Java thuần (`public static void main` + `check(...)`, **không dùng JUnit**) trong `host/test/com/nhom11/smartcard/host/`:
1. `CardIssuanceServiceTest.java` (`US07`)
2. `CardPinServiceTest.java` (`US08`)
3. `CardCryptoSecurityTest.java` (`US09` + tích hợp `US10`/`US12`)

| Test ID | US | Kịch bản kiểm thử | Đầu vào / Thao tác | Kết quả mong đợi |
|---|---|---|---|---|
| `TC-07-01` | `US07` | Tạo thẻ ảo mới gắn nhân viên hợp lệ | `ADMIN` cấp thẻ cho `EMP004` (hoặc NV chưa có thẻ active), PIN `2468`, ảnh ≤ 16 KiB | Sinh `CARD-006` trạng thái `ACTIVE`, lưu vào `virtual_cards` & `card_security_profiles`, ảnh đọc lại khớp |
| `TC-07-02` | `US07` | Cấp thẻ mới khi thẻ cũ đã `REVOKED` vs đang `ACTIVE` | `EMP002` chỉ còn `REVOKED` → cho cấp; `EMP001` đang `ACTIVE` → từ chối | Chỉ chặn khi còn thẻ `ACTIVE`/`LOCKED`; không tạo bản ghi rác |
| `TC-07-03` | `US07` | Phân quyền tạo/quản lý thẻ | `USER` gọi `issueCard(...)` hoặc khóa/thu hồi | Ném `SecurityException`; UI ẩn các nút quản trị |
| `TC-07-04` | `US07` | Bền vững dữ liệu sau khi khởi động lại | Tạo `CARD-006`, mở mới `SqliteVirtualCardProvider` & `SqliteCardSecurityRepository` | Toàn bộ thẻ, PIN hash, DEK bọc, Public Key RSA và ảnh tải lại đầy đủ |
| `TC-08-01` | `US08` | Xác thực đúng mã PIN | Thẻ `ACTIVE`, nhập đúng PIN `"1234"` | `pinVerified = true`, `pinTriesRemaining = 3`, lưu DB và ghi log `SUCCESS` |
| `TC-08-02` | `US08` | Nhập sai mã PIN 1–2 lần | Nhập sai `"0000"`, `"9999"` | Từ chối (`SW = 0x63C2`, `0x63C1`), báo đúng số lần thử còn lại |
| `TC-08-03` | `US08` | Nhập sai PIN đủ 3 lần → Khóa PIN | Sai lần 3, sau đó nhập lại đúng `"1234"` | Lần 3 đặt `pinLocked = true` (`SW = 0x6983`); lần 4 dù đúng PIN vẫn từ chối |
| `TC-08-04` | `US08` | Từ chối xác thực PIN trên thẻ `LOCKED` / `REVOKED` | Thẻ `LOCKED` hoặc `REVOKED`, nhập đúng PIN | Từ chối (`SW = 0x6983`), không bật `pinVerified` |
| `TC-08-05` | `US08` | Đổi mã PIN và bảo toàn giải mã AES | Đổi `"1234"` → `"5678"` | `"1234"` bị từ chối; `"5678"` xác thực và giải bọc DEK + giải mã hồ sơ thành công |
| `TC-08-06` | `US08` | Chặn chấm công / ra vào khi chưa verify PIN | `requireSecurityCheck = true`, `pinVerified = false` | `AttendanceService` & `AccessControlService` từ chối (`PIN_NOT_VERIFIED`) |
| `TC-09-01` | `US09` | Giải mã AES-GCM hồ sơ bằng DEK bọc từ PIN | Xác minh bảo mật bằng PIN `"5678"` sau khi đổi PIN | Giải mã đúng `cardId`, `employeeId`, `fullName`, `department`, `position` |
| `TC-09-02` | `US09` | Phát hiện chỉnh sửa bản mã AES (Tampering) | Đảo 1 bit trong `encrypted_profile_b64` hoặc `profile_iv_b64` | Ném `AEADBadTagException`, `cryptoVerified = false`, ghi log `FORGERY_DETECTED` |
| `TC-09-03` | `US09` | Phát hiện tráo ciphertext giữa 2 thẻ | Dùng `encrypted_profile_b64` của `CARD-001` kiểm tra cho `CARD-002` | Thất bại kiểm tra AAD/DEK, ghi log `FORGERY_DETECTED` |
| `TC-09-04` | `US09` | Phân biệt lệch hồ sơ `US05` với giả mạo | Cập nhật chức vụ `EMP001` ở `SqliteEmployeeProvider`, chạy verify trên thẻ | Giải mã AES hợp lệ (không báo giả mạo), cảnh báo cần đồng bộ hồ sơ thẻ |
| `TC-09-05` | `US09` | Challenge–Response RSA hợp lệ & giả mạo khóa | Chạy verify bằng cặp khóa thật, sau đó thử ký challenge bằng khóa RSA giả | Khóa thật → `cryptoVerified = true`; khóa giả → `FORGERY_DETECTED`, `cryptoVerified = false` |
| `TC-09-06` | `US09` | Liên thông `US09 → US10/US12` khi phát hiện giả mạo | Thẻ bị đánh dấu `cryptoVerified = false`, thử chấm công (`US10`) và vào cửa (`US12`) | Cả `US10` và `US12` từ chối (`CRYPTO_INVALID`) |

---

## 6. Kiểm tra lệnh biên dịch/chạy test & Bàn giao

- **Biên dịch & chạy test `host/` (Windows PowerShell, Java 17):**
  ```powershell
  javac --release 17 -encoding UTF-8 -cp "host\lib\sqlite-jdbc-3.42.0.0.jar" -d host\bin @(Get-ChildItem -Recurse -Filter *.java host\src,host\test | ForEach-Object FullName)
  java -cp "host\bin;host\lib\sqlite-jdbc-3.42.0.0.jar" com.nhom11.smartcard.host.SqliteDatabaseTest
  ```
- **Lưu ý triển khai theo `AGENTS.md`:** Cập nhật `WORKLOG.md` sau mỗi phiên sửa code/test/doc; không sửa tay file `.cap`/`.class`/`.jca`/`.exp` sinh bởi JCDK Converter; chạy lại đủ 9 bộ test cũ + 3 bộ test mới trước khi chốt.
