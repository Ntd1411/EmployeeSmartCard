package com.nhom11.smartcard.host;

import com.nhom11.smartcard.host.db.SqliteAttendanceRepository;
import com.nhom11.smartcard.host.db.SqliteDatabase;
import com.nhom11.smartcard.host.db.SqliteEmployeeProvider;
import com.nhom11.smartcard.host.model.AttendanceEventType;
import com.nhom11.smartcard.host.model.AttendanceRecord;
import com.nhom11.smartcard.host.model.AttendanceStatistics;
import com.nhom11.smartcard.host.model.Employee;
import com.nhom11.smartcard.host.model.WorkShift;
import com.nhom11.smartcard.host.service.AttendanceReportService;
import com.nhom11.smartcard.host.service.AttendanceReportService.AttendanceReportRow;
import com.nhom11.smartcard.host.service.AttendanceStatisticsService;
import com.nhom11.smartcard.host.service.ShiftPairingService;
import com.nhom11.smartcard.host.ui.AttendanceReportPanel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import javax.swing.SwingUtilities;

/** Tests for US06: attendance history filtering, USER scope, US11/US13 consistency, and UTF-8 BOM CSV export. */
public final class AttendanceReportServiceTest {

    private static int checks;

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
        checks++;
    }

    public static void main(String[] args) throws Exception {
        Path dir = Files.createTempDirectory("us06-report-test");
        SqliteDatabase db = new SqliteDatabase(dir.resolve("smartcard.db"));
        SqliteEmployeeProvider employees = new SqliteEmployeeProvider(db);
        SqliteAttendanceRepository attendanceRepo = new SqliteAttendanceRepository(db);
        ShiftPairingService shiftService = new ShiftPairingService(attendanceRepo);
        AttendanceStatisticsService statsService = new AttendanceStatisticsService(employees, attendanceRepo, shiftService);
        AttendanceReportService reportService = new AttendanceReportService(
                employees, attendanceRepo, shiftService, statsService);

        employees.save(new Employee("EMP001", "Tran Minh Khoa", "Ky thuat", "Lap trinh vien", true));
        employees.save(new Employee("EMP002", "Le Thu Trang", "Ke toan", "Ke toan vien", true));

        LocalDate d1 = LocalDate.of(2026, 11, 20);
        LocalDate d2 = LocalDate.of(2026, 11, 21);

        attendanceRepo.save(new AttendanceRecord(
                "ATT-1", "EMP001", "CARD-001", AttendanceEventType.CHECK_IN,
                d1.atTime(8, 0), "HOST_UI", "Ca sang, \"tang 2\""));
        attendanceRepo.save(new AttendanceRecord(
                "ATT-2", "EMP001", "CARD-001", AttendanceEventType.CHECK_OUT,
                d1.atTime(16, 30), "HOST_UI", "=SUM(A1)"));
        attendanceRepo.save(new AttendanceRecord(
                "ATT-3", "EMP001", "CARD-001", AttendanceEventType.CHECK_IN,
                d2.atTime(8, 15), "HOST_UI", "Thieu luot ra"));
        attendanceRepo.save(new AttendanceRecord(
                "ATT-4", "EMP002", "CARD-002", AttendanceEventType.CHECK_IN,
                d1.atTime(9, 0), "HOST_UI", ""));
        attendanceRepo.save(new AttendanceRecord(
                "ATT-5", "EMP002", "CARD-002", AttendanceEventType.CHECK_OUT,
                d1.atTime(17, 0), "HOST_UI", ""));

        try {
            reportService.queryAttendanceHistory(null, null, null, d2, d1);
            throw new AssertionError("inverted date range allowed");
        } catch (IllegalArgumentException expected) {
            check(true, "inverted date range rejected");
        }

        List<AttendanceReportRow> allRows = reportService.queryAttendanceHistory(null, null, null, d1, d2);
        check(allRows.size() == 5, "all 5 records returned in date range");
        check(reportService.queryAttendanceHistory("EMP001", null, null, d1, d2).size() == 3,
                "filtered by employeeId");
        check(reportService.queryAttendanceHistory(null, "Ke toan", null, d1, d2).size() == 2,
                "filtered by department");
        check(reportService.queryAttendanceHistory(null, null, AttendanceEventType.CHECK_IN, d1, d2).size() == 3,
                "filtered by eventType");
        check(reportService.queryAttendanceHistory(null, null, null, d2.plusDays(1), d2.plusDays(2)).isEmpty(),
                "empty range returns 0 records");

        // Consistency with US11 and US13
        List<WorkShift> shifts = reportService.queryWorkShifts(null, null, d1, d2);
        List<WorkShift> expectedShifts = shiftService.calculateShifts(null, d1, d2);
        check(shifts.size() == expectedShifts.size() && shifts.size() == 3,
                "US06 shifts match US11 shift calculation");

        List<AttendanceStatistics> stats = reportService.queryStatistics(null, null, d1, d2);
        List<AttendanceStatistics> expectedStats = statsService.calculateStatistics(null, null, d1, d2);
        check(stats.size() == expectedStats.size() && stats.size() == 2,
                "US06 stats match US13 statistics count");
        check("8.50".equals(stats.get(0).getTotalHours().toPlainString())
                && "8.00".equals(stats.get(1).getTotalHours().toPlainString()),
                "US06 total hours match US11/US13");

        // USER scoping enforcement
        check("EMP001".equals(reportService.resolveScopedEmployeeId(false, "EMP001", null)),
                "USER scoped to own employeeId");
        try {
            reportService.resolveScopedEmployeeId(false, "EMP001", "EMP002");
            throw new AssertionError("USER queried another employee");
        } catch (SecurityException expected) {
            check(true, "USER blocked from querying another employee");
        }
        try {
            reportService.resolveScopedEmployeeId(false, null, null);
            throw new AssertionError("unlinked USER allowed");
        } catch (SecurityException expected) {
            check(true, "unlinked USER rejected");
        }

        // CSV exports (UTF-8 BOM, RFC 4180 escaping, formula neutralization)
        Path historyCsv = reportService.exportAttendanceHistoryCsv(dir.resolve("history.csv"), allRows);
        String historyText = Files.readString(historyCsv, StandardCharsets.UTF_8);
        check(historyText.startsWith("\uFEFF"), "history CSV starts with UTF-8 BOM");
        check(historyText.contains("\"Ca sang, \"\"tang 2\"\"\""), "CSV escapes comma and quotes");
        check(historyText.contains("'=SUM(A1)"), "CSV neutralizes leading formula character");
        check(historyText.split("\\r\\n").length == 6, "history CSV has 1 header + 5 rows");

        Path shiftCsv = reportService.exportWorkShiftsCsv(dir.resolve("shifts.csv"), shifts);
        String shiftText = Files.readString(shiftCsv, StandardCharsets.UTF_8);
        check(shiftText.startsWith("\uFEFF") && shiftText.contains("8.50") && shiftText.contains("MISSING_CHECK_OUT"),
                "shift CSV exports worked hours and incomplete status");

        Path statsCsv = reportService.exportStatisticsCsv(dir.resolve("stats.csv"), stats);
        String statsText = Files.readString(statsCsv, StandardCharsets.UTF_8);
        check(statsText.startsWith("\uFEFF") && statsText.contains("Tran Minh Khoa") && statsText.contains("8.00"),
                "stats CSV exports summary rows");

        SwingUtilities.invokeAndWait(() -> {
            AttendanceReportPanel panel = new AttendanceReportPanel(employees, reportService);
            panel.setScope(true, null);
            panel.setScope(false, "EMP001");
            panel.refreshData();
        });
        check(true, "AttendanceReportPanel constructs and switches scope in headless mode");

        System.out.println("AttendanceReportServiceTest: " + checks + " checks passed.");
    }
}
