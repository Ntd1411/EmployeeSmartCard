package com.nhom11.smartcard.host.db;

import com.nhom11.smartcard.host.model.AttendanceEventType;
import com.nhom11.smartcard.host.model.AttendanceRecord;
import com.nhom11.smartcard.host.repository.AttendanceRepository;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * SQLite-backed AttendanceRepository preserving insertion order on equal timestamps.
 */
public final class SqliteAttendanceRepository implements AttendanceRepository {

    private final SqliteDatabase db;

    public SqliteAttendanceRepository(SqliteDatabase db) {
        this.db = Objects.requireNonNull(db, "db");
    }

    @Override
    public synchronized AttendanceRecord save(AttendanceRecord record) {
        Objects.requireNonNull(record, "record");
        String sql = "INSERT INTO attendance_records(record_id, employee_id, card_id, event_type, event_timestamp, source, note) "
                + "VALUES (?, ?, ?, ?, ?, ?, ?)";
        try (Connection conn = db.openConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, record.getRecordId());
            ps.setString(2, record.getEmployeeId());
            ps.setString(3, record.getCardId());
            ps.setString(4, record.getEventType().name());
            ps.setString(5, record.getTimestamp().toString());
            ps.setString(6, record.getSource());
            ps.setString(7, record.getNote());
            ps.executeUpdate();
            return record;
        } catch (SQLException ex) {
            throw new IllegalStateException("Lỗi lưu bản ghi chấm công vào SQLite: " + ex.getMessage(), ex);
        }
    }

    @Override
    public synchronized List<AttendanceRecord> findAll() {
        String sql = "SELECT record_id, employee_id, card_id, event_type, event_timestamp, source, note "
                + "FROM attendance_records ORDER BY seq ASC";
        List<AttendanceRecord> result = new ArrayList<>();
        try (Connection conn = db.openConnection(); PreparedStatement ps = conn.prepareStatement(sql);
                ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                result.add(mapRow(rs));
            }
        } catch (SQLException ex) {
            throw new IllegalStateException("Lỗi đọc lịch sử chấm công từ SQLite: " + ex.getMessage(), ex);
        }
        return result;
    }

    @Override
    public synchronized List<AttendanceRecord> findByEmployee(String employeeId) {
        if (employeeId == null) {
            return List.of();
        }
        String sql = "SELECT record_id, employee_id, card_id, event_type, event_timestamp, source, note "
                + "FROM attendance_records WHERE employee_id = ? ORDER BY seq ASC";
        List<AttendanceRecord> result = new ArrayList<>();
        try (Connection conn = db.openConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, employeeId.trim());
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    result.add(mapRow(rs));
                }
            }
        } catch (SQLException ex) {
            throw new IllegalStateException("Lỗi đọc lịch sử chấm công theo nhân viên từ SQLite: " + ex.getMessage(), ex);
        }
        return result;
    }

    @Override
    public synchronized List<AttendanceRecord> findByDateRange(LocalDate fromDate, LocalDate toDate) {
        List<AttendanceRecord> result = new ArrayList<>();
        for (AttendanceRecord r : findAll()) {
            LocalDate d = r.getTimestamp().toLocalDate();
            if ((fromDate == null || !d.isBefore(fromDate)) && (toDate == null || !d.isAfter(toDate))) {
                result.add(r);
            }
        }
        return result;
    }

    @Override
    public synchronized List<AttendanceRecord> findByEmployeeAndDateRange(
            String employeeId, LocalDate fromDate, LocalDate toDate) {
        List<AttendanceRecord> base = (employeeId == null || employeeId.isBlank())
                ? findAll()
                : findByEmployee(employeeId);
        List<AttendanceRecord> result = new ArrayList<>();
        for (AttendanceRecord r : base) {
            LocalDate d = r.getTimestamp().toLocalDate();
            if ((fromDate == null || !d.isBefore(fromDate)) && (toDate == null || !d.isAfter(toDate))) {
                result.add(r);
            }
        }
        return result;
    }

    @Override
    public synchronized void clear() {
        try (Connection conn = db.openConnection(); Statement st = conn.createStatement()) {
            st.executeUpdate("DELETE FROM attendance_records");
        } catch (SQLException ex) {
            throw new IllegalStateException("Lỗi xóa bảng attendance_records: " + ex.getMessage(), ex);
        }
    }

    private static AttendanceRecord mapRow(ResultSet rs) throws SQLException {
        return new AttendanceRecord(
                rs.getString("record_id"),
                rs.getString("employee_id"),
                rs.getString("card_id"),
                AttendanceEventType.valueOf(rs.getString("event_type")),
                LocalDateTime.parse(rs.getString("event_timestamp")),
                rs.getString("source"),
                rs.getString("note"));
    }
}
