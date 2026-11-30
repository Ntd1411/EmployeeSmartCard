# Thiết kế Cơ sở dữ liệu SQLite (`host/data/smartcard.db`)

**Hệ quản trị CSDL:** SQLite 3 (JDBC driver nhúng `host/lib/sqlite-jdbc-3.42.0.0.jar`, không cần cài đặt server riêng).
**Khởi tạo tự động:** `SqliteDatabase` tự tạo đủ **8 bảng quan hệ** kèm `PRAGMA foreign_keys = ON` và 2 chỉ mục (index) khi mở `MainApp`.

---

## 1. Sơ đồ quan hệ thực thể (ER Diagram)

```mermaid
erDiagram
    employees ||--o{ virtual_cards : "so huu"
    employees ||--o{ accounts : "gan tai khoan"
    employees ||--o{ temporary_grants : "duoc cap"
    employees ||--o{ attendance_records : "cham cong"
    areas ||--o{ access_rules : "ap dung"
    areas ||--o{ temporary_grants : "cho phep"

    employees {
        TEXT employee_id PK
        TEXT full_name
        TEXT department
        TEXT position
        INTEGER active
    }
    virtual_cards {
        TEXT card_id PK
        TEXT employee_id FK
        TEXT status
        INTEGER pin_verified
        INTEGER crypto_verified
        TEXT issued_at
        BLOB photo_blob
    }
    areas {
        TEXT area_id PK
        INTEGER area_code UK
        TEXT area_name
        INTEGER security_level
    }
    access_rules {
        TEXT rule_id PK
        TEXT area_id FK
        TEXT department
        TEXT position
        TEXT match_mode
        INTEGER enabled
    }
    temporary_grants {
        TEXT grant_id PK
        TEXT employee_id FK
        TEXT area_id FK
        TEXT start_time
        TEXT end_time
        INTEGER revoked
        TEXT reason
    }
    accounts {
        TEXT username PK
        TEXT role
        INTEGER iterations
        TEXT salt_b64
        TEXT hash_b64
        TEXT employee_id FK
    }
    attendance_records {
        INTEGER seq PK
        TEXT record_id UK
        TEXT employee_id FK
        TEXT card_id
        TEXT event_type
        TEXT event_timestamp
        TEXT source
        TEXT note
    }
    access_logs {
        INTEGER seq PK
        TEXT log_id UK
        TEXT card_id
        TEXT employee_id
        TEXT area_id
        TEXT attempt_time
        TEXT decision
        TEXT reason_code
        TEXT reason_detail
        TEXT matched_rule_id
    }
```

---

## 2. Chi tiết 8 bảng và lớp DAO tương ứng

| Bảng SQLite | Lớp Java (`com.nhom11.smartcard.host.*`) | Phục vụ US | Ghi chú |
|---|---|---|---|
| `employees` | `db.SqliteEmployeeProvider` | **US05** (Nhi) | Có sẵn `save(Employee)`, `delete(id)`, `search(keyword)`, `findById`, `findAll` |
| `virtual_cards` | `db.SqliteVirtualCardProvider`, `service.CardLifecycleService`, `service.CardPhotoService` | **US03** (An), **US07–09** (Hoàng), **Ảnh 16 KiB** | Lưu trạng thái `ACTIVE`/`LOCKED`/`REVOKED` và ảnh JPEG ≤ 16 KiB dạng `BLOB` |
| `areas`, `access_rules`, `temporary_grants` | `db.SqliteAccessPolicyProvider` | **US01–02** (An), **US12** (Dũng) | Ràng buộc khóa ngoại tới `areas` và `employees`, chặn mở lại quyền tạm đã thu hồi |
| `accounts` | `service.AccountService(SqliteDatabase)` | **US04** (An) | Lưu PBKDF2-SHA256 (210.000 vòng + salt 16 byte), không lưu mật khẩu bản rõ |
| `attendance_records` | `db.SqliteAttendanceRepository` | **US10–11, US13** (Dũng), **US06** (Nhi) | Có cột `seq AUTOINCREMENT` giữ nguyên thứ tự khi trùng giây + index `(employee_id, event_timestamp)` |
| `access_logs` | `db.SqliteAccessLogRepository` | **US12** (Dũng) | Nhật ký kiểm soát ra vào + index `attempt_time` |

---

## 3. Hướng dẫn cho thành viên nhóm sau khi `git pull`

1. Trong Eclipse, nhấn chuột phải project `EmployeeSmartCardHost` → **Refresh (F5)** để nhận `host/lib/sqlite-jdbc-3.42.0.0.jar` đã khai báo trong `host/.classpath`.
2. Chạy `MainApp`: hệ thống tự tạo `host/data/smartcard.db`, tự nạp dữ liệu mẫu lần đầu và yêu cầu tạo tài khoản `ADMIN` đầu tiên (do chuyển từ file TSV sang SQLite).
3. Chạy kiểm thử CSDL: **Run As → Java Application** trên `SqliteDatabaseTest` (`13 checks passed`).
4. Để soi bảng trực tiếp khi demo/chụp hình Báo cáo Word: mở `host/data/smartcard.db` bằng **DB Browser for SQLite**.
