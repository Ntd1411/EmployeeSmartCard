package com.nhom11.smartcard.host.ui;

import com.nhom11.smartcard.host.model.AttendanceEventType;
import com.nhom11.smartcard.host.model.AttendanceStatistics;
import com.nhom11.smartcard.host.model.Employee;
import com.nhom11.smartcard.host.model.WorkShift;
import com.nhom11.smartcard.host.provider.EmployeeProvider;
import com.nhom11.smartcard.host.service.AttendanceReportService;
import com.nhom11.smartcard.host.service.AttendanceReportService.AttendanceReportRow;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import javax.swing.BoxLayout;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.SortOrder;
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.swing.table.DefaultTableModel;

/**
 * Swing panel for US06: filtering attendance history, inspecting paired shifts/summary,
 * and exporting CSV reports with ADMIN/USER access scoping.
 */
public final class AttendanceReportPanel extends JPanel {

    private static final DateTimeFormatter FILE_DATE_FMT = DateTimeFormatter.ofPattern("yyyyMMdd");

    private final EmployeeProvider employeeProvider;
    private final AttendanceReportService reportService;

    private final SearchableSelector<FilterOption> employeeCombo = new SearchableSelector<>(
            opt -> opt.value == null ? "" : opt.value, opt -> opt.label, 220);
    private final JLabel departmentLabel = new JLabel("Phòng ban:");
    private final JComboBox<FilterOption> departmentCombo = new JComboBox<>();
    private final JComboBox<EventOption> eventTypeCombo = new JComboBox<>();
    private final DateTimePickerField fromDateField = new DateTimePickerField(DateTimePickerField.Mode.DATE, 10);
    private final DateTimePickerField toDateField = new DateTimePickerField(DateTimePickerField.Mode.DATE, 10);
    private final JButton filterBtn = new JButton("Xem / Lọc");
    private final JButton exportCsvBtn = new JButton("Xuất báo cáo CSV");

    private final AnimatedPillTabbedPane reportTabs = new AnimatedPillTabbedPane();
    private final DefaultTableModel historyModel = UiTheme.readOnlyTableModel(
            "Mã bản ghi", "Mã NV", "Họ tên", "Phòng ban", "Chức vụ",
            "Mã thẻ", "Loại", "Thời điểm", "Nguồn", "Ghi chú");
    private final DefaultTableModel shiftModel = UiTheme.readOnlyTableModel(
            "Mã ca", "Mã NV", "Họ tên", "Phòng ban", "Ngày làm",
            "Giờ vào", "Giờ ra", "Số phút", "Số giờ", "Trạng thái");
    private final DefaultTableModel statsModel = UiTheme.readOnlyTableModel(
            "Mã NV", "Họ tên", "Phòng ban", "Tổng lượt", "Lượt vào", "Lượt ra",
            "Ca đủ", "Ca thiếu", "Ngày công", "Tổng giờ", "TB giờ/ngày");

    private final JLabel statusBanner = new JLabel("Chọn bộ lọc và nhấn Xem / Lọc hoặc Xuất báo cáo CSV.");

    private List<AttendanceReportRow> currentHistory = new ArrayList<>();
    private List<WorkShift> currentShifts = new ArrayList<>();
    private List<AttendanceStatistics> currentStats = new ArrayList<>();
    private boolean adminScope = true;
    private String restrictedEmployeeId = null;

    public AttendanceReportPanel(
            EmployeeProvider employeeProvider,
            AttendanceReportService reportService) {
        this.employeeProvider = employeeProvider;
        this.reportService = reportService;

        setLayout(new BorderLayout(10, 10));
        setBackground(UiTheme.APP_BG);
        setBorder(BorderFactory.createEmptyBorder(10, 12, 10, 12));

        LocalDate today = LocalDate.now();
        fromDateField.setText(today.minusDays(7).format(UiTheme.DATE_FMT));
        toDateField.setText(today.format(UiTheme.DATE_FMT));

        eventTypeCombo.addItem(new EventOption(null, "Tất cả sự kiện"));
        eventTypeCombo.addItem(new EventOption(AttendanceEventType.CHECK_IN, "CHECK_IN (Vào ca)"));
        eventTypeCombo.addItem(new EventOption(AttendanceEventType.CHECK_OUT, "CHECK_OUT (Ra ca)"));

        statusBanner.setFont(statusBanner.getFont().deriveFont(Font.BOLD, 13f));
        UiTheme.setNeutralBanner(statusBanner, "Chọn bộ lọc và nhấn Xem / Lọc hoặc Xuất báo cáo CSV.");
        add(statusBanner, BorderLayout.NORTH);

        JPanel pageBody = new JPanel(new BorderLayout(0, 10));
        pageBody.setBackground(UiTheme.APP_BG);
        pageBody.add(buildFilterPanel(), BorderLayout.NORTH);
        pageBody.add(buildReportTabs(), BorderLayout.CENTER);
        add(UiTheme.wrapScrollablePage(pageBody), BorderLayout.CENTER);

        refreshData();
    }

    /** Restricts employee scope and department filters when logged in as USER. */
    public void setScope(boolean admin, String employeeId) {
        this.adminScope = admin;
        this.restrictedEmployeeId = admin ? null : employeeId;
        employeeCombo.setSearchable(admin);
        employeeCombo.setEnabled(admin);
        departmentLabel.setVisible(admin);
        departmentCombo.setVisible(admin);
        refreshData();
    }

    /** Reloads filter options and executes the current report query. */
    public void refreshData() {
        String prevEmp = employeeCombo.getSelectedItem() != null
                ? employeeCombo.getSelectedItem().value
                : null;
        String prevDept = departmentCombo.getSelectedItem() instanceof FilterOption
                ? ((FilterOption) departmentCombo.getSelectedItem()).value
                : null;

        List<FilterOption> empOptions = new ArrayList<>();
        departmentCombo.removeAllItems();
        departmentCombo.addItem(new FilterOption(null, "-- Tất cả phòng ban --"));

        if (adminScope) {
            empOptions.add(new FilterOption(null, "-- Tất cả nhân viên --"));
            Set<String> departments = new LinkedHashSet<>();
            for (Employee emp : employeeProvider.findAll()) {
                empOptions.add(new FilterOption(
                        emp.getEmployeeId(),
                        emp.getEmployeeId() + " — " + emp.getFullName()));
                departments.add(emp.getDepartment());
            }
            for (String dept : departments) {
                departmentCombo.addItem(new FilterOption(dept, dept));
            }
            employeeCombo.setItems(empOptions);
            if (prevEmp != null) {
                employeeCombo.selectByPredicate(opt -> prevEmp.equals(opt.value));
            }
            restoreSelection(departmentCombo, prevDept);
        } else if (restrictedEmployeeId != null) {
            String label = employeeProvider.findById(restrictedEmployeeId)
                    .map(e -> e.getEmployeeId() + " — " + e.getFullName())
                    .orElse(restrictedEmployeeId);
            empOptions.add(new FilterOption(restrictedEmployeeId, label));
            employeeCombo.setItems(empOptions);
        } else {
            employeeCombo.setItems(empOptions);
        }

        applyFilters();
    }

    private JPanel buildFilterPanel() {
        JPanel card = UiTheme.createCardPanel(new BorderLayout(0, 6));
        card.add(UiTheme.createSectionHeader(
                "Lịch sử chấm công & Xuất báo cáo CSV",
                "Lọc theo nhân viên, phòng ban, loại sự kiện và xuất báo cáo chuẩn UTF-8"), BorderLayout.NORTH);

        JPanel wrapper = new JPanel();
        wrapper.setLayout(new BoxLayout(wrapper, BoxLayout.Y_AXIS));
        wrapper.setOpaque(false);

        UiTheme.styleField(departmentCombo, 160);
        UiTheme.styleField(eventTypeCombo, 155);

        JPanel row1 = new JPanel(UiTheme.createWrapLayout(FlowLayout.LEFT, 8, 4));
        row1.setOpaque(false);
        row1.add(new JLabel("Nhân viên:"));
        row1.add(employeeCombo);
        row1.add(departmentLabel);
        row1.add(departmentCombo);
        row1.add(new JLabel("Loại:"));
        row1.add(eventTypeCombo);

        JPanel row2 = new JPanel(UiTheme.createWrapLayout(FlowLayout.LEFT, 8, 4));
        row2.setOpaque(false);
        row2.add(new JLabel("Từ ngày:"));
        row2.add(fromDateField);
        row2.add(new JLabel("Đến ngày:"));
        row2.add(toDateField);

        UiTheme.stylePrimaryButton(filterBtn);
        filterBtn.setPreferredSize(new Dimension(112, 34));
        UiTheme.styleSuccessButton(exportCsvBtn);
        exportCsvBtn.setPreferredSize(new Dimension(156, 34));
        filterBtn.addActionListener(e -> applyFilters());
        exportCsvBtn.addActionListener(e -> exportActiveTabCsv());
        row2.add(filterBtn);
        row2.add(exportCsvBtn);

        wrapper.add(row1);
        wrapper.add(row2);
        card.add(wrapper, BorderLayout.CENTER);
        return card;
    }

    private JPanel buildReportTabs() {
        JPanel card = UiTheme.createCardPanel(new BorderLayout(0, 6));
        JTable historyTable = new JTable(historyModel);
        UiTheme.styleTable(historyTable);
        UiTheme.enableTableSorting(historyTable, 7, SortOrder.DESCENDING, "Ghi chú", "Nguồn");
        UiTheme.applyColumnWidths(historyTable, 84, 62, 130, 88, 96, 76, 86, 132, 76, 150);
        reportTabs.addTab("Lịch sử chấm công", UiTheme.createTableScrollPane(historyTable, 10));

        JTable shiftTable = new JTable(shiftModel);
        UiTheme.styleTable(shiftTable);
        UiTheme.enableTableSorting(shiftTable, 4, SortOrder.DESCENDING);
        UiTheme.applyColumnWidths(shiftTable, 78, 62, 136, 88, 90, 74, 74, 64, 64, 92);
        reportTabs.addTab("Chi tiết ca & giờ làm", UiTheme.createTableScrollPane(shiftTable, 10));

        JTable statsTable = new JTable(statsModel);
        UiTheme.styleTable(statsTable);
        UiTheme.enableTableSorting(statsTable, 0, SortOrder.ASCENDING);
        UiTheme.applyColumnWidths(statsTable, 64, 140, 96, 70, 68, 68, 58, 62, 72, 72, 82);
        reportTabs.addTab("Tổng hợp giờ làm", UiTheme.createTableScrollPane(statsTable, 10));

        card.add(reportTabs, BorderLayout.CENTER);
        return card;
    }

    private boolean applyFilters() {
        if (!adminScope && (restrictedEmployeeId == null || restrictedEmployeeId.isBlank())) {
            clearTables();
            exportCsvBtn.setEnabled(false);
            UiTheme.setBanner(statusBanner, false,
                    "Tài khoản chưa gắn mã nhân viên — liên hệ quản trị viên để gán trong tab Tài khoản.");
            return false;
        }
        exportCsvBtn.setEnabled(true);

        LocalDate fromDate;
        LocalDate toDate;
        try {
            fromDate = UiTheme.parseDate(fromDateField.getText());
            toDate = UiTheme.parseDate(toDateField.getText());
        } catch (IllegalArgumentException ex) {
            UiTheme.setBanner(statusBanner, false, ex.getMessage());
            return false;
        }

        FilterOption empOpt = (FilterOption) employeeCombo.getSelectedItem();
        FilterOption deptOpt = (FilterOption) departmentCombo.getSelectedItem();
        EventOption evtOpt = (EventOption) eventTypeCombo.getSelectedItem();

        try {
            String scopedEmpId = reportService.resolveScopedEmployeeId(
                    adminScope,
                    restrictedEmployeeId,
                    empOpt == null ? null : empOpt.value);
            String deptFilter = adminScope && deptOpt != null ? deptOpt.value : null;
            AttendanceEventType eventType = evtOpt == null ? null : evtOpt.eventType;

            currentHistory = reportService.queryAttendanceHistory(
                    scopedEmpId, deptFilter, eventType, fromDate, toDate);
            currentShifts = reportService.queryWorkShifts(scopedEmpId, deptFilter, fromDate, toDate);
            currentStats = reportService.queryStatistics(scopedEmpId, deptFilter, fromDate, toDate);

            populateHistoryTable();
            populateShiftTable();
            populateStatsTable();

            UiTheme.setNeutralBanner(statusBanner,
                    "Tìm thấy " + currentHistory.size() + " lượt chấm công, "
                            + currentShifts.size() + " ca làm việc ("
                            + fromDate + " → " + toDate + ").");
            return true;
        } catch (Exception ex) {
            UiTheme.setBanner(statusBanner, false, ex.getMessage());
            return false;
        }
    }

    private void exportActiveTabCsv() {
        if (!applyFilters()) {
            return;
        }

        int tabIndex = reportTabs.getSelectedIndex();
        String baseName;
        if (tabIndex == 1) {
            baseName = "bao-cao-ca-lam-viec-";
        } else if (tabIndex == 2) {
            baseName = "bao-cao-tong-hop-cham-cong-";
        } else {
            baseName = "lich-su-cham-cong-";
        }
        String defaultFileName = baseName + LocalDate.now().format(FILE_DATE_FMT) + ".csv";

        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle("Chọn vị trí lưu file báo cáo CSV");
        chooser.setFileFilter(new FileNameExtensionFilter("CSV (UTF-8)", "csv"));
        chooser.setSelectedFile(new File(defaultFileName));
        if (chooser.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) {
            return;
        }

        File chosen = chooser.getSelectedFile();
        Path target = chosen.toPath();
        if (!chosen.getName().toLowerCase().endsWith(".csv")) {
            target = target.resolveSibling(chosen.getName() + ".csv");
        }
        if (Files.exists(target)) {
            int overwrite = JOptionPane.showConfirmDialog(
                    this,
                    "File đã tồn tại: " + target.getFileName() + "\nBạn có muốn ghi đè không?",
                    "Xác nhận ghi đè",
                    JOptionPane.YES_NO_OPTION);
            if (overwrite != JOptionPane.YES_OPTION) {
                return;
            }
        }

        try {
            Path exported;
            int rowCount;
            if (tabIndex == 1) {
                exported = reportService.exportWorkShiftsCsv(target, currentShifts);
                rowCount = currentShifts.size();
            } else if (tabIndex == 2) {
                exported = reportService.exportStatisticsCsv(target, currentStats);
                rowCount = currentStats.size();
            } else {
                exported = reportService.exportAttendanceHistoryCsv(target, currentHistory);
                rowCount = currentHistory.size();
            }
            UiTheme.setBanner(statusBanner, true,
                    "Đã xuất " + rowCount + " dòng báo cáo CSV tới: " + exported);
            JOptionPane.showMessageDialog(
                    this,
                    "Xuất báo cáo CSV thành công (" + rowCount + " dòng):\n" + exported,
                    "Xuất báo cáo CSV",
                    JOptionPane.INFORMATION_MESSAGE);
        } catch (Exception ex) {
            UiTheme.setBanner(statusBanner, false, "Lỗi xuất CSV: " + ex.getMessage());
            JOptionPane.showMessageDialog(this, "Lỗi xuất CSV: " + ex.getMessage(),
                    "Lỗi xuất báo cáo", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void clearTables() {
        currentHistory = new ArrayList<>();
        currentShifts = new ArrayList<>();
        currentStats = new ArrayList<>();
        historyModel.setRowCount(0);
        shiftModel.setRowCount(0);
        statsModel.setRowCount(0);
    }

    private void populateHistoryTable() {
        historyModel.setRowCount(0);
        for (AttendanceReportRow r : currentHistory) {
            historyModel.addRow(new Object[] {
                r.getRecordId(),
                r.getEmployeeId(),
                r.getFullName(),
                r.getDepartment(),
                r.getPosition(),
                r.getCardId(),
                r.getEventType().name(),
                r.getTimestamp().format(UiTheme.DATE_TIME_FMT),
                r.getSource(),
                r.getNote()
            });
        }
    }

    private void populateShiftTable() {
        shiftModel.setRowCount(0);
        for (WorkShift s : currentShifts) {
            Employee emp = employeeProvider.findById(s.getEmployeeId()).orElse(null);
            String fullName = emp != null ? emp.getFullName() : s.getEmployeeId();
            String dept = emp != null ? emp.getDepartment() : "-";
            shiftModel.addRow(new Object[] {
                s.getShiftId(),
                s.getEmployeeId(),
                fullName,
                dept,
                s.getWorkDate().format(UiTheme.DATE_FMT),
                s.getCheckInTime() == null ? "-" : s.getCheckInTime().format(UiTheme.DATE_TIME_FMT),
                s.getCheckOutTime() == null ? "-" : s.getCheckOutTime().format(UiTheme.DATE_TIME_FMT),
                s.getWorkedMinutes(),
                s.getWorkedHours().toPlainString(),
                AttendanceReportService.formatShiftStatus(s.getStatus())
            });
        }
    }

    private void populateStatsTable() {
        statsModel.setRowCount(0);
        for (AttendanceStatistics s : currentStats) {
            statsModel.addRow(new Object[] {
                s.getEmployeeId(),
                s.getFullName(),
                s.getDepartment(),
                s.getTotalPunches(),
                s.getCheckInCount(),
                s.getCheckOutCount(),
                s.getCompletedShifts(),
                s.getIncompleteShifts(),
                s.getWorkDays(),
                s.getTotalHours().toPlainString(),
                s.getAverageHoursPerWorkDay().toPlainString()
            });
        }
    }

    private static void restoreSelection(JComboBox<FilterOption> combo, String targetValue) {
        if (targetValue == null) {
            return;
        }
        for (int i = 0; i < combo.getItemCount(); i++) {
            if (targetValue.equals(combo.getItemAt(i).value)) {
                combo.setSelectedIndex(i);
                return;
            }
        }
    }

    private static final class FilterOption {
        final String value;
        final String label;

        FilterOption(String value, String label) {
            this.value = value;
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    private static final class EventOption {
        final AttendanceEventType eventType;
        final String label;

        EventOption(AttendanceEventType eventType, String label) {
            this.eventType = eventType;
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }
}
