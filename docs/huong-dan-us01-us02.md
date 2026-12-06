# US01–US02 — Quản lý quyền truy cập mô phỏng

## Phạm vi và giới hạn

- Quy tắc và quyền tạm được quản lý **trên host**, áp dụng cho màn hình US12; nhân viên, thẻ và khu vực hiện vẫn là dữ liệu mẫu từ nhóm. Không dùng thông tin nhân viên thật.
- Đây là quản trị mô phỏng trên host (đã được bảo vệ bởi phân quyền `ADMIN` của US04 ở cả giao diện lẫn `FileAccessPolicyProvider`); tuy nhiên file quyền không mã hóa (Base64 chỉ là mã hóa biểu diễn), giờ do máy host cung cấp, và chưa đồng bộ/kiểm chứng các chính sách xuống applet.
- Ở chế độ jcsl hiện tại, gateway kiểm tra trạng thái/PIN của thẻ nhưng chỉ ghi bitmask ALLOW/DENY vào thông báo rồi trả eligible nếu APDU thành công. Quyết định chính sách của demo là ở host; không tuyên bố thẻ thực thi quyền. Chưa sửa hành vi gateway hoặc APDU trên nhánh này.
- Thẻ khóa/thu hồi và các kiểm tra bảo mật đang bật được xét trước quyền. Thứ tự ưu tiên quyết định truy cập: **Cấm tạm (`DENY` đang hiệu lực) > Quy tắc cố định (`ALLOW` đang bật) > Cấp tạm (`ALLOW` đang hiệu lực) > Mặc định `DENY`**.
- Ngoại lệ `DENY` chỉ áp dụng đúng nhân viên và khu vực trong khung giờ hiệu lực (không ảnh hưởng nhân viên khác cùng phòng ban); khi hết hạn hoặc bị thu hồi, quyền cố định (nếu có) tự động có hiệu lực trở lại. Ngoại lệ `DENY` hết hạn không gây nhầm lý do `TEMP_ACCESS_EXPIRED` khi nhân viên không có quyền nào khác (`NO_PERMISSION`).

## Sử dụng và nghiệm thu thủ công

1. Mở project `EmployeeSmartCardHost` trong Eclipse. Chạy cấu hình host `Run_Host_App_US10_US13` và đăng nhập bằng tài khoản `ADMIN` (xem thêm `docs/kiem-thu-us03-us04.md`); chưa cần simulator, để chế độ thẻ ảo nội bộ.
2. Mở tab **Quy tắc cố định** (US01) → tạo quy tắc, chọn khu vực, chọn phòng ban hoặc chức vụ từ danh mục tập trung (quản lý tại **Nhân sự & Thẻ → Phòng ban & Chức vụ**), chọn AND/OR khi chọn cả hai, chọn trạng thái bật. Hệ thống tự chống trùng: trùng quy tắc đang bật sẽ cảnh báo chặn lưu; trùng quy tắc đang tắt sẽ hỏi xác nhận bật lại quy tắc cũ thay vì tạo dòng trùng.
3. Sang **Kiểm tra qua cửa** (US12) chọn thẻ (có ô tìm kiếm nhanh cho `ADMIN`), khu vực (hoặc click trực tiếp trên sơ đồ mặt bằng) và thời điểm (có nút lịch chọn ngày/giờ) để thử cho phép/từ chối.
4. Mở tab **Ngoại lệ & Quyền tạm** (US02), chọn **Thêm ngoại lệ**, chọn nhân viên (ô tìm kiếm nhanh), khu vực, loại **`ALLOW` (Cấp tạm)** hoặc **`DENY` (Cấm tạm)**, chọn thời gian bằng nút lịch hoặc nhập `yyyy-MM-dd HH:mm:ss` (mặc định điền sẵn từ hiện tại đến +2 giờ). Hệ thống kiểm tra 5 tình huống trùng/xung đột (chặn trùng cùng loại đang hiệu lực giao khung giờ; hỏi xác nhận khi giao giờ khác loại `ALLOW`/`DENY`, khi từng có bản ghi đã thu hồi, hoặc khi đã có quy tắc cố định US01). Cả 2 bảng US01/US02 đều hỗ trợ sort đầu cột.
5. Trong US12, thử trước, đúng đầu, đúng cuối, sau cuối thời hạn. Thử khi có/không có quyền cố định khác và với thẻ khóa/thu hồi. Thay đổi được lưu ngay; đóng và mở lại host để xác minh. Nút **Nạp lại dữ liệu mẫu** chỉ khôi phục dữ liệu chấm công/nhật ký và mẫu nhân viên/thẻ; không xóa các quyền đã lưu.
6. Chạy `Run_Tests_US01_US02.launch` và `Run_Tests_US10_US13.launch` trong Eclipse. Kiểm tra tiếp jcsl, 5 thẻ, UI thực tế và hồi quy trước khi merge. Chưa có kiểm thử GUI tự động hay kiểm thử simulator cho nhánh này.

## Dữ liệu và xử lý lỗi

File là `host/data/access_policies.tsv` khi chạy từ gốc repo, hoặc `data/access_policies.tsv` khi chạy với working directory là `host/`. Đường dẫn được hiển thị ở đầu ứng dụng. Dữ liệu `host/data/` đã được `.gitignore` bỏ qua. Lần đầu chưa có file, ứng dụng tạo một file từ quyền mẫu hiện có; các lần sau nạp file đã lưu, không tự thay bằng mẫu. Nếu file hỏng hoặc không đọc được, ứng dụng báo lỗi và dừng thay vì ghi đè; sao lưu file và kiểm tra thủ công. Chỉ chạy một host cho cùng thư mục dữ liệu: chưa có khóa liên tiến trình.
