package com.nhom11.smartcard.host.service;

import com.nhom11.smartcard.host.db.SqliteEmployeeProvider;
import com.nhom11.smartcard.host.model.Employee;
import com.nhom11.smartcard.host.model.VirtualCard;
import com.nhom11.smartcard.host.provider.VirtualCardProvider;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Service implementing US05: employee profile CRUD, search, and safe lifecycle transitions.
 */
public final class EmployeeManagementService {

    private static final Pattern EMPLOYEE_ID_PATTERN = Pattern.compile("^[A-Za-z0-9][A-Za-z0-9_-]{1,23}$");
    private static final int MAX_TEXT_LENGTH = 100;

    private final SqliteEmployeeProvider employeeProvider;
    private final VirtualCardProvider cardProvider;
    private final Runnable requireAdmin;

    public EmployeeManagementService(
            SqliteEmployeeProvider employeeProvider,
            VirtualCardProvider cardProvider,
            Runnable requireAdmin) {
        this.employeeProvider = Objects.requireNonNull(employeeProvider, "employeeProvider");
        this.cardProvider = Objects.requireNonNull(cardProvider, "cardProvider");
        this.requireAdmin = Objects.requireNonNull(requireAdmin, "requireAdmin");
    }

    /** Returns all employees ordered by employee ID. */
    public List<Employee> listAll() {
        return employeeProvider.findAll();
    }

    /** Searches employees by keyword across ID, name, department, and position, optionally filtered by active flag. */
    public List<Employee> search(String keyword, Boolean activeFilter) {
        List<Employee> matched = employeeProvider.search(keyword);
        if (activeFilter == null) {
            return matched;
        }
        List<Employee> filtered = new ArrayList<>();
        for (Employee emp : matched) {
            if (emp.isActive() == activeFilter.booleanValue()) {
                filtered.add(emp);
            }
        }
        return filtered;
    }

    /** Looks up an employee by ID. */
    public Optional<Employee> findById(String employeeId) {
        return employeeProvider.findById(employeeId);
    }

    /** Creates a new employee profile (ADMIN only). */
    public synchronized Employee create(
            String employeeId,
            String fullName,
            String department,
            String position,
            boolean active) {
        requireAdmin.run();
        String id = validateEmployeeId(employeeId);
        for (Employee existing : employeeProvider.findAll()) {
            if (existing.getEmployeeId().equalsIgnoreCase(id)) {
                throw new IllegalArgumentException("Mã nhân viên đã tồn tại: " + existing.getEmployeeId());
            }
        }
        Employee employee = new Employee(
                id,
                validateText(fullName, "Họ tên"),
                validateText(department, "Phòng ban"),
                validateText(position, "Chức vụ"),
                active);
        employeeProvider.save(employee);
        return employee;
    }

    /** Updates an existing employee profile (ADMIN only). */
    public synchronized Employee update(
            String employeeId,
            String fullName,
            String department,
            String position,
            boolean active) {
        requireAdmin.run();
        String id = validateEmployeeId(employeeId);
        if (!employeeProvider.exists(id)) {
            throw new IllegalArgumentException("Không tìm thấy nhân viên: " + id);
        }
        Employee updated = new Employee(
                id,
                validateText(fullName, "Họ tên"),
                validateText(department, "Phòng ban"),
                validateText(position, "Chức vụ"),
                active);
        employeeProvider.save(updated);
        return updated;
    }

    /** Toggles whether an employee is active (ADMIN only). */
    public synchronized Employee setActive(String employeeId, boolean active) {
        requireAdmin.run();
        String id = validateEmployeeId(employeeId);
        Employee current = employeeProvider.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy nhân viên: " + id));
        Employee updated = new Employee(
                current.getEmployeeId(),
                current.getFullName(),
                current.getDepartment(),
                current.getPosition(),
                active);
        employeeProvider.save(updated);
        return updated;
    }

    /**
     * Deletes an employee that has no linked cards or historical references (ADMIN only).
     * Employees with existing cards, accounts, grants, or attendance records must be deactivated instead.
     */
    public synchronized boolean delete(String employeeId) {
        requireAdmin.run();
        String id = validateEmployeeId(employeeId);
        if (!employeeProvider.exists(id)) {
            throw new IllegalArgumentException("Không tìm thấy nhân viên: " + id);
        }
        if (hasAnyCard(id)) {
            throw new IllegalStateException(
                    "Không thể xóa nhân viên " + id
                            + " vì đang có thẻ gắn kết. Hãy chuyển trạng thái sang 'Ngừng làm việc'.");
        }
        try {
            return employeeProvider.delete(id);
        } catch (IllegalStateException ex) {
            throw new IllegalStateException(
                    "Không thể xóa nhân viên " + id
                            + " vì đã phát sinh dữ liệu liên quan (tài khoản, chấm công hoặc quyền tạm). "
                            + "Hãy chuyển trạng thái sang 'Ngừng làm việc'.",
                    ex);
        }
    }

    /** Returns true if any virtual card (active, locked, or revoked) references this employee. */
    public boolean hasAnyCard(String employeeId) {
        if (employeeId == null || employeeId.isBlank()) {
            return false;
        }
        String target = employeeId.trim();
        for (VirtualCard card : cardProvider.findAll()) {
            if (target.equals(card.getEmployeeId())) {
                return true;
            }
        }
        return false;
    }

    private static String validateEmployeeId(String raw) {
        String trimmed = raw == null ? "" : raw.trim();
        if (!EMPLOYEE_ID_PATTERN.matcher(trimmed).matches()) {
            throw new IllegalArgumentException(
                    "Mã nhân viên phải dài 2-24 ký tự gồm chữ, số, '-' hoặc '_' (ví dụ: EMP005).");
        }
        return trimmed;
    }

    private static String validateText(String raw, String fieldLabel) {
        String trimmed = raw == null ? "" : raw.trim();
        if (trimmed.isEmpty()) {
            throw new IllegalArgumentException(fieldLabel + " không được để trống.");
        }
        if (trimmed.length() > MAX_TEXT_LENGTH) {
            throw new IllegalArgumentException(fieldLabel + " tối đa " + MAX_TEXT_LENGTH + " ký tự.");
        }
        for (int i = 0; i < trimmed.length(); i++) {
            char c = trimmed.charAt(i);
            if (c == '\t' || c == '\r' || c == '\n') {
                throw new IllegalArgumentException(fieldLabel + " không được chứa ký tự xuống dòng hoặc tab.");
            }
        }
        return trimmed;
    }
}
