package com.nhom11.smartcard.host.ui;

import com.nhom11.smartcard.host.model.Employee;
import com.nhom11.smartcard.host.model.ShiftStatus;
import com.nhom11.smartcard.host.model.WorkShift;
import com.nhom11.smartcard.host.provider.EmployeeProvider;
import com.nhom11.smartcard.host.service.ShiftPairingService;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridLayout;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.SortOrder;
import javax.swing.table.DefaultTableModel;

/**
 * Swing panel for US11: shift pairing and automatic work-hour calculation.
 */
public class ShiftCalculationPanel extends JPanel {

    private final EmployeeProvider employeeProvider;
    private final ShiftPairingService shiftPairingService;

    private final SearchableSelector<EmployeeOption> employeeCombo = new SearchableSelector<>(
            opt -> opt.employeeId == null ? "" : opt.employeeId,
            opt -> opt.label,
            230);
    private final DateTimePickerField fromDateField = new DateTimePickerField(DateTimePickerField.Mode.DATE, 10);
    private final DateTimePickerField toDateField = new DateTimePickerField(DateTimePickerField.Mode.DATE, 10);
    private final JLabel statusBanner = new JLabel("Chọn nhân viên và khoảng ngày rồi nhấn Tính giờ làm.");
    private final JLabel kpiTotalVal = new JLabel("0");
    private final JLabel kpiCompleteVal = new JLabel("0");
    private final JLabel kpiIncompleteVal = new JLabel("0");
    private final DefaultTableModel tableModel = UiTheme.readOnlyTableModel(
            "Mã ca", "Mã NV", "Họ tên", "Ngày làm", "Giờ vào", "Giờ ra", "Số phút", "Số giờ", "Trạng thái");
    private boolean adminScope = true;
    private String restrictedEmployeeId = null;

    public ShiftCalculationPanel(
            EmployeeProvider employeeProvider,
            ShiftPairingService shiftPairingService) {
        this.employeeProvider = employeeProvider;
        this.shiftPairingService = shiftPairingService;

        setLayout(new BorderLayout(12, 10));
        setBackground(UiTheme.APP_BG);
        setBorder(BorderFactory.createEmptyBorder(10, 12, 10, 12));

        LocalDate today = LocalDate.now();
        fromDateField.setText(today.minusDays(7).format(UiTheme.DATE_FMT));
        toDateField.setText(today.format(UiTheme.DATE_FMT));

        statusBanner.setFont(statusBanner.getFont().deriveFont(Font.BOLD, 13f));
        UiTheme.setNeutralBanner(statusBanner, statusBanner.getText());
        add(statusBanner, BorderLayout.NORTH);

        JPanel top = new JPanel(new BorderLayout(10, 10));
        top.setOpaque(false);
        top.add(buildFilterBar(), BorderLayout.NORTH);
        top.add(buildKpiRow(), BorderLayout.CENTER);

        JPanel pageBody = new JPanel(new BorderLayout(0, 12));
        pageBody.setBackground(UiTheme.APP_BG);
        pageBody.add(top, BorderLayout.NORTH);
        pageBody.add(buildTablePanel(), BorderLayout.CENTER);
        add(UiTheme.wrapScrollablePage(pageBody), BorderLayout.CENTER);

        refreshData();
    }

    private JPanel buildKpiRow() {
        JPanel row = new JPanel(new GridLayout(1, 3, 12, 0));
        row.setOpaque(false);
        row.add(UiTheme.createKpiCard("TỔNG SỐ CA", kpiTotalVal, "Trong khoảng thời gian lọc", UiTheme.PRIMARY));
        row.add(UiTheme.createKpiCard("CA ĐỦ CẶP", kpiCompleteVal, "Có đủ giờ vào & giờ ra", UiTheme.SUCCESS));
        row.add(UiTheme.createKpiCard("CA THIẾU / LỖI", kpiIncompleteVal, "Thiếu lượt hoặc sai thứ tự", UiTheme.WARNING));
        return row;
    }

    private JPanel buildFilterBar() {
        JPanel card = UiTheme.createCardPanel(new BorderLayout(0, 6));
        card.add(UiTheme.createSectionHeader(
                "Tính thời gian làm việc theo ca",
                "Ghép cặp lượt vào/ra ca tự động và đánh dấu các ca thiếu dữ liệu"), BorderLayout.NORTH);

        JPanel bar = new JPanel(UiTheme.createWrapLayout(FlowLayout.LEFT, 10, 6));
        bar.setOpaque(false);

        bar.add(new JLabel("Nhân viên:"));
        bar.add(employeeCombo);
        bar.add(new JLabel("Từ ngày:"));
        bar.add(fromDateField);
        bar.add(new JLabel("Đến ngày:"));
        bar.add(toDateField);

        JButton calcButton = new JButton("Tính thời gian làm việc");
        UiTheme.stylePrimaryButton(calcButton);
        calcButton.setPreferredSize(new Dimension(176, 34));
        calcButton.addActionListener(e -> recalculate());
        bar.add(calcButton);

        card.add(bar, BorderLayout.CENTER);
        return card;
    }

    private JPanel buildTablePanel() {
        JPanel tableCard = UiTheme.createCardPanel(new BorderLayout(0, 6));
        tableCard.add(UiTheme.createSectionHeader("Kết quả ghép cặp ca làm việc", null), BorderLayout.NORTH);
        JTable table = new JTable(tableModel);
        UiTheme.styleTable(table);
        UiTheme.enableTableSorting(table, 3, SortOrder.DESCENDING);
        JScrollPane scrollPane = UiTheme.createTableScrollPane(table, 10);
        tableCard.add(scrollPane, BorderLayout.CENTER);
        return tableCard;
    }

    /** Restricts shift calculation view to the signed-in employee when not ADMIN. */
    public void setScope(boolean admin, String employeeId) {
        this.adminScope = admin;
        this.restrictedEmployeeId = admin ? null : employeeId;
        employeeCombo.setSearchable(admin);
        employeeCombo.setEnabled(admin);
        refreshData();
    }

    public final void refreshData() {
        String prevId = employeeCombo.getSelectedItem() != null
                ? employeeCombo.getSelectedItem().employeeId
                : null;
        List<EmployeeOption> options = new ArrayList<>();
        if (adminScope) {
            options.add(new EmployeeOption(null, "-- Tất cả nhân viên --"));
            for (Employee emp : employeeProvider.findAll()) {
                options.add(new EmployeeOption(
                        emp.getEmployeeId(),
                        emp.getEmployeeId() + " — " + emp.getFullName()));
            }
            employeeCombo.setItems(options);
            if (prevId != null) {
                employeeCombo.selectByPredicate(opt -> prevId.equals(opt.employeeId));
            }
        } else if (restrictedEmployeeId != null) {
            String label = employeeProvider.findById(restrictedEmployeeId)
                    .map(e -> e.getEmployeeId() + " — " + e.getFullName())
                    .orElse(restrictedEmployeeId);
            options.add(new EmployeeOption(restrictedEmployeeId, label));
            employeeCombo.setItems(options);
        } else {
            employeeCombo.setItems(options);
        }
        recalculate();
    }

    private void recalculate() {
        if (!adminScope && restrictedEmployeeId == null) {
            tableModel.setRowCount(0);
            UiTheme.setBanner(statusBanner, false,
                    "Tài khoản chưa gắn mã nhân viên — liên hệ quản trị viên để gán trong tab Tài khoản.");
            return;
        }
        LocalDate fromDate;
        LocalDate toDate;
        try {
            fromDate = UiTheme.parseDate(fromDateField.getText());
            toDate = UiTheme.parseDate(toDateField.getText());
        } catch (IllegalArgumentException ex) {
            UiTheme.setBanner(statusBanner, false, ex.getMessage());
            return;
        }

        EmployeeOption selected = (EmployeeOption) employeeCombo.getSelectedItem();
        String empFilter = adminScope ? (selected == null ? null : selected.employeeId) : restrictedEmployeeId;

        List<WorkShift> shifts;
        try {
            shifts = shiftPairingService.calculateShifts(empFilter, fromDate, toDate);
        } catch (IllegalArgumentException ex) {
            UiTheme.setBanner(statusBanner, false, ex.getMessage());
            return;
        }

        tableModel.setRowCount(0);
        int completeCount = 0;
        int incompleteCount = 0;

        for (WorkShift s : shifts) {
            if (s.getStatus() == ShiftStatus.COMPLETE) {
                completeCount++;
            } else {
                incompleteCount++;
            }
            String empName = employeeProvider.findById(s.getEmployeeId())
                    .map(Employee::getFullName)
                    .orElse(s.getEmployeeId());
            tableModel.addRow(new Object[] {
                    s.getShiftId(),
                    s.getEmployeeId(),
                    empName,
                    s.getWorkDate().format(UiTheme.DATE_FMT),
                    s.getCheckInTime() == null ? "-" : s.getCheckInTime().format(UiTheme.DATE_TIME_FMT),
                    s.getCheckOutTime() == null ? "-" : s.getCheckOutTime().format(UiTheme.DATE_TIME_FMT),
                    s.getWorkedMinutes(),
                    s.getWorkedHours().toPlainString(),
                    formatShiftStatus(s.getStatus())
            });
        }

        kpiTotalVal.setText(String.valueOf(shifts.size()));
        kpiCompleteVal.setText(String.valueOf(completeCount));
        kpiIncompleteVal.setText(String.valueOf(incompleteCount));

        UiTheme.setNeutralBanner(statusBanner,
                "Tổng số ca: " + shifts.size()
                        + " | Đủ cặp: " + completeCount
                        + " | Thiếu dữ liệu / Lỗi: " + incompleteCount);
    }

    private static String formatShiftStatus(ShiftStatus status) {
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

    private static final class EmployeeOption {
        final String employeeId;
        final String label;

        EmployeeOption(String employeeId, String label) {
            this.employeeId = employeeId;
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }
}
