# Yêu cầu đề tài và các mốc báo cáo môn Smart Card 2026

> Chuyển đổi từ tài liệu gốc: file pdf yêu cầu project cuối kỳ (GV: Cao Vinh — CNTT, HVKTMM).
> **Lưu ý về mốc thời gian:** Ngày trong file PDF chỉ mang tính tham khảo từ mẫu; lịch thực tế của lớp có thể lùi/thay đổi (ví dụ: báo cáo tiến độ **Lần 1** thực tế vào **05/12**).

---

## 1. Ví dụ đề tài chuẩn (Thẻ bệnh nhân sử dụng Smart Card)

**Yêu cầu mẫu:**
- Có cơ chế xác thực thẻ bằng mã PIN; mã PIN có thể thay đổi và có giới hạn số lần nhập sai cho phép.
- Lưu thông tin cá nhân của chủ thẻ (`maBN`, `hoten`, `ngaysinh`, `quequan`, `matheBH`, ảnh).
- Các thông tin trước khi lưu phải được mã hóa (sử dụng AES với khóa được tạo ra từ mã PIN). Có thể thay đổi thông tin người dùng.
- Có chức năng nghiệp vụ chính (ví dụ nạp tiền, thanh toán tiền khám chữa bệnh). Mỗi thao tác quan trọng yêu cầu xác thực bằng mã PIN và mật mã khóa công khai (RSA hoặc ECC).
- Xây dựng phần mềm giao tiếp với thẻ trên máy tính để demo các chức năng.

---

## 2. Các mốc báo cáo Project môn Smart Card 2026

### Lần 1 *(PDF ghi 30/11/2026 — thực tế lớp báo cáo 05/12)*
**Yêu cầu tối thiểu:**
- Lên được giao diện cho phần mềm trên máy tính.
- Lên được ý tưởng chung cho bài toán, mô tả rõ ràng, chi tiết các chức năng.
- Tạo mã PIN, thay đổi mã PIN, kiểm tra mã PIN, có cơ chế giới hạn số lần nhập sai.
- Triển khai lưu thông tin lên thẻ.

### Lần 2 *(PDF ghi 14/12/2026)*
**Yêu cầu tối thiểu:**
- Triển khai lưu thông tin và mã hóa thông tin trên thẻ bằng mật mã khóa bí mật AES.
- Xác thực thẻ bằng mật mã khóa công khai RSA.

### Lần 3 — Báo cáo lấy điểm cuối kì *(PDF ghi dự kiến 28/12/2026)*
- Xây dựng được phần mềm giao tiếp trên máy tính, có CSDL.
- Hoàn thành Project với đầy đủ chức năng đã được mô tả trong bài toán.
- Báo cáo bản Word và bản PowerPoint (PP) để thuyết trình.

---

## 3. Yêu cầu báo cáo cuối kì và quy cách nộp bài

- **Nộp bản mềm (nén thành 1 file)** gồm đủ 5 thành phần:
  1. Project (mã nguồn)
  2. Báo cáo bản Word
  3. Video demo
  4. Phân công công việc (cụ thể ai làm gì)
  5. Điểm dự kiến
- **Quy tắc đặt tên:** Trừ thư mục Project, tất cả các file Word, Slide, Phân công và file nén tổng thể phải đặt tên theo mẫu:
  `Tên lớp tín chỉ_Tên nhóm_Tên đề tài`
  *(Ví dụ: `L01_Nhóm 1_Thẻ gửi xe`)*
- **Cấu trúc báo cáo Word:**
  - Tối thiểu **30 trang A4**, tập trung vào việc triển khai Project của nhóm, không đi sa đà vào cơ sở lý thuyết nền tảng.
  - Chỉ gồm **2 chương** (bỏ qua chương cơ sở lý thuyết):
    - **Chương 1:** Phân tích thiết kế *(trước khi phân tích thiết kế phải nêu rõ được bài toán)*.
    - **Chương 2:** Cài đặt và thực nghiệm.

### Thang điểm đánh giá (tổng 10 điểm)

| STT | Nội dung | Thang điểm | Lưu ý |
|---:|---|---:|---|
| 1 | Báo cáo bản Word | 0.5 điểm | |
| 2 | Khả năng thuyết trình | 0.5 điểm | |
| 3 | **Nội dung Project** | **5.0 điểm** | Chi tiết từng mục bên dưới |
| | - Giao diện đẹp | 0.5 điểm | |
| | - Khởi tạo thẻ | 0.5 điểm | |
| | - Thay đổi thông tin cá nhân | 0.5 điểm | |
| | - Mã hóa được thông tin | 1.0 điểm | |
| | - Thay đổi mã PIN, mã hóa mã PIN | 0.5 điểm | |
| | - Tạo được cặp khóa RSA | 0.5 điểm | |
| | - Xác thực được theo chức năng | 0.5 điểm | |
| | - Có CSDL | 0.5 điểm | |
| | - Có demo chức năng | 0.5 điểm | |
| 4 | Trả lời câu hỏi | 4.0 điểm | Nếu không trả lời được câu hỏi hoặc quá kém → **Fail luôn**, không xét 3 mục trên. |

### Quy định bắt buộc về hạn nộp
- **Hai ngày trước khi báo cáo**, các nhóm phải gửi **toàn bộ bản mềm** (đủ các file đính kèm nêu trên). Thiếu bất kỳ thành phần nào hoặc không gửi trước sẽ **không được báo cáo → Thi lại luôn**.
- Sau khi báo cáo, các nhóm phải nộp lại toàn bộ bản mềm đã chỉnh sửa theo deadline thông báo sau; quá hạn chưa gửi sẽ bị **hủy điểm → Thi lại**.
