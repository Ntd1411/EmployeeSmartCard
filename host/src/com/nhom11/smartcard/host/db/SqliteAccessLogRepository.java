package com.nhom11.smartcard.host.db;

import com.nhom11.smartcard.host.model.AccessAttemptLog;
import com.nhom11.smartcard.host.model.AccessDecision;
import com.nhom11.smartcard.host.model.AccessReasonCode;
import com.nhom11.smartcard.host.repository.AccessLogRepository;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * SQLite-backed AccessLogRepository for US12 area access audit logs.
 */
public final class SqliteAccessLogRepository implements AccessLogRepository {

    private final SqliteDatabase db;

    public SqliteAccessLogRepository(SqliteDatabase db) {
        this.db = Objects.requireNonNull(db, "db");
    }

    @Override
    public synchronized AccessAttemptLog save(AccessAttemptLog log) {
        Objects.requireNonNull(log, "log");
        String sql = "INSERT INTO access_logs(log_id, card_id, employee_id, area_id, attempt_time, decision, reason_code, reason_detail, matched_rule_id) "
                + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)";
        try (Connection conn = db.openConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, log.getLogId());
            ps.setString(2, log.getCardId());
            ps.setString(3, log.getEmployeeId());
            ps.setString(4, log.getAreaId());
            ps.setString(5, log.getAttemptTime().toString());
            ps.setString(6, log.getDecision().name());
            ps.setString(7, log.getReasonCode().name());
            ps.setString(8, log.getReasonDetail());
            ps.setString(9, log.getMatchedRuleId());
            ps.executeUpdate();
            return log;
        } catch (SQLException ex) {
            throw new IllegalStateException("Lỗi lưu nhật ký ra vào SQLite: " + ex.getMessage(), ex);
        }
    }

    @Override
    public synchronized List<AccessAttemptLog> findAll() {
        String sql = "SELECT log_id, card_id, employee_id, area_id, attempt_time, decision, reason_code, reason_detail, matched_rule_id "
                + "FROM access_logs ORDER BY seq ASC";
        List<AccessAttemptLog> result = new ArrayList<>();
        try (Connection conn = db.openConnection(); PreparedStatement ps = conn.prepareStatement(sql);
                ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                result.add(new AccessAttemptLog(
                        rs.getString("log_id"),
                        rs.getString("card_id"),
                        rs.getString("employee_id"),
                        rs.getString("area_id"),
                        LocalDateTime.parse(rs.getString("attempt_time")),
                        AccessDecision.valueOf(rs.getString("decision")),
                        parseReasonCode(rs.getString("reason_code")),
                        rs.getString("reason_detail"),
                        rs.getString("matched_rule_id")));
            }
        } catch (SQLException ex) {
            throw new IllegalStateException("Lỗi đọc nhật ký ra vào từ SQLite: " + ex.getMessage(), ex);
        }
        return result;
    }

    private static AccessReasonCode parseReasonCode(String raw) {
        if (raw == null || raw.isBlank()) {
            return AccessReasonCode.NO_PERMISSION;
        }
        try {
            return AccessReasonCode.valueOf(raw.trim());
        } catch (IllegalArgumentException ex) {
            return AccessReasonCode.NO_PERMISSION;
        }
    }

    @Override
    public synchronized void clear() {
        try (Connection conn = db.openConnection(); Statement st = conn.createStatement()) {
            st.executeUpdate("DELETE FROM access_logs");
        } catch (SQLException ex) {
            throw new IllegalStateException("Lỗi xóa bảng access_logs: " + ex.getMessage(), ex);
        }
    }
}
