# Worklog — Team

> Ghi lại tất cả công việc đã làm theo ngày. Ai làm gì, kết quả gì.

---

## [2026-11-13]

| Member | Task | Status | Output | Time |
|--------|------|--------|--------|------|
| Codex | Add mandatory work-log rule and correct the filename casing | ✅ Done | Updated `AGENTS.md` to require `WORKLOG.md`; removed the mistakenly created lowercase `worklog.md`; verified both files | < 10m |
| Codex | Prepare the existing project for GitHub | ✅ Done | Attached the remote `main` history; added `.gitignore`; removed a machine-specific Javadoc path from `.classpath`; checked for secrets | < 10m |
| Codex | Clean source formatting before publication | ✅ Done | Removed trailing whitespace from `EmployeeCardApplet.java`; `git diff --check` passes | < 5m |
| Codex | Publish the project to GitHub | ✅ Done | Authenticated as `Ntd1411` over SSH and pushed the prepared project to `main` while preserving remote history | < 15m |

**Tổng kết ngày:** Đã bổ sung quy định ghi nhật ký, chuẩn hóa `WORKLOG.md`, thiết lập Git và xuất dự án lên nhánh `main` trên GitHub.

---

## [2026-11-22]

| Member | Task | Status | Output | Time |
|--------|------|--------|--------|------|
| Antigravity | Tạo tài liệu phân công công việc Nhóm 11 trong `docs/` | ✅ Done | Đã tạo `docs/phan-cong-cong-viec.md` (13 US, 53 SP, lịch trình 14 ngày và kế hoạch báo cáo Word) từ file phân công | < 10m |
| Antigravity | Tạo nhánh phát triển, commit tài liệu phân công và lập kế hoạch triển khai `US10`–`US13` | ✅ Done | Tạo nhánh `feat/attendance-access-control`, commit `docs/phan-cong-cong-viec.md` và `WORKLOG.md`; tạo kế hoạch chi tiết tại `docs/dung-plan.md` | < 15m |
| Antigravity | Triển khai Applet APDU chấm công/kiểm soát ra vào và dự án Host Eclipse cho `US10`–`US13` | ✅ Done | Cập nhật `EmployeeCardApplet.java` (lệnh `0x20`/`0x30`/`0x32`/`0x34`/`0x40`/`0x42`/`0x50`) và xây dựng project `host/` (`EmployeeSmartCardHost`) với model, provider, repository, service, Swing UI và `AttendanceAndAccessTest` | 1h |
| Antigravity | Chuẩn hóa cấu hình biên dịch Java 17 và file `.launch` cho Eclipse trên `host/` | ✅ Done | Thêm `host/.settings/org.eclipse.jdt.core.prefs` (`--release 17`), `Run_Host_App_US10_US13.launch`, `Run_Tests_US10_US13.launch` và kiểm tra chạy 21/21 test trên JRE 25 của Eclipse | 15m |
| Antigravity | Nối App Host trực tiếp tới Simulator `jcsl` qua APDU và mở rộng kiểm thử | ✅ Done | Thêm `ApduSimulatorCardGateway`, `SwitchableCardGateway`, thanh kết nối `jcsl` trên `MainApp`/`AccessSimulationPanel`; chạy 25/25 test đạt trên JRE 25 | 30m |
| Antigravity | Xử lý lỗi đơ giao diện khi `jcsl` đang bận giữ kết nối từ APDU Console | ✅ Done | Thêm timeout có thể ngắt trong `ApduSimulatorCardGateway.connect`, chạy kết nối qua `SwingWorker` ở `MainApp`, thêm test `TC-GW-05` (26/26 pass) | 15m |
| Antigravity | Sửa lỗi lệch trạng thái chấm công khi cùng giây, đồng bộ ca khi khởi động lại và tự lấy giờ hiện tại trên UI | ✅ Done | Giữ đúng thứ tự chèn theo thời gian ở `AttendanceService`/`ShiftPairingService`, bổ sung `syncFromRecords` trong `VirtualStoreCardGateway`/`MainApp`, bật tự cập nhật giờ ở `AttendancePanel`, thêm test `TC-10-05` (27/27 pass) | 15m |
| Antigravity | Hỗ trợ mô phỏng 5 thẻ độc lập theo AID riêng và cài đặt 1-click lên Simulator `jcsl` | ✅ Done | Nâng cấp `ApduSimulatorCardGateway` với ánh xạ AID `112233445501`..`112233445505`, `deployMultiCards` qua `AMService`, nút `Cài 5 thẻ lên jcsl` ở `MainApp`, kiểm thử `TC-GW-06` (28/28 pass) và kiểm tra thực tế trên `jcsl` | 30m |

**Tổng kết ngày:** Đã hoàn thiện tài liệu phân công Nhóm 11, kế hoạch triển khai, Applet + ứng dụng Host kết nối và mô phỏng 5 thẻ độc lập trên Java Card Simulator (`jcsl`) cho `US10`–`US13`, đạt 28/28 test tự động trên JRE 25 của Eclipse.

---

## [2026-11-24]

| Member | Task | Status | Output | Time |
|--------|------|--------|--------|------|
| Notion AI | Triển khai quản lý quyền US01–US02 phía host | 🔄 WIP | Thêm tạo/sửa/bật tắt quy tắc, cấp/sửa/thu hồi quyền tạm; lưu file và dùng trong US12, không thay applet. Đã biên dịch bản sao host với đích Java 17, 27 kiểm tra quản lý quyền đạt trên môi trường độc lập. Hồi quy cũ 25/28 đạt; 3 test gateway phụ thuộc bộ công cụ Windows/simulator không chạy được trong môi trường này. Chưa kiểm thử UI thủ công, jcsl, 5 thẻ hoặc bảo mật thật; xem `docs/huong-dan-us01-us02.md`. | — |
| Vũ Quốc An & Notion AI | Kiểm thử US01–US02 trên host mô phỏng | 🔄 WIP | An xác nhận bộ test US01–US02 pass; thử UI tạo và tắt quy tắc, quyền tạm trước/đúng/sau biên, mở lại host và thu hồi đều cho kết quả mong đợi. Hồi quy US10–US13 trên máy An: 25/28 pass, TC-GW-04/05/06 fail; cần kiểm tra cấu hình và simulator khi tích hợp. Sau thu hồi, thông báo có thể nhắc quyền mẫu cũ hết hạn gây nhầm lẫn. Chưa xác minh thực thi chính sách trên thẻ; chờ review và merge. | — |
| Notion AI | Lập kế hoạch US03–US04 và tích hợp ảnh | 🔄 WIP | Cập nhật `docs/ke-hoach-us03-us04.md`: gom việc thủ công, ghi lựa chọn của An và hiện trạng đồng bộ thẻ; An chọn làm host trước, thử tích hợp applet nếu không bị chặn. | — |
| Notion AI | Bắt đầu dịch vụ trạng thái thẻ US03 | 🔄 WIP | Thêm dịch vụ lưu trạng thái host, chặn khôi phục thẻ thu hồi và điểm kiểm tra quyền; trên bản sao Linux biên dịch Java 17, test mới đạt 10/10 kiểm tra và US01–US02 đạt 27 kiểm tra. Chưa nối giao diện hay applet; chưa nghiệm thu trên máy An. | — |
| Notion AI | Bắt đầu dịch vụ tài khoản US04 | 🔄 WIP | Thêm dịch vụ tài khoản local với phiên đăng nhập, vai trò, tạo/sửa/xóa, PBKDF2 có salt và giữ ít nhất một quản trị viên; 12/12 kiểm tra trên bản sao Linux. Chưa nối giao diện hay bảo vệ các luồng quản trị hiện có; ảnh chưa tích hợp. | — |
| Notion AI | Nối giao diện US03–US04 phía host | 🔄 WIP | Thêm tab tài khoản, kiểm tra quyền đối với thay đổi chính sách và thẻ, lưu trạng thái thẻ ảo. Trên bản sao Linux biên dịch Java 17: AccountServiceTest 13, CardLifecycleServiceTest 10, PolicyAuthorizationTest 4, AccessPolicyManagementTest 27 kiểm tra đạt; bộ cũ 25/28 với GW-04/05/06 thất bại trong môi trường thiếu công cụ Windows. Chưa test UI trên máy An; đang chặn đổi trạng thái khi jcsl kết nối vì chưa đồng bộ an toàn host/applet; chưa tích hợp ảnh. | — |
| Notion AI | Chuẩn bị độc lập xử lý ảnh 16 KiB | 🔄 WIP | Chọn lọc `PhotoTransfer` 16 KiB từ nhánh thử ảnh, thêm chuẩn bị JPEG và test dữ liệu sinh: PhotoTransferTest 9, PhotoPreparationTest 5 kiểm tra đạt trên bản sao Linux. Chưa nối applet/UI, chưa thử jcsl trên nhánh này, chưa kết nối US07/US05, chưa mã hóa. Hướng dẫn kiểm tra host: `docs/kiem-thu-us03-us04.md`. | — |

---

## [2026-11-30]

| Member | Task | Status | Output | Time |
|--------|------|--------|--------|------|
| Antigravity | Audit US03–US04, sửa lỗi UI/service, nối đồng bộ trạng thái thẻ với `jcsl` và kiểm thử toàn bộ | ✅ Done | Sửa lỗi refresh dropdown và ẩn nhãn non-admin ở `AccessSimulationPanel`, ẩn bảng tài khoản cho non-admin ở `AccountPanel`, `trim()` username ở `AccountService`; nối đồng bộ chip-trước-host-sau qua `CardLifecycleService.CardStatusSyncHook` + `ApduSimulatorCardGateway.setCardStatus`; bổ sung test sync hook và tích hợp US03↔US10/US12 trong `CardLifecycleServiceTest` (22/22 pass). Chạy đạt 7/7 bộ test (gồm `AttendanceAndAccessTest` 28/28 khi truyền `-Djc.simulator.home`), xác minh trực tiếp cài 5 thẻ và đồng bộ `LOCKED`/`ACTIVE`/`REVOKED` trên `jcsw.exe`; cập nhật `docs/kiem-thu-us03-us04.md`. | 20m |
| Antigravity | Thêm màn hình đăng nhập khởi đầu, tách giao diện `USER`/`ADMIN` và chuyển đổi PDF yêu cầu đề tài sang Markdown | ✅ Done | Thêm `LoginPanel.java` và `CardLayout` trong `MainApp.java` để bắt buộc đăng nhập trước khi vào workspace, tách rõ giao diện `USER` (3 tab vận hành, ẩn nút quản trị) và `ADMIN` (6 tab + nút quản trị + badge vai trò + nút Đăng xuất); chuyển `docs/380457193-1793635060488-viduyeucaudetai2026.pdf` sang `docs/yeu-cau-de-tai-2026.md`; chạy lại 7/7 bộ test đạt 100% và nâng cấp `docs/kiem-thu-us03-us04.md` (bổ sung lý thuyết PBKDF2/defense-in-depth/APDU/SW, điều kiện chuẩn bị và bảng test case chi tiết Phần A–D). | 25m |
| Antigravity | Giới hạn lịch sử theo cá nhân cho `USER`, tách riêng tab US01/US02, ẩn thanh công cụ trên cho `USER` và đặt nút Đăng xuất vào tab Tài khoản | ✅ Done | Bổ sung trường `employeeId` tùy chọn (tương thích ngược `accounts.tsv`) trong `AccountService`; lọc thẻ/lịch sử/ca làm việc/log ra vào và ẩn nút chỉnh giờ/ca lẻ/tua ngày cho `USER` trong `AttendancePanel`, `ShiftCalculationPanel`, `AccessSimulationPanel`; tách `AccessPolicyPanel` thành 2 tab cấp một `US01 · Quy tắc cố định` và `US02 · Quyền tạm thời`; giữ tab `US04 · Tài khoản` ở cuối cho cả `USER`/`ADMIN` kèm nút Đăng xuất và khung chờ hồ sơ US05; ẩn toàn bộ thanh trên (`topArea`) cho `USER` trong `MainApp`; chạy đạt 7/7 bộ test (`AccountServiceTest` 16/16, `AttendanceAndAccessTest` 28/28) và cập nhật `docs/kiem-thu-us03-us04.md`. | 20m |
| Antigravity | Chuyển quyền đổi mật khẩu sang chính chủ và chặn quản trị viên đổi mật khẩu tài khoản khác | ✅ Done | Thêm `AccountService.changeOwnPassword(...)` cho phép tài khoản đang đăng nhập tự đổi mật khẩu của mình (xác minh mật khẩu cũ); chặn truyền mật khẩu trong `AccountService.update(...)` bằng `SecurityException`; bỏ ô mật khẩu khỏi form Sửa tài khoản của `ADMIN` và thêm nút **Đổi mật khẩu** trong `AccountPanel`; mở rộng `AccountServiceTest` (20/20 pass), chạy đạt 7/7 bộ test và cập nhật `docs/kiem-thu-us03-us04.md`. | 10m |
| Antigravity | Sửa lỗi banner cảnh báo chưa gắn mã nhân viên bị giữ nguyên sau khi đăng nhập | ✅ Done | Reset `statusBanner`/`decisionBanner` về trạng thái mặc định trong `AttendancePanel.setScope` và `AccessSimulationPanel.setScope` khi chuyển phiên đăng nhập; biên dịch và chạy lại test pass. | 5m |
| Antigravity | Bổ sung xác thực lại mật khẩu quản trị viên (step-up re-auth) khi tạo, đổi quyền hoặc xóa tài khoản `ADMIN` | ✅ Done | Thêm `requireAdminPassword` trong `AccountService` cho thao tác tạo `ADMIN`, nâng/hạ quyền `ADMIN` và xóa `ADMIN`; bổ sung hộp thoại xác nhận mật khẩu quản trị viên trong `AccountPanel`; mở rộng `AccountServiceTest` (25/25 pass), chạy đạt 7/7 bộ test và cập nhật `docs/kiem-thu-us03-us04.md`. | 10m |
| Antigravity | Rà soát và đồng bộ toàn bộ tài liệu trong `docs/` theo hiện trạng mới nhất | ✅ Done | Cập nhật `docs/huong-dan-us01-us02.md` (phân quyền US04 & 2 tab cấp một US01/US02), `docs/ke-hoach-us03-us04.md` (đánh dấu hoàn thành checklist US03–US04 & `jcsl`), `docs/kiem-thu-us03-us04.md` (bổ sung lý thuyết tự đổi mật khẩu & step-up re-auth), và `docs/phan-cong-cong-viec.md` (cập nhật trạng thái US01–US04, US10–US13). | 5m |
| Antigravity | Tích hợp hoàn chỉnh ảnh thẻ 16 KiB (Applet + CAP + Service + Widget sẵn sàng cho US05/US07) | ✅ Done | Bổ sung 5 lệnh APDU ảnh 16 KiB (`0x10`–`0x14`, gồm `INS_PHOTO_INFO`) vào `EmployeeCardApplet.java` và tái sinh `deliverables/.../smartcard.cap` (JCDK Converter v26.0, 0 lỗi); tách `writePhoto`/`readPhoto`/`getPhotoSize` trong `PhotoTransfer.java`; thêm `writeCardPhoto`/`readCardPhoto` vào `ApduSimulatorCardGateway.java`; tạo `CardPhotoService.java` (chip-trước → host-sau + lưu `host/data/photos/<cardId>.jpg`), `EmployeePhotoWidget.java` và gắn mẫu vào `AccountPanel`/`MainApp`; tạo `CardPhotoServiceTest.java` (9/9 pass), chạy đạt 8/8 bộ test (`AttendanceAndAccessTest` 28/28) và xác minh trực tiếp cài 5 thẻ + ghi/đọc ảnh JPEG 2730 byte khớp từng byte trên `jcsw.exe`; viết `docs/tich-hop-anh-us05.md` (ghi rõ giới hạn chưa tự đẩy ảnh host khi cài mới 5 thẻ `jcsl`), đồng bộ `docs/ke-hoach-us03-us04.md` & `docs/kiem-thu-us03-us04.md`, và tạo `docs/code_walkthrough.md` tổng hợp lý thuyết + thứ tự đọc codebase. | 30m |
| Antigravity | Dọn repo sau khi merge PR #3 và PR #4: cập nhật `.gitignore`, ẩn cấu hình Eclipse cục bộ và xóa các nhánh đã merge/spike | ✅ Done | Bổ sung `/spikes/` và `/docs/*.pdf` vào `.gitignore`; dùng `git update-index --skip-worktree` cho 5 file cấu hình Eclipse cá nhân (giữ nguyên file gốc trên `main` cho nhóm); xóa nhánh `feat/card-lifecycle-auth`, `feat/photo-integration` và nhánh spike cũ `feat/photo-card` (cả local và remote). | 5m |
| Antigravity | Thiết lập CSDL quan hệ SQLite (8 bảng) cho toàn bộ ứng dụng Host | ✅ Done | Thêm `host/lib/sqlite-jdbc-3.42.0.0.jar` vào `host/.classpath`; tạo `SqliteDatabase` (8 bảng có khóa ngoại & index), `SqliteEmployeeProvider` (kèm CRUD/search cho US05), `SqliteVirtualCardProvider` (kèm `photo_blob` 16 KiB), `SqliteAccessPolicyProvider` (qua `ManageableAccessPolicyProvider`), `SqliteAttendanceRepository`, `SqliteAccessLogRepository`; bổ sung backend SQLite cho `AccountService`, `CardLifecycleService`, `CardPhotoService` và nối vào `MainApp` (`host/data/smartcard.db`); tạo `SqliteDatabaseTest` (13/13 pass), chạy đạt 9/9 bộ test (`AttendanceAndAccessTest` 28/28); viết `docs/thiet-ke-csdl-sqlite.md` kèm sơ đồ ER cho báo cáo Word. | 30m |

**Tổng kết ngày:** Hoàn thiện US03–US04 phía host kèm đồng bộ trạng thái thẻ an toàn với `jcsl` (chip trước, host sau), toàn bộ test tự động và xác minh thực tế trên `jcsw.exe` đều đạt.

---

## [2026-12-04]

| Member | Task | Status | Output | Time |
|--------|------|--------|--------|------|
| Antigravity | Audit nhánh US05–US06 của Nhi, mở PR #8 và cập nhật `docs/code_walkthrough.md` cho đủ 13/13 US | ✅ Done | Audit `EmployeeManagementService` & `AttendanceReportService`, chạy đạt 14/14 bộ test tự động trên Windows (`EmployeeManagementServiceTest` 20/20, `AttendanceReportServiceTest` 19/19, `AttendanceAndAccessTest` 28/28), mở PR #8 (đã merge vào `main`); bổ sung lý thuyết SQLite 10 bảng, US05–US09 (KEK–DEK AES-GCM, RSA-2048 challenge-response, CSV UTF-8 BOM & formula-injection) và bộ 8 câu hỏi vấn đáp vào `docs/code_walkthrough.md`. | 20m |
| Antigravity | Sửa lỗi đệ quy vô hạn (`StackOverflowError`) khi làm mới `EmployeeManagementPanel` | ✅ Done | Bỏ gọi `onEmployeesChanged.run()` bên trong callback `onGatewayActivity` của `EmployeePhotoWidget` ở `EmployeeManagementPanel` và thêm cờ chống tái nhập `refreshing` trong `refreshData()`; biên dịch và chạy lại test `EmployeeManagementServiceTest` (20/20) & `CardPhotoServiceTest` (9/9) pass. | 5m |

**Tổng kết ngày:** Hoàn tất hợp nhất đủ 13/13 US trên `main` (14/14 bộ test pass 100%) và chuẩn bị trọn bộ tài liệu lý thuyết + câu hỏi vấn đáp cho buổi báo cáo tiến độ 05/12.

---

## [2026-12-05]

| Member | Task | Status | Output | Time |
|--------|------|--------|--------|------|
| Antigravity | Nâng cấp US02 & `AccessControlService` theo mô hình **Explicit DENY > Explicit ALLOW > Default DENY** | ✅ Done | Thêm `TemporaryGrant.Effect` (`ALLOW`/`DENY`) và `AccessReasonCode.TEMPORARY_ACCESS_DENIED`; cập nhật `AccessControlService` xét `TEMPORARY_DENY` đang hiệu lực trước quy tắc cố định US01; bổ sung cột `effect` kèm auto-migration `ALTER TABLE` trong `SqliteDatabase`, cập nhật `SqliteAccessPolicyProvider`, `FileAccessPolicyProvider` và `AccessPolicyPanel` (cột `Loại` + dropdown `ALLOW`/`DENY`); mở rộng `AccessPolicyManagementTest` (32/32) & `SqliteDatabaseTest` (14/14), chạy đạt 14/14 bộ test (`AttendanceAndAccessTest` 28/28) và cập nhật `docs/huong-dan-us01-us02.md`. | 15m |

**Tổng kết ngày:** Chuẩn hóa phân quyền ra vào theo mô hình Explicit DENY > Explicit ALLOW > Default DENY, cho phép cấm tạm thời ghi đè quyền cố định.

---

## [YYYY-MM-DD]

| Member | Task | Status | Output | Time |
|--------|------|--------|--------|------|
| [Tên] | [mô tả task] | ✅ Done | [link/kết quả] | 2h |
| [Tên] | [mô tả task] | 🔄 WIP | [mô tả tiến độ] | 1.5h |
| [Tên] | [mô tả task] | ❌ Blocked | [lý do block] | - |

**Tổng kết ngày:** [1-2 câu về tiến độ chung]

---

## [2026-11-30]

| Member | Task | Status | Output | Time |
|--------|------|--------|--------|------|
| Antigravity | Audit US03–US04, sửa lỗi UI/service, nối đồng bộ trạng thái thẻ với `jcsl` và kiểm thử toàn bộ | ✅ Done | Sửa lỗi refresh dropdown và ẩn nhãn non-admin ở `AccessSimulationPanel`, ẩn bảng tài khoản cho non-admin ở `AccountPanel`, `trim()` username ở `AccountService`; nối đồng bộ chip-trước-host-sau qua `CardLifecycleService.CardStatusSyncHook` + `ApduSimulatorCardGateway.setCardStatus`; bổ sung test sync hook và tích hợp US03↔US10/US12 trong `CardLifecycleServiceTest` (22/22 pass). Chạy đạt 7/7 bộ test (gồm `AttendanceAndAccessTest` 28/28 khi truyền `-Djc.simulator.home`), xác minh trực tiếp cài 5 thẻ và đồng bộ `LOCKED`/`ACTIVE`/`REVOKED` trên `jcsw.exe`; cập nhật `docs/kiem-thu-us03-us04.md`. | 20m |
| Antigravity | Thêm màn hình đăng nhập khởi đầu, tách giao diện `USER`/`ADMIN` và chuyển đổi PDF yêu cầu đề tài sang Markdown | ✅ Done | Thêm `LoginPanel.java` và `CardLayout` trong `MainApp.java` để bắt buộc đăng nhập trước khi vào workspace, tách rõ giao diện `USER` (3 tab vận hành, ẩn nút quản trị) và `ADMIN` (6 tab + nút quản trị + badge vai trò + nút Đăng xuất); chuyển `docs/380457193-1793635060488-viduyeucaudetai2026.pdf` sang `docs/yeu-cau-de-tai-2026.md`; chạy lại 7/7 bộ test đạt 100% và nâng cấp `docs/kiem-thu-us03-us04.md` (bổ sung lý thuyết PBKDF2/defense-in-depth/APDU/SW, điều kiện chuẩn bị và bảng test case chi tiết Phần A–D). | 25m |
| Antigravity | Giới hạn lịch sử theo cá nhân cho `USER`, tách riêng tab US01/US02, ẩn thanh công cụ trên cho `USER` và đặt nút Đăng xuất vào tab Tài khoản | ✅ Done | Bổ sung trường `employeeId` tùy chọn (tương thích ngược `accounts.tsv`) trong `AccountService`; lọc thẻ/lịch sử/ca làm việc/log ra vào và ẩn nút chỉnh giờ/ca lẻ/tua ngày cho `USER` trong `AttendancePanel`, `ShiftCalculationPanel`, `AccessSimulationPanel`; tách `AccessPolicyPanel` thành 2 tab cấp một `US01 · Quy tắc cố định` và `US02 · Quyền tạm thời`; giữ tab `US04 · Tài khoản` ở cuối cho cả `USER`/`ADMIN` kèm nút Đăng xuất và khung chờ hồ sơ US05; ẩn toàn bộ thanh trên (`topArea`) cho `USER` trong `MainApp`; chạy đạt 7/7 bộ test (`AccountServiceTest` 16/16, `AttendanceAndAccessTest` 28/28) và cập nhật `docs/kiem-thu-us03-us04.md`. | 20m |
| Antigravity | Chuyển quyền đổi mật khẩu sang chính chủ và chặn quản trị viên đổi mật khẩu tài khoản khác | ✅ Done | Thêm `AccountService.changeOwnPassword(...)` cho phép tài khoản đang đăng nhập tự đổi mật khẩu của mình (xác minh mật khẩu cũ); chặn truyền mật khẩu trong `AccountService.update(...)` bằng `SecurityException`; bỏ ô mật khẩu khỏi form Sửa tài khoản của `ADMIN` và thêm nút **Đổi mật khẩu** trong `AccountPanel`; mở rộng `AccountServiceTest` (20/20 pass), chạy đạt 7/7 bộ test và cập nhật `docs/kiem-thu-us03-us04.md`. | 10m |
| Antigravity | Sửa lỗi banner cảnh báo chưa gắn mã nhân viên bị giữ nguyên sau khi đăng nhập | ✅ Done | Reset `statusBanner`/`decisionBanner` về trạng thái mặc định trong `AttendancePanel.setScope` và `AccessSimulationPanel.setScope` khi chuyển phiên đăng nhập; biên dịch và chạy lại test pass. | 5m |
| Antigravity | Bổ sung xác thực lại mật khẩu quản trị viên (step-up re-auth) khi tạo, đổi quyền hoặc xóa tài khoản `ADMIN` | ✅ Done | Thêm `requireAdminPassword` trong `AccountService` cho thao tác tạo `ADMIN`, nâng/hạ quyền `ADMIN` và xóa `ADMIN`; bổ sung hộp thoại xác nhận mật khẩu quản trị viên trong `AccountPanel`; mở rộng `AccountServiceTest` (25/25 pass), chạy đạt 7/7 bộ test và cập nhật `docs/kiem-thu-us03-us04.md`. | 10m |
| Antigravity | Rà soát và đồng bộ toàn bộ tài liệu trong `docs/` theo hiện trạng mới nhất | ✅ Done | Cập nhật `docs/huong-dan-us01-us02.md` (phân quyền US04 & 2 tab cấp một US01/US02), `docs/ke-hoach-us03-us04.md` (đánh dấu hoàn thành checklist US03–US04 & `jcsl`), `docs/kiem-thu-us03-us04.md` (bổ sung lý thuyết tự đổi mật khẩu & step-up re-auth), và `docs/phan-cong-cong-viec.md` (cập nhật trạng thái US01–US04, US10–US13). | 5m |
| Antigravity | Tích hợp hoàn chỉnh ảnh thẻ 16 KiB (Applet + CAP + Service + Widget sẵn sàng cho US05/US07) | ✅ Done | Bổ sung 5 lệnh APDU ảnh 16 KiB (`0x10`–`0x14`, gồm `INS_PHOTO_INFO`) vào `EmployeeCardApplet.java` và tái sinh `deliverables/.../smartcard.cap` (JCDK Converter v26.0, 0 lỗi); tách `writePhoto`/`readPhoto`/`getPhotoSize` trong `PhotoTransfer.java`; thêm `writeCardPhoto`/`readCardPhoto` vào `ApduSimulatorCardGateway.java`; tạo `CardPhotoService.java` (chip-trước → host-sau + lưu `host/data/photos/<cardId>.jpg`), `EmployeePhotoWidget.java` và gắn mẫu vào `AccountPanel`/`MainApp`; tạo `CardPhotoServiceTest.java` (9/9 pass), chạy đạt 8/8 bộ test (`AttendanceAndAccessTest` 28/28) và xác minh trực tiếp cài 5 thẻ + ghi/đọc ảnh JPEG 2730 byte khớp từng byte trên `jcsw.exe`; viết `docs/tich-hop-anh-us05.md` (ghi rõ giới hạn chưa tự đẩy ảnh host khi cài mới 5 thẻ `jcsl`), đồng bộ `docs/ke-hoach-us03-us04.md` & `docs/kiem-thu-us03-us04.md`, và tạo `docs/code_walkthrough.md` tổng hợp lý thuyết + thứ tự đọc codebase. | 30m |
| Antigravity | Dọn repo sau khi merge PR #3 và PR #4: cập nhật `.gitignore`, ẩn cấu hình Eclipse cục bộ và xóa các nhánh đã merge/spike | ✅ Done | Bổ sung `/spikes/` và `/docs/*.pdf` vào `.gitignore`; dùng `git update-index --skip-worktree` cho 5 file cấu hình Eclipse cá nhân (giữ nguyên file gốc trên `main` cho nhóm); xóa nhánh `feat/card-lifecycle-auth`, `feat/photo-integration` và nhánh spike cũ `feat/photo-card` (cả local và remote). | 5m |
| Antigravity | Thiết lập CSDL quan hệ SQLite (8 bảng) cho toàn bộ ứng dụng Host | ✅ Done | Thêm `host/lib/sqlite-jdbc-3.42.0.0.jar` vào `host/.classpath`; tạo `SqliteDatabase` (8 bảng có khóa ngoại & index), `SqliteEmployeeProvider` (kèm CRUD/search cho US05), `SqliteVirtualCardProvider` (kèm `photo_blob` 16 KiB), `SqliteAccessPolicyProvider` (qua `ManageableAccessPolicyProvider`), `SqliteAttendanceRepository`, `SqliteAccessLogRepository`; bổ sung backend SQLite cho `AccountService`, `CardLifecycleService`, `CardPhotoService` và nối vào `MainApp` (`host/data/smartcard.db`); tạo `SqliteDatabaseTest` (13/13 pass), chạy đạt 9/9 bộ test (`AttendanceAndAccessTest` 28/28); viết `docs/thiet-ke-csdl-sqlite.md` kèm sơ đồ ER cho báo cáo Word. | 30m |

**Tổng kết ngày:** Hoàn thiện US03–US04 phía host kèm đồng bộ trạng thái thẻ an toàn với `jcsl` (chip trước, host sau), toàn bộ test tự động và xác minh thực tế trên `jcsw.exe` đều đạt.

---

## [2026-12-01]

| Member | Task | Status | Output | Time |
|--------|------|--------|--------|------|
| Antigravity | Rà soát codebase hiện tại và lập kế hoạch triển khai chi tiết cho `US07`, `US08`, `US09` | ✅ Done | Tạo `docs/ke-hoach-us07-us09.md` (kiểm kê hiện trạng Applet/SQLite/Host, thiết kế mở rộng 2 bảng SQLite `card_security_profiles` & `security_test_logs`, bảng lệnh APDU `0x22`/`0x24`/`0x60..0x66`, thiết kế chi tiết `US07`–`US09`, lộ trình 14 ngày và ma trận 16 test case) | 15m |
| Antigravity | Rà soát và chỉnh sửa kế hoạch `US07`–`US09` đối chiếu trực tiếp với code hiện có trước khi lập trình | ✅ Done | Cập nhật `docs/ke-hoach-us07-us09.md`: chuẩn hóa mô hình KEK–DEK phân biệt giả mạo AES với lệch hồ sơ `US05`, khóa bypass checkbox ở `AccessSimulationPanel`, sửa thiết kế `cachedPinsByCard` ở `ApduSimulatorCardGateway`, hỗ trợ lịch sử thẻ `REVOKED` ở `US07`, đồng bộ `SCROLL_TAB_LAYOUT` và chuẩn test Java thuần không JUnit | 10m |
| Antigravity | Triển khai Giai đoạn 1 (`SQLite + US07 + US08`): mở rộng CSDL, tạo & quản lý thẻ ảo, xác thực/đổi/mở khóa PIN | ✅ Done | Thêm `SecurityOperation`, `SecurityOutcome`, `CardSecurityProfile`, `SecurityTestLog`; thêm 2 bảng `card_security_profiles` & `security_test_logs` trong `SqliteDatabase` và `SqliteCardSecurityRepository`; thêm `AesCardCipher` (PBKDF2 + KEK–DEK AES-GCM), `RsaCardAuthenticator`, `CardIssuanceService`, `CardPinService`; nâng cấp `SqliteVirtualCardProvider.updateVerificationFlags`, `CardLifecycleService`, `ApduSimulatorCardGateway` (`cachedPinsByCard`, `changePin`/`unblockPin`), `AccessSimulationPanel` (khóa checkbox giả lập), `PinDialog`, `CardManagementPanel` (`US07·08 · Thẻ & PIN`) và nối `MainApp`; tạo `CardIssuanceServiceTest` (18/18 pass) & `CardPinServiceTest` (22/22 pass); chạy lại 10/10 bộ test không phụ thuộc simulator đều đạt 100% (`AttendanceAndAccessTest` 25/28 do máy hiện thiếu `JC_HOME_SIMULATOR`) | 40m |
| Antigravity | Triển khai Giai đoạn 2 (`US09`): bảo mật AES-GCM, xác thực RSA-2048 và kịch bản phát hiện giả mạo | ✅ Done | Thêm `CardCryptoService` (xác minh 2 lớp AES-GCM + Challenge-Response RSA-2048, đồng bộ hồ sơ `US05`, 3 kịch bản thử nghiệm giả mạo RSA/AES/tráo thẻ); tạo `SecuritySimulationPanel` (`US09 · Bảo mật AES/RSA`) và nối vào `MainApp`; tạo `CardCryptoSecurityTest` (28/28 pass); cập nhật `docs/phan-cong-cong-viec.md`; chạy lại 11/11 bộ test không phụ thuộc simulator đạt 100% (`AttendanceAndAccessTest` 25/28 trên máy thiếu `JC_HOME_SIMULATOR`) | 25m |
| Antigravity | Kiểm tra rà soát cuối cùng toàn repo (`git diff --check`, luồng ảnh thẻ cấp lại, hồi quy toàn bộ) | ✅ Done | Nâng cấp `CardPhotoService.findCardIdForEmployee` ưu tiên thẻ `ACTIVE > LOCKED > REVOKED` (tránh chọn nhầm thẻ cũ đã thu hồi khi xem ảnh bên `AccountPanel`); kiểm tra `git diff --check` sạch; biên dịch và chạy lại đủ 11/11 bộ test không phụ thuộc simulator đạt 100% | 5m |

**Tổng kết ngày:** Đã hoàn thành lập kế hoạch, rà soát và triển khai trọn vẹn `US07`–`US09` phía ứng dụng Host/SQLite (tạo & quản lý thẻ ảo, xác thực/đổi/khóa PIN 3 lần sai, bảo mật AES-GCM + RSA-2048 chống giả mạo và 3 bộ test mới đạt 100%). Phần đồng bộ APDU mở rộng trên `EmployeeCardApplet` (`0x22`, `0x24`, `0x60..0x66`) chưa sửa do máy hiện tại chưa cài JCDK (`JC_TOOLS_HOME`) để build lại `smartcard.cap`.

---

## [2026-12-02]

| Member | Task | Status | Output | Time |
|--------|------|--------|--------|------|
| Phạm Hoa Nhi & Antigravity | Triển khai `US05` (Quản lý hồ sơ nhân viên CRUD, tìm kiếm, ảnh 16 KiB) và `US06` (Xem lịch sử chấm công, lọc và xuất báo cáo CSV) phía Host/SQLite | ✅ Done | Thêm `EmployeeManagementService`, `AttendanceReportService`, `EmployeeManagementPanel` (`US05 · Nhân viên` cho `ADMIN`, gắn `EmployeePhotoWidget`), `AttendanceReportPanel` (`US06 · Lịch sử & Báo cáo` cho `ADMIN`/`USER`, xuất CSV UTF-8 BOM từ nguồn `AttendanceRepository` + `ShiftPairingService` + `AttendanceStatisticsService`); cập nhật tối thiểu `AccountPanel` (hiển thị chi tiết chức vụ/trạng thái US05 cho `USER`) và `MainApp`; tạo `EmployeeManagementServiceTest` (20/20 pass) & `AttendanceReportServiceTest` (19/19 pass); chạy hồi quy đạt 13/13 bộ test không phụ thuộc simulator (`AttendanceAndAccessTest` 25/28 do máy thiếu `JC_HOME_SIMULATOR`); cập nhật `docs/phan-cong-cong-viec.md`. | 35m |

**Tổng kết ngày:** Đã hoàn thành trọn vẹn `US05` và `US06` phía ứng dụng Host/SQLite với tác động tối thiểu lên mã nguồn thành viên khác; 13/13 bộ test tự động không phụ thuộc simulator đều đạt 100%. Báo cáo Word (`.docx`) giữ nguyên kế hoạch thực hiện sau.

---

## [2026-12-04]

| Member | Task | Status | Output | Time |
|--------|------|--------|--------|------|
| Antigravity | Audit nhánh US05–US06 của Nhi, mở PR #8 và cập nhật `docs/code_walkthrough.md` cho đủ 13/13 US | ✅ Done | Audit `EmployeeManagementService` & `AttendanceReportService`, chạy đạt 14/14 bộ test tự động trên Windows (`EmployeeManagementServiceTest` 20/20, `AttendanceReportServiceTest` 19/19, `AttendanceAndAccessTest` 28/28), mở PR #8 (đã merge vào `main`); bổ sung lý thuyết SQLite 10 bảng, US05–US09 (KEK–DEK AES-GCM, RSA-2048 challenge-response, CSV UTF-8 BOM & formula-injection) và bộ 8 câu hỏi vấn đáp vào `docs/code_walkthrough.md`. | 20m |
| Antigravity | Sửa lỗi đệ quy vô hạn (`StackOverflowError`) khi làm mới `EmployeeManagementPanel` | ✅ Done | Bỏ gọi `onEmployeesChanged.run()` bên trong callback `onGatewayActivity` của `EmployeePhotoWidget` ở `EmployeeManagementPanel` và thêm cờ chống tái nhập `refreshing` trong `refreshData()`; biên dịch và chạy lại test `EmployeeManagementServiceTest` (20/20) & `CardPhotoServiceTest` (9/9) pass. | 5m |
| Antigravity | Sửa lỗi vỡ layout `LoginPanel` và lệch tương phản Dark GTK / HiDPI trên Linux | ✅ Done | Bỏ kích thước cố định `440x290` ở `LoginPanel` để khung tự co giãn theo nội dung, đặt màu chữ rõ cho nhãn form và co giãn cỡ chữ tiêu đề; trong `MainApp` bổ sung `configureLinuxDisplayDefaults()` (`uiScale=2` trên Linux Wayland, LCD anti-aliasing) và chuyển sang `Nimbus` + font `Noto Sans` khi hệ thống dùng `GTKLookAndFeel` (không ảnh hưởng Windows), đồng thời đặt `foreground` rõ cho `EmployeePhotoWidget` và `StatisticsPanel`; kiểm tra biên dịch, scale/layout và test đạt. | 15m |

**Tổng kết ngày:** Hoàn tất hợp nhất đủ 13/13 US trên `main` (14/14 bộ test pass 100%) và chuẩn bị trọn bộ tài liệu lý thuyết + câu hỏi vấn đáp cho buổi báo cáo tiến độ 05/12.

---

## [2026-12-05]

| Member | Task | Status | Output | Time |
|--------|------|--------|--------|------|
| Antigravity | Bổ sung APDU đổi PIN (`0x22`) & mở khóa PIN (`0x24`) vào `EmployeeCardApplet` và tái sinh `smartcard.cap` | ✅ Done | Thêm `INS_CHANGE_PIN` (`0x22`) và `INS_UNBLOCK_PIN` (`0x24`) vào `EmployeeCardApplet.java` (kiểm tra P1/P2, trạng thái thẻ, độ dài PIN 4–8 byte, xóa bộ đệm APDU sau xử lý); biên dịch lại với JDK `-source 10 -target 10` và tái sinh `deliverables/EmployeeSmartCard/com/nhom11/smartcard/javacard/smartcard.{cap,jca,exp}` (JCDK Converter v26.0, 0 lỗi); kiểm thử trực tiếp 10 kịch bản APDU trên `jcsl` cô lập cùng `AttendanceAndAccessTest` (28/28 pass) và `CardPinServiceTest` (22/22 pass). | 15m |
| Antigravity | Sửa lỗi `deployMultiCards` gỡ/cài lại gói CAP âm thầm thất bại khi trên `jcsl` còn nhiều instance | ✅ Done | Trong `ApduSimulatorCardGateway.deployMultiCards`, dùng `unload(PACKAGE_AID_STR, true)` để gỡ sạch gói và các instance liên quan (kèm fallback gỡ từng AID một) và kiểm tra chặt `SW=0x9000` từ `AMSession.run(...)` thay vì bỏ qua danh sách `ResponseAPDU`; tái kiểm thử kịch bản 6 AID cũ → `deployMultiCards` → `0x22`/`0x24` trên `jcsl` cô lập và chạy test Host đều đạt. | 10m |
| Antigravity | Lưu và đọc hồ sơ nhân viên mã hóa AES-GCM trực tiếp trên chip `jcsl` (`INS 0x64`/`0x66`) | ✅ Done | Thêm `INS_WRITE_ENC_PROFILE` (`0x64`) & `INS_READ_ENC_PROFILE` (`0x66`) kèm buffer `250B` có cổng PIN vào `EmployeeCardApplet.java` và tái sinh `smartcard.cap` (0 lỗi); bổ sung `writeEncryptedProfile`/`readEncryptedProfile` trong `ApduSimulatorCardGateway`, nối `CardCryptoService` (`verifyCardSecurity` đọc từ chip `jcsl`, `syncCardProfileWithEmployee` ghi chip trước → SQLite sau, `pushProfileToChipIfConnected`) và tự đẩy hồ sơ khi bấm `Cài 5 thẻ lên jcsl` trong `MainApp`; kiểm thử 7 kịch bản end-to-end trên `jcsl` (`129 bytes`) cùng 5 bộ test Host đều đạt. | 20m |
| Antigravity | Nối chức năng cấp thẻ mới (`US07`) cài trực tiếp instance AID, PIN, hồ sơ AES và ảnh lên chip `jcsl` | ✅ Done | Bổ sung `provisionNewCard(...)` (cài instance `CARD-001`..`CARD-255` qua `AMService`, đặt PIN bằng `0x24`, ghi hồ sơ AES bằng `0x64`, ghi ảnh bằng `0x10`–`0x12`, rồi `SELECT` reset cờ PIN) và chống trùng AID trong `deployMultiCards` ở `ApduSimulatorCardGateway`; tích hợp chip-trước → SQLite-sau vào `CardIssuanceService.issueCard(...)`; cập nhật nút `Cài các thẻ lên jcsl` ở `MainApp` và dialog cấp thẻ ở `CardManagementPanel`; kiểm thử cấp mới `CARD-006` trực tiếp lên `jcsl` cô lập (`19029`) cùng 6 bộ test Host đều đạt. | 25m |

**Tổng kết ngày:** Hoàn thiện xử lý đổi PIN (`0x22`), mở khóa PIN (`0x24`), lưu/đọc hồ sơ nhân viên mã hóa AES (`0x64`/`0x66`) và cấp thẻ mới trực tiếp lên chip `jcsl`.

---

## [2026-12-05]

| Member | Task | Status | Output | Time |
|--------|------|--------|--------|------|
| Antigravity | Nâng cấp US02 & `AccessControlService` theo mô hình **Explicit DENY > Explicit ALLOW > Default DENY** | ✅ Done | Thêm `TemporaryGrant.Effect` (`ALLOW`/`DENY`) và `AccessReasonCode.TEMPORARY_ACCESS_DENIED`; cập nhật `AccessControlService` xét `TEMPORARY_DENY` đang hiệu lực trước quy tắc cố định US01; bổ sung cột `effect` kèm auto-migration `ALTER TABLE` trong `SqliteDatabase`, cập nhật `SqliteAccessPolicyProvider`, `FileAccessPolicyProvider` và `AccessPolicyPanel` (cột `Loại` + dropdown `ALLOW`/`DENY`); mở rộng `AccessPolicyManagementTest` (32/32) & `SqliteDatabaseTest` (14/14), chạy đạt 14/14 bộ test (`AttendanceAndAccessTest` 28/28) và cập nhật `docs/huong-dan-us01-us02.md`. | 15m |

**Tổng kết ngày:** Chuẩn hóa phân quyền ra vào theo mô hình Explicit DENY > Explicit ALLOW > Default DENY, cho phép cấm tạm thời ghi đè quyền cố định.

---

## [YYYY-MM-DD]

| Member | Task | Status | Output | Time |
|--------|------|--------|--------|------|
| | | | | |

**Tổng kết ngày:**

---

<!-- Format: copy block trên cho mỗi ngày làm việc -->
