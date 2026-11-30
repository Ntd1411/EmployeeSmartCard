package com.nhom11.smartcard.host.db;

import com.nhom11.smartcard.host.model.Employee;
import com.nhom11.smartcard.host.provider.EmployeeProvider;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * SQLite-backed EmployeeProvider with CRUD and search helpers ready for US05.
 */
public final class SqliteEmployeeProvider implements EmployeeProvider {

    private final SqliteDatabase db;

    public SqliteEmployeeProvider(SqliteDatabase db) {
        this.db = Objects.requireNonNull(db, "db");
    }

    public synchronized void save(Employee employee) {
        Objects.requireNonNull(employee, "employee");
        String sql = "INSERT INTO employees(employee_id, full_name, department, position, active) "
                + "VALUES (?, ?, ?, ?, ?) "
                + "ON CONFLICT(employee_id) DO UPDATE SET "
                + "full_name=excluded.full_name, department=excluded.department, "
                + "position=excluded.position, active=excluded.active";
        try (Connection conn = db.openConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, employee.getEmployeeId());
            ps.setString(2, employee.getFullName());
            ps.setString(3, employee.getDepartment());
            ps.setString(4, employee.getPosition());
            ps.setInt(5, employee.isActive() ? 1 : 0);
            ps.executeUpdate();
        } catch (SQLException ex) {
            throw new IllegalStateException("Lỗi lưu nhân viên vào SQLite: " + ex.getMessage(), ex);
        }
    }

    public synchronized boolean delete(String employeeId) {
        if (employeeId == null || employeeId.isBlank()) {
            return false;
        }
        String sql = "DELETE FROM employees WHERE employee_id = ?";
        try (Connection conn = db.openConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, employeeId.trim());
            return ps.executeUpdate() > 0;
        } catch (SQLException ex) {
            throw new IllegalStateException("Không thể xóa nhân viên (có thể đang được thẻ/bản ghi tham chiếu): "
                    + ex.getMessage(), ex);
        }
    }

    public synchronized List<Employee> search(String keyword) {
        if (keyword == null || keyword.isBlank()) {
            return findAll();
        }
        String like = "%" + keyword.trim().toLowerCase() + "%";
        String sql = "SELECT employee_id, full_name, department, position, active FROM employees "
                + "WHERE LOWER(employee_id) LIKE ? OR LOWER(full_name) LIKE ? "
                + "OR LOWER(department) LIKE ? OR LOWER(position) LIKE ? "
                + "ORDER BY employee_id ASC";
        List<Employee> result = new ArrayList<>();
        try (Connection conn = db.openConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, like);
            ps.setString(2, like);
            ps.setString(3, like);
            ps.setString(4, like);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    result.add(mapRow(rs));
                }
            }
        } catch (SQLException ex) {
            throw new IllegalStateException("Lỗi tìm kiếm nhân viên trong SQLite: " + ex.getMessage(), ex);
        }
        return result;
    }

    @Override
    public synchronized Optional<Employee> findById(String employeeId) {
        if (employeeId == null || employeeId.isBlank()) {
            return Optional.empty();
        }
        String sql = "SELECT employee_id, full_name, department, position, active FROM employees WHERE employee_id = ?";
        try (Connection conn = db.openConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, employeeId.trim());
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(mapRow(rs)) : Optional.empty();
            }
        } catch (SQLException ex) {
            throw new IllegalStateException("Lỗi đọc nhân viên từ SQLite: " + ex.getMessage(), ex);
        }
    }

    @Override
    public synchronized List<Employee> findAll() {
        String sql = "SELECT employee_id, full_name, department, position, active FROM employees ORDER BY employee_id ASC";
        List<Employee> result = new ArrayList<>();
        try (Connection conn = db.openConnection(); PreparedStatement ps = conn.prepareStatement(sql);
                ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                result.add(mapRow(rs));
            }
        } catch (SQLException ex) {
            throw new IllegalStateException("Lỗi đọc danh sách nhân viên từ SQLite: " + ex.getMessage(), ex);
        }
        return result;
    }

    @Override
    public synchronized boolean exists(String employeeId) {
        return findById(employeeId).isPresent();
    }

    private static Employee mapRow(ResultSet rs) throws SQLException {
        return new Employee(
                rs.getString("employee_id"),
                rs.getString("full_name"),
                rs.getString("department"),
                rs.getString("position"),
                rs.getInt("active") != 0);
    }
}
