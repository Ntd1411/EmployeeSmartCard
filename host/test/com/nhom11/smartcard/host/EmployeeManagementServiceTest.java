package com.nhom11.smartcard.host;

import com.nhom11.smartcard.host.db.SqliteAttendanceRepository;
import com.nhom11.smartcard.host.db.SqliteDatabase;
import com.nhom11.smartcard.host.db.SqliteEmployeeProvider;
import com.nhom11.smartcard.host.db.SqliteVirtualCardProvider;
import com.nhom11.smartcard.host.model.AttendanceEventType;
import com.nhom11.smartcard.host.model.AttendanceRecord;
import com.nhom11.smartcard.host.model.CardStatus;
import com.nhom11.smartcard.host.model.Employee;
import com.nhom11.smartcard.host.model.VirtualCard;
import com.nhom11.smartcard.host.service.AccountService;
import com.nhom11.smartcard.host.service.CardPhotoService;
import com.nhom11.smartcard.host.service.EmployeeManagementService;
import com.nhom11.smartcard.host.ui.EmployeeManagementPanel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;
import javax.swing.SwingUtilities;

/** Tests for US05: employee CRUD, search, RBAC enforcement, FK delete protection, and UI smoke check. */
public final class EmployeeManagementServiceTest {

    private static int checks;

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
        checks++;
    }

    public static void main(String[] args) throws Exception {
        Path dir = Files.createTempDirectory("us05-employee-test");
        SqliteDatabase db = new SqliteDatabase(dir.resolve("smartcard.db"));
        SqliteEmployeeProvider employeeProvider = new SqliteEmployeeProvider(db);
        SqliteVirtualCardProvider cardProvider = new SqliteVirtualCardProvider(db);
        SqliteAttendanceRepository attendanceRepo = new SqliteAttendanceRepository(db);

        AccountService accounts = new AccountService(db);
        accounts.setup("admin", "admin-pass-1".toCharArray());
        accounts.login("admin", "admin-pass-1".toCharArray());

        EmployeeManagementService service = new EmployeeManagementService(
                employeeProvider, cardProvider, accounts::requireAdmin);

        Employee emp1 = service.create("EMP001", "Tran Minh Khoa", "Ky thuat", "Lap trinh vien", true);
        Employee emp2 = service.create("EMP002", "Le Thu Trang", "Ke toan", "Ke toan vien", true);
        Employee emp3 = service.create("EMP003", "Pham Gia Huy", "Nhan su", "Chuyen vien", true);
        check("EMP001".equals(emp1.getEmployeeId()) && service.listAll().size() == 3, "3 employees created");

        try {
            service.create("emp001", "Trung ma", "Ky thuat", "Tester", true);
            throw new AssertionError("duplicate ID allowed");
        } catch (IllegalArgumentException expected) {
            check(true, "case-insensitive duplicate employeeId rejected");
        }

        try {
            service.create("BAD ID!", "Ten hop le", "Ky thuat", "Tester", true);
            throw new AssertionError("invalid ID allowed");
        } catch (IllegalArgumentException expected) {
            check(true, "invalid employeeId format rejected");
        }

        try {
            service.create("EMP004", "   ", "Ky thuat", "Tester", true);
            throw new AssertionError("blank name allowed");
        } catch (IllegalArgumentException expected) {
            check(true, "blank fullName rejected");
        }

        Employee updated1 = service.update("EMP001", "Tran Minh Khoa", "Ky thuat", "Truong nhom", true);
        check("Truong nhom".equals(updated1.getPosition()), "employee updated");
        check("Truong nhom".equals(new SqliteEmployeeProvider(db).findById("EMP001").orElseThrow().getPosition()),
                "employee update persisted in SQLite");

        try {
            service.update("EMP999", "Khong ton tai", "Ky thuat", "Tester", true);
            throw new AssertionError("non-existent update allowed");
        } catch (IllegalArgumentException expected) {
            check(true, "updating unknown employee rejected");
        }

        service.setActive("EMP002", false);
        check(!service.findById("EMP002").orElseThrow().isActive(), "employee deactivated");
        check(service.search("Ke toan", Boolean.TRUE).isEmpty(), "active filter excludes inactive employee");
        check(service.search("Ke toan", Boolean.FALSE).size() == 1, "inactive filter finds deactivated employee");
        check(service.search("Truong nhom", null).size() == 1, "search by position works");

        cardProvider.save(new VirtualCard("CARD-001", "EMP001", CardStatus.ACTIVE, false, false, LocalDateTime.now()));
        try {
            service.delete("EMP001");
            throw new AssertionError("deleted employee with linked card");
        } catch (IllegalStateException expected) {
            check(service.findById("EMP001").isPresent(), "delete blocked when employee has linked card");
        }

        attendanceRepo.save(new AttendanceRecord(
                "ATT-1", "EMP002", "CARD-002", AttendanceEventType.CHECK_IN, LocalDateTime.now(), "TEST", ""));
        try {
            service.delete("EMP002");
            throw new AssertionError("deleted employee with attendance history");
        } catch (IllegalStateException expected) {
            check(service.findById("EMP002").isPresent(), "delete blocked when employee has attendance records");
        }

        check(service.delete("EMP003") && service.findById("EMP003").isEmpty(),
                "unreferenced employee deleted cleanly");

        // RBAC guard check for USER role
        accounts.create("staff", "staff-pass-1".toCharArray(), AccountService.Role.USER, "EMP001");
        accounts.logout();
        check(accounts.login("staff", "staff-pass-1".toCharArray()) && !accounts.isAdmin(), "USER logged in");
        try {
            service.create("EMP010", "User Tao", "Ky thuat", "NV", true);
            throw new AssertionError("USER created employee");
        } catch (SecurityException expected) {
            check(true, "USER blocked from creating employee");
        }
        try {
            service.update("EMP001", "Sua chui", "Ky thuat", "NV", true);
            throw new AssertionError("USER updated employee");
        } catch (SecurityException expected) {
            check(true, "USER blocked from updating employee");
        }
        try {
            service.delete("EMP001");
            throw new AssertionError("USER deleted employee");
        } catch (SecurityException expected) {
            check(true, "USER blocked from deleting employee");
        }

        accounts.logout();
        accounts.login("admin", "admin-pass-1".toCharArray());
        CardPhotoService photoService = new CardPhotoService(cardProvider, accounts::requireAdmin, null);
        List<Employee> beforeUi = service.listAll();
        check(beforeUi.size() == 2 && emp2.getEmployeeId().equals("EMP002") && emp3.getEmployeeId().equals("EMP003"),
                "expected employee count before UI check");

        SwingUtilities.invokeAndWait(() -> {
            EmployeeManagementPanel panel = new EmployeeManagementPanel(
                    service, cardProvider, photoService, () -> { }, () -> { });
            panel.setScope(true);
            panel.refreshData();
            panel.setScope(false);
        });
        check(true, "EmployeeManagementPanel constructs and refreshes in headless mode");

        System.out.println("EmployeeManagementServiceTest: " + checks + " checks passed.");
    }
}
