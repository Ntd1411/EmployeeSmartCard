package com.nhom11.smartcard.host.service;

import com.nhom11.smartcard.host.model.AttendanceEventType;
import com.nhom11.smartcard.host.model.AttendanceRecord;
import com.nhom11.smartcard.host.model.AttendanceStatistics;
import com.nhom11.smartcard.host.model.Employee;
import com.nhom11.smartcard.host.model.ShiftStatus;
import com.nhom11.smartcard.host.model.WorkShift;
import com.nhom11.smartcard.host.provider.EmployeeProvider;
import com.nhom11.smartcard.host.repository.AttendanceRepository;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * Service implementing US06: filtering attendance history, querying paired shifts/statistics,
 * and exporting UTF-8 BOM CSV reports aligned with US10, US11, and US13.
 */
public final class AttendanceReportService {

    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd");
    private static final DateTimeFormatter DATE_TIME_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final String UTF8_BOM = "\uFEFF";

    private final EmployeeProvider employeeProvider;
    private final AttendanceRepository attendanceRepository;
    private final ShiftPairingService shiftPairingService;
    private final AttendanceStatisticsService statisticsService;

    public AttendanceReportService(
            EmployeeProvider employeeProvider,
            AttendanceRepository attendanceRepository,
            ShiftPairingService shiftPairingService,
            AttendanceStatisticsService statisticsService) {
        this.employeeProvider = Objects.requireNonNull(employeeProvider, "employeeProvider");
        this.attendanceRepository = Objects.requireNonNull(attendanceRepository, "attendanceRepository");
        this.shiftPairingService = Objects.requireNonNull(shiftPairingService, "shiftPairingService");
        this.statisticsService = Objects.requireNonNull(statisticsService, "statisticsService");
    }

    /** Enforces USER self-only scoping when querying or exporting attendance reports. */
    public String resolveScopedEmployeeId(
            boolean adminScope,
            String restrictedEmployeeId,
            String requestedEmployeeId) {
        if (adminScope) {
            return (requestedEmployeeId == null || requestedEmployeeId.isBlank())
                    ? null
                    : requestedEmployeeId.trim();
        }
        if (restrictedEmployeeId == null || restrictedEmployeeId.isBlank()) {
            throw new SecurityException("Tài khoản chưa gắn mã nhân viên — liên hệ quản trị viên.");
        }
        String ownId = restrictedEmployeeId.trim();
        if (requestedEmployeeId != null && !requestedEmployeeId.isBlank()
                && !ownId.equalsIgnoreCase(requestedEmployeeId.trim())) {
            throw new SecurityException("Tài khoản USER chỉ được xem và xuất báo cáo của chính mình.");
        }
        return ownId;
    }

    /** Queries attendance punch history filtered by employee, department, event type, and inclusive date range. */
    public List<AttendanceReportRow> queryAttendanceHistory(
            String employeeIdFilter,
            String departmentFilter,
            AttendanceEventType eventTypeFilter,
            LocalDate fromDate,
            LocalDate toDate) {
        validateDateRange(fromDate, toDate);
        String empFilter = normalizeFilter(employeeIdFilter);
        String deptFilter = normalizeFilter(departmentFilter);

        List<AttendanceRecord> rawRecords = empFilter == null
                ? attendanceRepository.findByDateRange(fromDate, toDate)
                : attendanceRepository.findByEmployeeAndDateRange(empFilter, fromDate, toDate);

        List<AttendanceReportRow> rows = new ArrayList<>();
        for (AttendanceRecord record : rawRecords) {
            if (eventTypeFilter != null && record.getEventType() != eventTypeFilter) {
                continue;
            }
            Employee emp = employeeProvider.findById(record.getEmployeeId()).orElse(null);
            String fullName = emp != null ? emp.getFullName() : record.getEmployeeId();
            String department = emp != null ? emp.getDepartment() : "-";
            String position = emp != null ? emp.getPosition() : "-";
            if (deptFilter != null && !deptFilter.equalsIgnoreCase(department)) {
                continue;
            }
            rows.add(new AttendanceReportRow(
                    record.getRecordId(),
                    record.getEmployeeId(),
                    fullName,
                    department,
                    position,
                    record.getCardId(),
                    record.getEventType(),
                    record.getTimestamp(),
                    record.getSource(),
                    record.getNote()));
        }

        rows.sort(Comparator.comparing(AttendanceReportRow::getTimestamp)
                .thenComparing(AttendanceReportRow::getRecordId));
        return rows;
    }

    /** Queries paired work shifts from US11 so US06 reports match US11/US13 calculations 100%. */
    public List<WorkShift> queryWorkShifts(
            String employeeIdFilter,
            String departmentFilter,
            LocalDate fromDate,
            LocalDate toDate) {
        validateDateRange(fromDate, toDate);
        String empFilter = normalizeFilter(employeeIdFilter);
        String deptFilter = normalizeFilter(departmentFilter);

        List<WorkShift> shifts = shiftPairingService.calculateShifts(empFilter, fromDate, toDate);
        if (deptFilter == null) {
            return shifts;
        }
        List<WorkShift> filtered = new ArrayList<>();
        for (WorkShift shift : shifts) {
            String dept = employeeProvider.findById(shift.getEmployeeId())
                    .map(Employee::getDepartment)
                    .orElse("");
            if (deptFilter.equalsIgnoreCase(dept)) {
                filtered.add(shift);
            }
        }
        return filtered;
    }

    /** Queries aggregated statistics from US13 for summary CSV export. */
    public List<AttendanceStatistics> queryStatistics(
            String employeeIdFilter,
            String departmentFilter,
            LocalDate fromDate,
            LocalDate toDate) {
        validateDateRange(fromDate, toDate);
        return statisticsService.calculateStatistics(
                normalizeFilter(employeeIdFilter),
                normalizeFilter(departmentFilter),
                fromDate,
                toDate);
    }

    /** Exports attendance punch history rows to a UTF-8 BOM CSV file. */
    public Path exportAttendanceHistoryCsv(Path targetFile, List<AttendanceReportRow> rows) throws IOException {
        Objects.requireNonNull(rows, "rows");
        String[] headers = {
            "Mã bản ghi", "Mã NV", "Họ tên", "Phòng ban", "Chức vụ",
            "Mã thẻ", "Loại chấm công", "Thời điểm", "Nguồn", "Ghi chú"
        };
        List<String[]> data = new ArrayList<>(rows.size());
        for (AttendanceReportRow row : rows) {
            data.add(new String[] {
                row.getRecordId(),
                row.getEmployeeId(),
                row.getFullName(),
                row.getDepartment(),
                row.getPosition(),
                row.getCardId(),
                row.getEventType().name(),
                row.getTimestamp().format(DATE_TIME_FMT),
                row.getSource(),
                row.getNote()
            });
        }
        return writeCsv(targetFile, headers, data);
    }

    /** Exports paired work shifts to a UTF-8 BOM CSV file. */
    public Path exportWorkShiftsCsv(Path targetFile, List<WorkShift> shifts) throws IOException {
        Objects.requireNonNull(shifts, "shifts");
        String[] headers = {
            "Mã ca", "Mã NV", "Họ tên", "Phòng ban", "Ngày làm",
            "Giờ vào", "Giờ ra", "Số phút", "Số giờ", "Trạng thái"
        };
        List<String[]> data = new ArrayList<>(shifts.size());
        for (WorkShift shift : shifts) {
            Employee emp = employeeProvider.findById(shift.getEmployeeId()).orElse(null);
            String fullName = emp != null ? emp.getFullName() : shift.getEmployeeId();
            String department = emp != null ? emp.getDepartment() : "-";
            data.add(new String[] {
                shift.getShiftId(),
                shift.getEmployeeId(),
                fullName,
                department,
                shift.getWorkDate().format(DATE_FMT),
                shift.getCheckInTime() == null ? "-" : shift.getCheckInTime().format(DATE_TIME_FMT),
                shift.getCheckOutTime() == null ? "-" : shift.getCheckOutTime().format(DATE_TIME_FMT),
                String.valueOf(shift.getWorkedMinutes()),
                shift.getWorkedHours().toPlainString(),
                formatShiftStatus(shift.getStatus())
            });
        }
        return writeCsv(targetFile, headers, data);
    }

    /** Exports aggregated attendance statistics to a UTF-8 BOM CSV file. */
    public Path exportStatisticsCsv(Path targetFile, List<AttendanceStatistics> stats) throws IOException {
        Objects.requireNonNull(stats, "stats");
        String[] headers = {
            "Mã NV", "Họ tên", "Phòng ban", "Từ ngày", "Đến ngày",
            "Tổng lượt", "Lượt vào", "Lượt ra", "Ca hoàn chỉnh", "Ca thiếu dữ liệu",
            "Ngày công", "Tổng giờ làm", "TB giờ/ngày"
        };
        List<String[]> data = new ArrayList<>(stats.size());
        for (AttendanceStatistics s : stats) {
            data.add(new String[] {
                s.getEmployeeId(),
                s.getFullName(),
                s.getDepartment(),
                s.getFromDate().format(DATE_FMT),
                s.getToDate().format(DATE_FMT),
                String.valueOf(s.getTotalPunches()),
                String.valueOf(s.getCheckInCount()),
                String.valueOf(s.getCheckOutCount()),
                String.valueOf(s.getCompletedShifts()),
                String.valueOf(s.getIncompleteShifts()),
                String.valueOf(s.getWorkDays()),
                s.getTotalHours().toPlainString(),
                s.getAverageHoursPerWorkDay().toPlainString()
            });
        }
        return writeCsv(targetFile, headers, data);
    }

    public static String formatShiftStatus(ShiftStatus status) {
        switch (status) {
            case COMPLETE:
                return "Đủ ca (COMPLETE)";
            case MISSING_CHECK_OUT:
                return "Thiếu giờ ra (MISSING_CHECK_OUT)";
            case MISSING_CHECK_IN:
                return "Thiếu giờ vào (MISSING_CHECK_IN)";
            case INVALID_ORDER:
                return "Sai thứ tự (INVALID_ORDER)";
            default:
                return status.name();
        }
    }

    static String formatCsvCell(String raw) {
        String value = raw == null ? "" : raw;
        if (!value.isEmpty() && isFormulaRisk(value)) {
            value = "'" + value;
        }
        boolean needsQuote = value.indexOf(',') >= 0
                || value.indexOf('"') >= 0
                || value.indexOf('\n') >= 0
                || value.indexOf('\r') >= 0;
        if (!needsQuote) {
            return value;
        }
        return "\"" + value.replace("\"", "\"\"") + "\"";
    }

    private static boolean isFormulaRisk(String value) {
        char first = value.charAt(0);
        if (first == '=' || first == '+' || first == '@') {
            return true;
        }
        return first == '-' && value.length() > 1 && !Character.isDigit(value.charAt(1));
    }

    private static Path writeCsv(Path targetFile, String[] headers, List<String[]> rows) throws IOException {
        Objects.requireNonNull(targetFile, "targetFile");
        Path normalized = targetFile.toAbsolutePath();
        Path parent = normalized.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }

        StringBuilder sb = new StringBuilder();
        sb.append(UTF8_BOM);
        appendCsvLine(sb, headers);
        for (String[] row : rows) {
            appendCsvLine(sb, row);
        }

        Path tmp = Files.createTempFile(parent != null ? parent : Path.of("."), "report-", ".csv.tmp");
        try {
            Files.writeString(tmp, sb.toString(), StandardCharsets.UTF_8);
            try {
                Files.move(tmp, normalized, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException ex) {
                Files.move(tmp, normalized, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(tmp);
        }
        return normalized;
    }

    private static void appendCsvLine(StringBuilder sb, String[] cells) {
        for (int i = 0; i < cells.length; i++) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append(formatCsvCell(cells[i]));
        }
        sb.append("\r\n");
    }

    private static void validateDateRange(LocalDate fromDate, LocalDate toDate) {
        if (fromDate == null || toDate == null) {
            throw new IllegalArgumentException("Khoảng ngày báo cáo không được để trống.");
        }
        if (fromDate.isAfter(toDate)) {
            throw new IllegalArgumentException("Từ ngày không được lớn hơn Đến ngày.");
        }
    }

    private static String normalizeFilter(String value) {
        return (value == null || value.isBlank()) ? null : value.trim();
    }

    /** Enriched attendance record row for history table and CSV export. */
    public static final class AttendanceReportRow {
        private final String recordId;
        private final String employeeId;
        private final String fullName;
        private final String department;
        private final String position;
        private final String cardId;
        private final AttendanceEventType eventType;
        private final LocalDateTime timestamp;
        private final String source;
        private final String note;

        public AttendanceReportRow(
                String recordId,
                String employeeId,
                String fullName,
                String department,
                String position,
                String cardId,
                AttendanceEventType eventType,
                LocalDateTime timestamp,
                String source,
                String note) {
            this.recordId = recordId;
            this.employeeId = employeeId;
            this.fullName = fullName;
            this.department = department;
            this.position = position;
            this.cardId = cardId;
            this.eventType = eventType;
            this.timestamp = timestamp;
            this.source = source;
            this.note = note;
        }

        public String getRecordId() {
            return recordId;
        }

        public String getEmployeeId() {
            return employeeId;
        }

        public String getFullName() {
            return fullName;
        }

        public String getDepartment() {
            return department;
        }

        public String getPosition() {
            return position;
        }

        public String getCardId() {
            return cardId;
        }

        public AttendanceEventType getEventType() {
            return eventType;
        }

        public LocalDateTime getTimestamp() {
            return timestamp;
        }

        public String getSource() {
            return source;
        }

        public String getNote() {
            return note;
        }
    }
}
