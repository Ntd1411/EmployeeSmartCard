package com.nhom11.smartcard.host.db;

import com.nhom11.smartcard.host.model.AccessRule;
import com.nhom11.smartcard.host.model.Area;
import com.nhom11.smartcard.host.model.TemporaryGrant;
import com.nhom11.smartcard.host.provider.EmployeeProvider;
import com.nhom11.smartcard.host.provider.InMemoryAccessPolicyProvider;
import com.nhom11.smartcard.host.provider.ManageableAccessPolicyProvider;
import java.io.IOException;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * SQLite-backed implementation of {@link ManageableAccessPolicyProvider} for US01 and US02.
 */
public final class SqliteAccessPolicyProvider implements ManageableAccessPolicyProvider {

    private final SqliteDatabase db;
    private final EmployeeProvider employees;
    private final Runnable requireAdmin;

    public SqliteAccessPolicyProvider(
            SqliteDatabase db,
            EmployeeProvider employees,
            InMemoryAccessPolicyProvider seed,
            Runnable requireAdmin) throws IOException {
        this.db = Objects.requireNonNull(db, "db");
        this.employees = Objects.requireNonNull(employees, "employees");
        this.requireAdmin = Objects.requireNonNull(requireAdmin, "requireAdmin");
        if (seed != null) {
            seedIfEmpty(seed);
        }
    }

    private void seedIfEmpty(InMemoryAccessPolicyProvider seed) throws IOException {
        if (!findAllAreas().isEmpty()) {
            return;
        }
        try (Connection conn = db.openConnection()) {
            conn.setAutoCommit(false);
            try {
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO areas(area_id, area_code, area_name, security_level) VALUES (?, ?, ?, ?)")) {
                    for (Area area : seed.findAllAreas()) {
                        ps.setString(1, area.getAreaId());
                        ps.setInt(2, area.getAreaCode());
                        ps.setString(3, area.getAreaName());
                        ps.setInt(4, area.getSecurityLevel());
                        ps.executeUpdate();
                    }
                }
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO access_rules(rule_id, area_id, department, position, match_mode, enabled) "
                                + "VALUES (?, ?, ?, ?, ?, ?)")) {
                    for (Area area : seed.findAllAreas()) {
                        for (AccessRule r : seed.findPermanentRules(area.getAreaId())) {
                            ps.setString(1, r.getRuleId());
                            ps.setString(2, r.getAreaId());
                            ps.setString(3, r.getDepartment());
                            ps.setString(4, r.getPosition());
                            ps.setString(5, r.getMatchMode().name());
                            ps.setInt(6, r.isEnabled() ? 1 : 0);
                            ps.executeUpdate();
                        }
                    }
                }
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO temporary_grants(grant_id, employee_id, area_id, start_time, end_time, revoked, reason, effect) "
                                + "VALUES (?, ?, ?, ?, ?, ?, ?, ?)")) {
                    for (Area area : seed.findAllAreas()) {
                        for (var emp : employees.findAll()) {
                            for (TemporaryGrant g : seed.findTemporaryGrants(emp.getEmployeeId(), area.getAreaId())) {
                                ps.setString(1, g.getGrantId());
                                ps.setString(2, g.getEmployeeId());
                                ps.setString(3, g.getAreaId());
                                ps.setString(4, g.getStartTime().toString());
                                ps.setString(5, g.getEndTime().toString());
                                ps.setInt(6, g.isRevoked() ? 1 : 0);
                                ps.setString(7, g.getReason());
                                ps.setString(8, g.getEffect().name());
                                ps.executeUpdate();
                            }
                        }
                    }
                }
                conn.commit();
            } catch (SQLException ex) {
                conn.rollback();
                throw ex;
            }
        } catch (SQLException ex) {
            throw new IOException("Không thể nạp dữ liệu mẫu quyền truy cập vào SQLite: " + ex.getMessage(), ex);
        }
    }

    @Override
    public synchronized Optional<Area> findAreaById(String areaId) {
        if (areaId == null) {
            return Optional.empty();
        }
        String sql = "SELECT area_id, area_code, area_name, security_level FROM areas WHERE area_id = ?";
        try (Connection conn = db.openConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, areaId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return Optional.of(new Area(
                            rs.getString("area_id"),
                            rs.getInt("area_code"),
                            rs.getString("area_name"),
                            rs.getInt("security_level")));
                }
                return Optional.empty();
            }
        } catch (SQLException ex) {
            throw new IllegalStateException("Lỗi đọc khu vực từ SQLite: " + ex.getMessage(), ex);
        }
    }

    @Override
    public synchronized List<Area> findAllAreas() {
        String sql = "SELECT area_id, area_code, area_name, security_level FROM areas ORDER BY area_code ASC";
        List<Area> result = new ArrayList<>();
        try (Connection conn = db.openConnection(); PreparedStatement ps = conn.prepareStatement(sql);
                ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                result.add(new Area(
                        rs.getString("area_id"),
                        rs.getInt("area_code"),
                        rs.getString("area_name"),
                        rs.getInt("security_level")));
            }
        } catch (SQLException ex) {
            throw new IllegalStateException("Lỗi đọc danh sách khu vực từ SQLite: " + ex.getMessage(), ex);
        }
        return result;
    }

    @Override
    public synchronized List<AccessRule> findPermanentRules(String areaId) {
        if (areaId == null) {
            return List.of();
        }
        String sql = "SELECT rule_id, area_id, department, position, match_mode, enabled "
                + "FROM access_rules WHERE area_id = ? ORDER BY rule_id ASC";
        List<AccessRule> result = new ArrayList<>();
        try (Connection conn = db.openConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, areaId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    result.add(mapRule(rs));
                }
            }
        } catch (SQLException ex) {
            throw new IllegalStateException("Lỗi đọc quy tắc quyền từ SQLite: " + ex.getMessage(), ex);
        }
        return result;
    }

    @Override
    public synchronized List<TemporaryGrant> findTemporaryGrants(String employeeId, String areaId) {
        if (employeeId == null || areaId == null) {
            return List.of();
        }
        String sql = "SELECT grant_id, employee_id, area_id, start_time, end_time, revoked, reason, effect "
                + "FROM temporary_grants WHERE employee_id = ? AND area_id = ? ORDER BY grant_id ASC";
        List<TemporaryGrant> result = new ArrayList<>();
        try (Connection conn = db.openConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, employeeId);
            ps.setString(2, areaId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    result.add(mapGrant(rs));
                }
            }
        } catch (SQLException ex) {
            throw new IllegalStateException("Lỗi đọc quyền tạm từ SQLite: " + ex.getMessage(), ex);
        }
        return result;
    }

    @Override
    public synchronized List<AccessRule> listRules() {
        String sql = "SELECT rule_id, area_id, department, position, match_mode, enabled "
                + "FROM access_rules ORDER BY rule_id ASC";
        List<AccessRule> result = new ArrayList<>();
        try (Connection conn = db.openConnection(); PreparedStatement ps = conn.prepareStatement(sql);
                ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                result.add(mapRule(rs));
            }
        } catch (SQLException ex) {
            throw new IllegalStateException("Lỗi liệt kê quy tắc quyền từ SQLite: " + ex.getMessage(), ex);
        }
        return result;
    }

    @Override
    public synchronized List<TemporaryGrant> listGrants() {
        String sql = "SELECT grant_id, employee_id, area_id, start_time, end_time, revoked, reason, effect "
                + "FROM temporary_grants ORDER BY grant_id ASC";
        List<TemporaryGrant> result = new ArrayList<>();
        try (Connection conn = db.openConnection(); PreparedStatement ps = conn.prepareStatement(sql);
                ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                result.add(mapGrant(rs));
            }
        } catch (SQLException ex) {
            throw new IllegalStateException("Lỗi liệt kê quyền tạm từ SQLite: " + ex.getMessage(), ex);
        }
        return result;
    }

    @Override
    public synchronized void saveRule(AccessRule rule) throws IOException {
        requireAdmin.run();
        Objects.requireNonNull(rule, "rule");
        if (rule.getRuleId().isBlank() || findAreaById(rule.getAreaId()).isEmpty()
                || (rule.getDepartment() == null && rule.getPosition() == null)) {
            throw new IllegalArgumentException("Quy tắc không hợp lệ: " + rule.getRuleId());
        }
        String sql = "INSERT INTO access_rules(rule_id, area_id, department, position, match_mode, enabled) "
                + "VALUES (?, ?, ?, ?, ?, ?) "
                + "ON CONFLICT(rule_id) DO UPDATE SET "
                + "area_id=excluded.area_id, department=excluded.department, position=excluded.position, "
                + "match_mode=excluded.match_mode, enabled=excluded.enabled";
        try (Connection conn = db.openConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, rule.getRuleId());
            ps.setString(2, rule.getAreaId());
            ps.setString(3, rule.getDepartment());
            ps.setString(4, rule.getPosition());
            ps.setString(5, rule.getMatchMode().name());
            ps.setInt(6, rule.isEnabled() ? 1 : 0);
            ps.executeUpdate();
        } catch (SQLException ex) {
            throw new IOException("Lỗi lưu quy tắc vào SQLite: " + ex.getMessage(), ex);
        }
    }

    @Override
    public synchronized void saveGrant(TemporaryGrant grant) throws IOException {
        requireAdmin.run();
        Objects.requireNonNull(grant, "grant");
        if (grant.getGrantId().isBlank() || findAreaById(grant.getAreaId()).isEmpty()
                || !employees.exists(grant.getEmployeeId())) {
            throw new IllegalArgumentException("Quyền tạm không hợp lệ: " + grant.getGrantId());
        }
        for (TemporaryGrant old : listGrants()) {
            if (old.getGrantId().equals(grant.getGrantId()) && old.isRevoked() && !grant.isRevoked()) {
                throw new IllegalArgumentException("Quyền đã thu hồi không thể kích hoạt lại; hãy cấp quyền mới.");
            }
        }
        String sql = "INSERT INTO temporary_grants(grant_id, employee_id, area_id, start_time, end_time, revoked, reason, effect) "
                + "VALUES (?, ?, ?, ?, ?, ?, ?, ?) "
                + "ON CONFLICT(grant_id) DO UPDATE SET "
                + "employee_id=excluded.employee_id, area_id=excluded.area_id, "
                + "start_time=excluded.start_time, end_time=excluded.end_time, "
                + "revoked=excluded.revoked, reason=excluded.reason, effect=excluded.effect";
        try (Connection conn = db.openConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, grant.getGrantId());
            ps.setString(2, grant.getEmployeeId());
            ps.setString(3, grant.getAreaId());
            ps.setString(4, grant.getStartTime().toString());
            ps.setString(5, grant.getEndTime().toString());
            ps.setInt(6, grant.isRevoked() ? 1 : 0);
            ps.setString(7, grant.getReason());
            ps.setString(8, grant.getEffect().name());
            ps.executeUpdate();
        } catch (SQLException ex) {
            throw new IOException("Lỗi lưu quyền tạm vào SQLite: " + ex.getMessage(), ex);
        }
    }

    private static AccessRule mapRule(ResultSet rs) throws SQLException {
        return new AccessRule(
                rs.getString("rule_id"),
                rs.getString("area_id"),
                rs.getString("department"),
                rs.getString("position"),
                AccessRule.MatchMode.valueOf(rs.getString("match_mode")),
                rs.getInt("enabled") != 0);
    }

    private static TemporaryGrant mapGrant(ResultSet rs) throws SQLException {
        return new TemporaryGrant(
                rs.getString("grant_id"),
                rs.getString("employee_id"),
                rs.getString("area_id"),
                LocalDateTime.parse(rs.getString("start_time")),
                LocalDateTime.parse(rs.getString("end_time")),
                rs.getInt("revoked") != 0,
                rs.getString("reason"),
                parseEffect(rs.getString("effect")));
    }

    private static TemporaryGrant.Effect parseEffect(String raw) {
        if (raw == null || raw.isBlank()) {
            return TemporaryGrant.Effect.ALLOW;
        }
        try {
            return TemporaryGrant.Effect.valueOf(raw.trim());
        } catch (IllegalArgumentException ex) {
            return TemporaryGrant.Effect.ALLOW;
        }
    }
}
