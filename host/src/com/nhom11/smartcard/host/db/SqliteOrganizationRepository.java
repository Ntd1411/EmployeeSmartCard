package com.nhom11.smartcard.host.db;

import java.io.IOException;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * SQLite repository for centralized Department and Position master lists.
 * Enforces uniqueness, transactional rename propagation, and referential deletion guards.
 */
public final class SqliteOrganizationRepository {

    private final SqliteDatabase db;
    private final Runnable requireAdmin;

    public SqliteOrganizationRepository(SqliteDatabase db, Runnable requireAdmin) throws IOException {
        this.db = Objects.requireNonNull(db, "db");
        this.requireAdmin = Objects.requireNonNull(requireAdmin, "requireAdmin");
        syncFromExistingData();
    }

    /** Seeds departments and positions from existing employees and access rules without overwriting. */
    public synchronized void syncFromExistingData() throws IOException {
        try (Connection conn = db.openConnection(); Statement st = conn.createStatement()) {
            st.execute("INSERT OR IGNORE INTO departments(name) "
                    + "SELECT DISTINCT TRIM(department) FROM employees WHERE department IS NOT NULL AND TRIM(department) <> ''");
            st.execute("INSERT OR IGNORE INTO departments(name) "
                    + "SELECT DISTINCT TRIM(department) FROM access_rules WHERE department IS NOT NULL AND TRIM(department) <> ''");
            st.execute("INSERT OR IGNORE INTO positions(name) "
                    + "SELECT DISTINCT TRIM(position) FROM employees WHERE position IS NOT NULL AND TRIM(position) <> ''");
            st.execute("INSERT OR IGNORE INTO positions(name) "
                    + "SELECT DISTINCT TRIM(position) FROM access_rules WHERE position IS NOT NULL AND TRIM(position) <> ''");
        } catch (SQLException ex) {
            throw new IOException("Không thể đồng bộ danh mục phòng ban/chức vụ: " + ex.getMessage(), ex);
        }
    }

    public synchronized List<String> listDepartments() {
        return listNames("departments");
    }

    public synchronized List<String> listPositions() {
        return listNames("positions");
    }

    public synchronized void addDepartment(String rawName) throws IOException {
        requireAdmin.run();
        String name = normalizeRequired(rawName, "Tên phòng ban");
        ensureNotDuplicate("departments", name, null, "Phòng ban");
        insertName("departments", name);
    }

    public synchronized void addPosition(String rawName) throws IOException {
        requireAdmin.run();
        String name = normalizeRequired(rawName, "Tên chức vụ");
        ensureNotDuplicate("positions", name, null, "Chức vụ");
        insertName("positions", name);
    }

    public synchronized void renameDepartment(String oldName, String rawNewName) throws IOException {
        requireAdmin.run();
        String oldTrim = normalizeRequired(oldName, "Phòng ban cũ");
        String newTrim = normalizeRequired(rawNewName, "Tên phòng ban mới");
        if (oldTrim.equals(newTrim)) {
            return;
        }
        ensureNotDuplicate("departments", newTrim, oldTrim, "Phòng ban");
        renameCascading("departments", "department", oldTrim, newTrim);
    }

    public synchronized void renamePosition(String oldName, String rawNewName) throws IOException {
        requireAdmin.run();
        String oldTrim = normalizeRequired(oldName, "Chức vụ cũ");
        String newTrim = normalizeRequired(rawNewName, "Tên chức vụ mới");
        if (oldTrim.equals(newTrim)) {
            return;
        }
        ensureNotDuplicate("positions", newTrim, oldTrim, "Chức vụ");
        renameCascading("positions", "position", oldTrim, newTrim);
    }

    public synchronized void deleteDepartment(String name) throws IOException {
        requireAdmin.run();
        String trim = normalizeRequired(name, "Phòng ban");
        ensureNotInUse("department", trim, "Phòng ban");
        deleteName("departments", trim);
    }

    public synchronized void deletePosition(String name) throws IOException {
        requireAdmin.run();
        String trim = normalizeRequired(name, "Chức vụ");
        ensureNotInUse("position", trim, "Chức vụ");
        deleteName("positions", trim);
    }

    public synchronized int countEmployeesByDepartment(String department) {
        return countColumn("employees", "department", department);
    }

    public synchronized int countEmployeesByPosition(String position) {
        return countColumn("employees", "position", position);
    }

    private List<String> listNames(String table) {
        List<String> list = new ArrayList<>();
        String sql = "SELECT name FROM " + table + " ORDER BY name COLLATE NOCASE ASC";
        try (Connection conn = db.openConnection();
                PreparedStatement ps = conn.prepareStatement(sql);
                ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                list.add(rs.getString("name"));
            }
        } catch (SQLException ex) {
            throw new IllegalStateException("Lỗi đọc bảng " + table + ": " + ex.getMessage(), ex);
        }
        return list;
    }

    private void ensureNotDuplicate(String table, String candidate, String ignoreExisting, String label) {
        for (String existing : listNames(table)) {
            if (ignoreExisting != null && existing.equals(ignoreExisting)) {
                continue;
            }
            if (existing.equalsIgnoreCase(candidate)) {
                throw new IllegalArgumentException(label + " '" + existing + "' đã tồn tại.");
            }
        }
    }

    private void insertName(String table, String name) throws IOException {
        String sql = "INSERT INTO " + table + "(name) VALUES (?)";
        try (Connection conn = db.openConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, name);
            ps.executeUpdate();
        } catch (SQLException ex) {
            throw new IOException("Lỗi thêm vào " + table + ": " + ex.getMessage(), ex);
        }
    }

    private void renameCascading(String table, String column, String oldName, String newName) throws IOException {
        try (Connection conn = db.openConnection()) {
            conn.setAutoCommit(false);
            try {
                try (PreparedStatement ps = conn.prepareStatement("UPDATE " + table + " SET name = ? WHERE name = ?")) {
                    ps.setString(1, newName);
                    ps.setString(2, oldName);
                    if (ps.executeUpdate() == 0) {
                        throw new IllegalArgumentException("Không tìm thấy mục cần đổi tên: " + oldName);
                    }
                }
                try (PreparedStatement ps = conn.prepareStatement("UPDATE employees SET " + column + " = ? WHERE " + column + " = ?")) {
                    ps.setString(1, newName);
                    ps.setString(2, oldName);
                    ps.executeUpdate();
                }
                try (PreparedStatement ps = conn.prepareStatement("UPDATE access_rules SET " + column + " = ? WHERE " + column + " = ?")) {
                    ps.setString(1, newName);
                    ps.setString(2, oldName);
                    ps.executeUpdate();
                }
                conn.commit();
            } catch (Exception ex) {
                conn.rollback();
                if (ex instanceof RuntimeException re) {
                    throw re;
                }
                throw ex;
            }
        } catch (SQLException ex) {
            throw new IOException("Lỗi đổi tên trong " + table + ": " + ex.getMessage(), ex);
        }
    }

    private void ensureNotInUse(String column, String value, String label) {
        int empCount = countColumn("employees", column, value);
        int ruleCount = countColumn("access_rules", column, value);
        if (empCount > 0 || ruleCount > 0) {
            throw new IllegalStateException(
                    label + " '" + value + "' đang được sử dụng bởi "
                            + empCount + " nhân viên và " + ruleCount
                            + " quy tắc truy cập. Hãy đổi tên hoặc cập nhật lại trước khi xóa.");
        }
    }

    private int countColumn(String table, String column, String value) {
        String sql = "SELECT COUNT(*) FROM " + table + " WHERE LOWER(TRIM(" + column + ")) = LOWER(TRIM(?))";
        try (Connection conn = db.openConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, value);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getInt(1) : 0;
            }
        } catch (SQLException ex) {
            throw new IllegalStateException("Lỗi đếm tham chiếu trong " + table + ": " + ex.getMessage(), ex);
        }
    }

    private void deleteName(String table, String name) throws IOException {
        String sql = "DELETE FROM " + table + " WHERE name = ?";
        try (Connection conn = db.openConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, name);
            ps.executeUpdate();
        } catch (SQLException ex) {
            throw new IOException("Lỗi xóa khỏi " + table + ": " + ex.getMessage(), ex);
        }
    }

    private static String normalizeRequired(String raw, String fieldLabel) {
        String trimmed = raw == null ? "" : raw.trim();
        if (trimmed.isEmpty()) {
            throw new IllegalArgumentException(fieldLabel + " không được để trống.");
        }
        return trimmed;
    }
}
