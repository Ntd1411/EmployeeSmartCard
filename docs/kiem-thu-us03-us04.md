# Hướng dẫn kiểm thử chi tiết & Lý thuyết US03–US04

**Nhánh:** `feat/card-lifecycle-auth` · **Phạm vi:** US03 (Khóa, mở khóa, thu hồi thẻ), US04 (Đăng nhập, quản lý tài khoản, phân quyền giao diện `USER`/`ADMIN`), đồng bộ trạng thái thẻ với `jcsl`, và kiểm thử hồi quy US01–US02, US10–US13, ảnh 16 KiB độc lập.

> **Cảnh báo an toàn:** Chỉ dùng dữ liệu demo và mật khẩu thử riêng. Không dùng mật khẩu thật và không đưa file dữ liệu (`host/data/*.tsv`) hay ảnh chụp chứa mật khẩu vào Git.

---

## 1. Lý thuyết & Kiến trúc nền tảng (phục vụ hiểu hệ thống & vấn đáp)

### 1.1. Lý thuyết US04 — Xác thực & Phân quyền trên ứng dụng Host

1. **Lưu mật khẩu an toàn bằng PBKDF2 + Salt:**
   - [AccountService.java](../host/src/com/nhom11/smartcard/host/service/AccountService.java) không bao giờ lưu mật khẩu bản rõ (plaintext) và không dùng hàm băm nhanh như MD5/SHA-256 trần.
   - Mỗi tài khoản được sinh **salt ngẫu nhiên 16 byte** (`SecureRandom`) và dẫn xuất khóa bằng **`PBKDF2WithHmacSHA256`** với **210.000 vòng lặp**, đầu ra 256 bit (32 byte).
   - Khi kiểm tra đăng nhập, hệ thống so sánh hash bằng `MessageDigest.isEqual(...)` (so sánh hằng thời gian — hạn chế timing attack). Trong UI ([LoginPanel.java](../host/src/com/nhom11/smartcard/host/ui/LoginPanel.java), [AccountPanel.java](../host/src/com/nhom11/smartcard/host/ui/AccountPanel.java)), mảng `char[]` mật khẩu được xóa sạch (`Arrays.fill(pass, '\0')`) trong khối `finally`.
2. **Phòng thủ nhiều lớp (Defense-in-Depth):**
   - **Lớp giao diện (UI):** Khi mở app, `MainApp` dùng `CardLayout` chặn ở màn hình `AUTH` (`LoginPanel`). Đăng nhập thành công mới mở `WORKSPACE` theo vai trò:
     - `USER`: ẩn toàn bộ thanh công cụ phía trên (nạp dữ liệu mẫu, kiểm tra bảo mật, kết nối `jcsl`, đường dẫn dữ liệu, APDU trace); chỉ thấy 4 tab (`US10`, `US11`, `US12` và `US04 · Tài khoản` ở cuối kèm nút Đăng xuất + khung hồ sơ chờ tích hợp US05). Dữ liệu thẻ, lịch sử chấm công, ca làm việc và log ra vào chỉ lọc theo đúng `employeeId` gắn với tài khoản đó; ẩn các nút chỉnh giờ thủ công / ca thiếu cặp / tua ngày.
     - `ADMIN`: thấy thanh công cụ đầy đủ và 7 tab cấp một (`US10`, `US11`, `US13`, `US12` kèm quản lý thẻ US03, `US01 · Quy tắc cố định`, `US02 · Quyền tạm thời`, `US04 · Tài khoản` kèm CRUD và gán nhân viên).
   - **Lớp nghiệp vụ (Service/Provider):** Không chỉ dựa vào ẩn nút UI. Mọi thao tác quản trị (`AccountService.create/update/delete/listUsers`, `CardLifecycleService.changeStatus`, `FileAccessPolicyProvider.saveRule/saveGrant`) đều gọi `requireAdmin` và ném `SecurityException` nếu phiên không phải `ADMIN`.
   - **Tự đổi mật khẩu & Step-up Re-authentication:** Quản trị viên **không được phép** đổi mật khẩu tài khoản người khác (`AccountService.update` chặn bằng `SecurityException`); mỗi người dùng tự đổi mật khẩu qua `changeOwnPassword(...)` (bắt buộc nhập đúng mật khẩu hiện tại). Riêng các thao tác nhạy cảm lên tài khoản `ADMIN` (tạo mới, nâng/hạ quyền, xóa `ADMIN`) yêu cầu nhập lại mật khẩu của `ADMIN` đang đăng nhập (`requireAdminPassword`) để chống chiếm quyền từ phiên mở sẵn.
3. **Bảo vệ tính toàn vẹn dữ liệu (Atomic Write & Fail-Closed):**
   - Khi ghi file (`accounts.tsv`, `card_statuses.tsv`, `access_policies.tsv`), dữ liệu luôn được ghi ra file tạm `.tmp` rồi di chuyển thay thế nguyên tử (`ATOMIC_MOVE`, fallback `REPLACE_EXISTING`).
   - Nếu file bị sửa hỏng định dạng hoặc thiếu quản trị viên, hệ thống **fail-closed** (báo lỗi và giữ nguyên file hỏng, không âm thầm ghi đè mất dữ liệu).
   - Luôn bảo vệ **quản trị viên cuối cùng**: cấm xóa hoặc hạ quyền `ADMIN` duy nhất còn lại.
4. **Ranh giới bảo mật:**
   - US04 là phân quyền phía ứng dụng Host local (quản trị viên vs người vận hành), **không thay thế** cơ chế bảo mật trên chip thẻ (PIN, AES, RSA thuộc US08–US09).

### 1.2. Lý thuyết US03 — Máy trạng thái thẻ & Đồng bộ Host ↔ Simulator `jcsl`

1. **Máy trạng thái (State Machine):**
   - `ACTIVE → LOCKED`: khóa tạm thẻ (VD mất thẻ tạm thời, nghi ngờ bất thường).
   - `LOCKED → ACTIVE`: mở khóa lại thẻ.
   - `ACTIVE / LOCKED → REVOKED`: thu hồi vĩnh viễn (VD nhân viên nghỉ việc). **`REVOKED` là trạng thái cuối (irreversible)** — cả Host lẫn Applet đều từ chối chuyển ngược `REVOKED` về `ACTIVE` hoặc `LOCKED`.
2. **Cơ chế reset PIN khi rời `ACTIVE`:**
   - Khi thẻ chuyển sang `LOCKED` hoặc `REVOKED`, cả chip (`pin.reset()` trong [EmployeeCardApplet.java](../src/com/nhom11/smartcard/EmployeeCardApplet.java)) và host (`card.setPinVerified(false)`) đều xóa trạng thái đã xác thực PIN.
   - Khi mở khóa `LOCKED → ACTIVE`, người dùng phải xác thực lại PIN mới được chấm công (US10) hoặc qua cửa (US12).
3. **Giao tiếp APDU & Đồng bộ chip-trước, host-sau:**
   - `jcsl` (trên Windows là `jcsw.exe`) là Java Card Simulator mở cổng TCP `127.0.0.1:9025`. Host gửi gói lệnh **C-APDU** và nhận **R-APDU** kèm mã **Status Word (SW)** 2 byte:
     - `80 20 00 00 <Lc> <PIN>`: `INS_VERIFY_PIN` (trên APDU trace luôn bị ẩn thành `[REDACTED]`).
     - `80 30 <P1> 00`: `INS_SET_CARD_STATUS` (`P1`: `00` = `ACTIVE`, `01` = `LOCKED`, `02` = `REVOKED`).
     - `80 34 00 00 04`: `INS_GET_CARD_STATUS` (trả 4 byte: `cardStatus`, `pinValidated`, `punchCounter`, `shiftState`).
   - **Các mã SW quan trọng cần nhớ khi vấn đáp:**
     - `0x9000`: Thành công.
     - `0x63Cx`: Sai mã PIN, còn `x` lần thử (tối đa 3 lần).
     - `0x6982`: Chưa xác thực PIN (`SW_SECURITY_STATUS_NOT_SATISFIED`).
     - `0x6983`: Thẻ đang `LOCKED`/`REVOKED` hoặc PIN bị khóa do sai quá 3 lần.
     - `0x6985`: Điều kiện không thỏa (`SW_CONDITIONS_NOT_SATISFIED`, VD cố mở lại thẻ `REVOKED` hoặc check-out khi chưa check-in).
   - **Nguyên tắc đồng bộ (`CardStatusSyncHook`):** Khi đang kết nối `jcsl`, `CardLifecycleService.changeStatus(...)` kiểm tra quyền + quy tắc `REVOKED` → gửi `INS_SET_CARD_STATUS` xuống chip **trước** → chỉ khi chip trả `SW=0x9000` mới lưu xuống `card_statuses.tsv` và cập nhật trạng thái Host. Nếu chip lỗi/từ chối, Host giữ nguyên để tránh 2 phía lệch nhau.
   - **Đa thẻ trên `jcsl`:** 1 file `smartcard.cap` được cài thành 5 instance AID độc lập (`112233445501`..`112233445505` tương ứng `CARD-001`..`CARD-005`), mỗi thẻ có `OwnerPIN` và `cardStatus` riêng biệt.
   - *Lưu ý phạm vi:* Lệnh `INS_SET_CARD_STATUS (0x30)` trên applet hiện chưa có lớp xác thực mật mã AES/RSA (thuộc US09), nên đây là đồng bộ mô phỏng.

---

## 2. Điều kiện cần chuẩn bị trước khi test (Prerequisites)

Kiểm tra đủ 6 mục sau trước khi bắt đầu:

1. **Môi trường Java & Eclipse:**
   - Mở đúng thư mục gốc `D:\Projects\EmployeeSmartCard` trong Eclipse (project applet `EmployeeSmartCard` và project host `EmployeeSmartCardHost` ở `host/`). Không tạo workspace copy khác.
   - Nếu mới kéo code/sửa code, nhấn chuột phải project host → **Refresh (F5)** và **Project → Build Project**.
2. **Biến môi trường Simulator (bắt buộc để pass 28/28 test và chạy `jcsl`):**
   - Đặt biến môi trường Windows `JC_HOME_SIMULATOR=D:\Eclipse\java_card\simulator` (hoặc đường dẫn cài đặt Java Card Simulator trên máy).
   - **Quan trọng:** Sau khi đặt biến môi trường Windows, phải **khởi động lại Eclipse** để Eclipse nhận giá trị mới. Nếu chưa muốn khởi động lại, có thể thêm VM argument `-Djc.simulator.home=D:\Eclipse\java_card\simulator` trong Run Configuration.
3. **File CAP đã build sẵn:**
   - Kiểm tra file `deliverables/EmployeeSmartCard/com/nhom11/smartcard/javacard/smartcard.cap` đã tồn tại (cần cho nút **Cài 5 thẻ lên jcsl**).
4. **Cổng `9025` của Simulator (chỉ cần khi test Phần D — `jcsl`):**
   - `jcsl`/`jcsw.exe` chỉ chấp nhận **1 kết nối TCP tại một thời điểm**.
   - Nếu đang mở APDU Console trong Eclipse, gõ `disconnect;` trước khi bấm **Kết nối jcsl** hoặc **Cài 5 thẻ lên jcsl** trên Host App.
   - Khởi động simulator từ Eclipse hoặc chạy `D:\Eclipse\java_card\simulator\runtime\bin\jcsw.exe`.
5. **Thư mục dữ liệu `host/data/`:**
   - Dữ liệu lưu tại `host/data/` (`accounts.tsv`, `card_statuses.tsv`, `access_policies.tsv`, `attendance_records.tsv`, `access_logs.tsv`).
   - Nếu muốn test lại kịch bản **lần đầu mở app chưa có tài khoản**, tạm đổi tên `host/data/accounts.tsv` thành `accounts.tsv.bak` (không xóa mất dữ liệu cũ nếu cần dùng lại).
6. **Chọn thẻ demo trước khi test `REVOKED`:**
   - Thu hồi (`REVOKED`) **không thể hoàn tác**. Khi test thu hồi ở Phần C/D, chỉ dùng một thẻ demo riêng (VD `CARD-002` hoặc tạo bản sao `host/data/card_statuses.tsv` trước khi test để khôi phục nếu cần).

---

## 3. Luồng kiểm thử chi tiết

### Phần A — Kiểm thử tự động (7 bộ test trong `host/test/com/nhom11/smartcard/host/`)

Trong Eclipse, chạy từng class bằng **Run As → Java Application** và đối chiếu bảng kết quả mong đợi:

| STT | Test Class | Kết quả mong đợi | Phạm vi kiểm tra |
|---:|---|---|---|
| 1 | `AccountServiceTest` | `25 checks passed` | Thiết lập admin, PBKDF2 không lộ plaintext, đăng nhập/đăng xuất, gắn `employeeId`, tự đổi mật khẩu (`changeOwnPassword`), chặn admin đổi mật khẩu người khác, xác thực lại mật khẩu admin (step-up re-auth) khi tạo/nâng-hạ quyền/xóa `ADMIN`, cấm xóa admin cuối, khởi tạo `AccountPanel` & `LoginPanel`, fail-closed khi file hỏng |
| 2 | `CardLifecycleServiceTest` | `22 checks passed` | Khóa/mở khóa/thu hồi, lưu file, chặn quyền non-admin, `REVOKED` bất khả nghịch, `CardStatusSyncHook` (chip fail → host giữ nguyên), tích hợp US03 ↔ US10/US12 |
| 3 | `PolicyAuthorizationTest` | `4 checks passed` | Chặn gọi trực tiếp `FileAccessPolicyProvider.saveRule/saveGrant` khi chưa đăng nhập hoặc đăng nhập `USER` |
| 4 | `AccessPolicyManagementTest` | `27 checks passed` | Toàn bộ quy tắc quyền cố định (US01) và quyền tạm thời theo khung giờ (US02) |
| 5 | `AttendanceAndAccessTest` | `28 passed, 0 failed` | Hồi quy US10–US13, repository, APDU codec, ẩn PIN `[REDACTED]`, và 3 test gateway `TC-GW-04/05/06` |
| 6 | `PhotoPreparationTest` | `5 checks passed` | Chuẩn bị/nén JPEG ≤ 16.384 byte trên dữ liệu sinh độc lập |
| 7 | `PhotoTransferTest` | `all 9 checks passed` | Giao thức truyền ảnh 16 KiB round-trip bằng APDU giả độc lập |

---

### Phần B — Kiểm thử thủ công US04 (Đăng nhập, Phân quyền & Giao diện `USER`/`ADMIN`)

Chạy Host App (`MainApp`) ở chế độ mặc định **Thẻ ảo nội bộ**:

| Mã TC | Tiền điều kiện | Thao tác thực hiện | Kết quả mong đợi |
|---|---|---|---|
| **TC-U04-01** | Chưa có `host/data/accounts.tsv` | Mở `MainApp` | Hiện màn hình **Thiết lập Quản trị viên đầu tiên**, ẩn hoàn toàn các tab nghiệp vụ. Nhập tên ngắn (< 3 ký tự) hoặc mật khẩu < 8 ký tự → báo lỗi rõ ràng. Nhập tài khoản `admin` + mật khẩu demo ≥ 8 ký tự → tạo thành công và chuyển sang màn hình **Đăng nhập**. |
| **TC-U04-02** | Đang ở màn hình Đăng nhập | Nhập `admin` + mật khẩu sai → bấm **Đăng nhập** | Giữ nguyên ở màn hình Đăng nhập, hiện thanh lỗi `"Sai tài khoản hoặc mật khẩu."`, ô mật khẩu tự xóa trắng. |
| **TC-U04-03** | Đang ở màn hình Đăng nhập | Nhập đúng tài khoản/mật khẩu `ADMIN` | Vào **Giao diện Quản trị (ADMIN)**: tiêu đề ghi `ADMIN: admin`, hiện thanh công cụ phía trên và **7 tab cấp một** (`US10`, `US11`, `US13`, `US12` kèm cụm `Điều chỉnh thẻ mô phỏng`, `US01 · Quy tắc cố định`, `US02 · Quyền tạm thời`, `US04 · Tài khoản`). |
| **TC-U04-04** | Đang đăng nhập `ADMIN`, mở tab `US04 · Tài khoản` | Tạo tài khoản `nv01` vai trò `USER` và gắn nhân viên `EMP-001`; bấm **Sửa tài khoản** trên `nv01`; thử tạo thêm 1 `ADMIN` mới (`admin2`) rồi xóa `admin2`; thử xóa hoặc hạ quyền `admin` duy nhất | Tạo/sửa vai trò & nhân viên/xóa `USER` thành công; **form Sửa tài khoản không có ô đổi mật khẩu của người khác**. Khi tạo, nâng/hạ quyền hoặc xóa bất kỳ tài khoản `ADMIN` nào đều **bắt buộc nhập lại mật khẩu `ADMIN` hiện tại** (sai mật khẩu bị từ chối). Thử xóa hoặc hạ quyền `admin` duy nhất bị từ chối với `"Phải giữ ít nhất một quản trị viên."`. |
| **TC-U04-05** | Đang đăng nhập `ADMIN`, ở tab `US04 · Tài khoản` | Bấm **Đăng xuất** trong tab `US04 · Tài khoản` | Quay lại màn hình **Đăng nhập**, toàn bộ workspace bị ẩn. |
| **TC-U04-06** | Đang ở màn hình Đăng nhập | Đăng nhập bằng tài khoản `nv01` (`USER`, gắn `EMP-001`). Mở tab `US04 · Tài khoản`, bấm **Đổi mật khẩu**, nhập mật khẩu hiện tại + mật khẩu mới → đăng xuất và đăng nhập lại bằng mật khẩu mới | Vào **Giao diện Người dùng (USER)**: **ẩn hoàn toàn thanh công cụ & khung `jcsl` phía trên**; chỉ hiện **4 tab** (`US10`, `US11`, `US12`, `US04 · Tài khoản`). Ở `US10`/`US11`/`US12` chỉ thấy thẻ và lịch sử của riêng `EMP-001`. Ở tab `US04 · Tài khoản` có nút **Đổi mật khẩu** (tự đổi thành công, mật khẩu cũ bị từ chối khi đăng nhập lại), khung chờ US05 và nút **Đăng xuất**. |
| **TC-U04-07** | Đã tạo tài khoản | Mở file `host/data/accounts.tsv` bằng Notepad | Chỉ thấy header `EMPLOYEE_ACCOUNTS_V1` và các cột Base64 (tên, vai trò, số vòng lặp `210000`, salt, hash); **tuyệt đối không có mật khẩu bản rõ**. |

---

### Phần C — Kiểm thử thủ công US03 (Vòng đời thẻ — chế độ Thẻ ảo nội bộ)

Đăng nhập bằng tài khoản `ADMIN`, đảm bảo thanh trạng thái đang báo **Chế độ: Thẻ ảo nội bộ**:

| Mã TC | Tiền điều kiện | Thao tác thực hiện | Kết quả mong đợi |
|---|---|---|---|
| **TC-U03-01** | `CARD-001` đang `ACTIVE` | Mở tab `US12`, chọn `CARD-001`, chọn `LOCKED` → bấm **Áp dụng trạng thái thẻ** | Banner báo đã cập nhật host thành `LOCKED`; **dropdown thẻ đổi ngay thành `[LOCKED]`**; checkbox PIN tự bỏ chọn. Sang tab `US10` bấm chấm công và ở `US12` bấm kiểm tra ra vào → cả hai đều **từ chối** (`CARD_LOCKED`). Chọn `CARD-002` → trạng thái vẫn `ACTIVE` không bị ảnh hưởng. |
| **TC-U03-02** | `CARD-001` đang `LOCKED` | Đóng hoàn toàn Host App, mở lại và đăng nhập `ADMIN` | `CARD-001` vẫn giữ trạng thái `[LOCKED]` (đọc từ `host/data/card_statuses.tsv`). |
| **TC-U03-03** | `CARD-001` đang `LOCKED` | Ở tab `US12`, chọn `CARD-001` → đổi thành `ACTIVE`, tick `PIN đã xác thực` và `AES/RSA hợp lệ` → bấm **Áp dụng trạng thái thẻ** | Dropdown đổi thành `[ACTIVE]`. Chấm công ở `US10` và kiểm tra khu vực hợp lệ ở `US12` đều **cho phép** trở lại. |
| **TC-U03-04** | Chọn 1 thẻ demo riêng (VD `CARD-002`) | Đổi trạng thái thành `REVOKED` → bấm **Áp dụng trạng thái thẻ**. Sau đó thử đổi lại `ACTIVE` hoặc `LOCKED` | Dropdown đổi thành `[REVOKED]`; `US10` và `US12` từ chối (`CARD_REVOKED`). Mọi thao tác đổi lại `ACTIVE`/`LOCKED` đều bị từ chối với lỗi `"Thẻ đã thu hồi không thể mở lại."`, kể cả sau khi đóng mở lại app. |
| **TC-U03-05** | Đã có quy tắc/quyền tạm ở `US01–02` | Mở tab `US01–02` kiểm tra lại sau các bước khóa/thu hồi | Toàn bộ quy tắc cố định và quyền tạm đã lưu trong `access_policies.tsv` vẫn còn nguyên vẹn. |

---

### Phần D — Kiểm thử thủ công US03 đồng bộ trực tiếp với Java Card Simulator (`jcsl`)

**Tiền điều kiện:** `jcsw.exe` đang chạy ở `127.0.0.1:9025`, APDU Console trong Eclipse đã `disconnect;`, đăng nhập `ADMIN` trên Host App.

| Mã TC | Thao tác thực hiện | Kết quả mong đợi |
|---|---|---|
| **TC-JS-01** | Bấm **Cài 5 thẻ lên jcsl** (PIN mặc định `1234`) | Báo cài thành công 5 thẻ (`112233445501`..`05`), badge chuyển xanh lá `Chế độ: Simulator jcsl — Nhiều thẻ (127.0.0.1:9025)`. |
| **TC-JS-02** | Chọn `CARD-001` ở tab `US12` → đổi sang `LOCKED` → bấm **Áp dụng trạng thái thẻ**. Sau đó bấm **Đọc trạng thái jcsl** | Banner báo `"Đã cập nhật trạng thái jcsl và host cho CARD-001: LOCKED"`. Thanh **APDU trace** hiện `C-APDU 80 30 01 00 [] -> R-APDU [] SW=9000`. Hộp thoại **Đọc trạng thái jcsl** xác nhận chip đang `LOCKED`, `PIN đã xác thực: Chưa`. Thử `US10`/`US12` đều bị chip từ chối (`SW=0x6983`). |
| **TC-JS-03** | Đổi `CARD-001` lại `ACTIVE` → bấm **Áp dụng trạng thái thẻ** → bấm **Verify PIN** (`1234`) → bấm **Đọc trạng thái jcsl** | APDU trace hiện `80 30 00 00` → `SW=9000`, sau đó `Verify PIN` hiện `80 20 00 00 [REDACTED]` → `SW=9000`. Chip báo `ACTIVE`, `PIN đã xác thực: Có`. |
| **TC-JS-04** | Chọn thẻ demo `CARD-002` → đổi `REVOKED` → bấm **Áp dụng trạng thái thẻ** → thử đổi lại `ACTIVE`. *(Tùy chọn test lỗi: tắt `jcsw.exe` rồi thử đổi trạng thái `CARD-001`)* | `CARD-002` đồng bộ `REVOKED` trên cả chip (`80 30 02 00` → `SW=9000`) và host; thử mở lại bị chặn ngay. Nếu tắt `jcsw.exe` giữa chừng rồi bấm đổi trạng thái, app báo lỗi đồng bộ và **trạng thái host giữ nguyên không bị lệch**. |

---

## 4. Ảnh 16 KiB (trạng thái hiện tại)

Chưa có tab ảnh hay giao diện cấp thẻ trong nhánh này. Đã chuẩn bị độc lập bộ giảm kích thước/nén JPEG tối đa 16.384 byte ([PhotoPreparation.java](../host/src/com/nhom11/smartcard/host/service/PhotoPreparation.java)) và giao thức thử round-trip ([PhotoTransfer.java](../host/src/com/nhom11/smartcard/host/provider/PhotoTransfer.java)); chưa nối giao diện, applet hoặc US07, chưa có mã hóa AES. Nhánh `feat/photo-card` được giữ nguyên để đối chiếu khi tích hợp US07/US05.
