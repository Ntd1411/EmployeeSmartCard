package com.nhom11.smartcard.host.ui;

import com.nhom11.smartcard.host.model.AttendanceStatistics;
import com.nhom11.smartcard.host.model.Employee;
import com.nhom11.smartcard.host.provider.EmployeeProvider;
import com.nhom11.smartcard.host.service.AttendanceStatisticsService;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridLayout;
import java.awt.RenderingHints;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.SortOrder;
import javax.swing.table.DefaultTableModel;

/**
 * Swing panel for attendance statistics across employees, departments, and date ranges with KPI cards and chart.
 */
public class StatisticsPanel extends JPanel {

    private final EmployeeProvider employeeProvider;
    private final AttendanceStatisticsService statisticsService;

    private final SearchableSelector<FilterOption> employeeCombo = new SearchableSelector<>(
            opt -> opt.value == null ? "" : opt.value, opt -> opt.label, 210);
    private final JComboBox<FilterOption> departmentCombo = new JComboBox<>();
    private final DateTimePickerField fromDateField = new DateTimePickerField(DateTimePickerField.Mode.DATE, 10);
    private final DateTimePickerField toDateField = new DateTimePickerField(DateTimePickerField.Mode.DATE, 10);

    private final JLabel kpiPunchesVal = new JLabel("0");
    private final JLabel kpiCompletedVal = new JLabel("0");
    private final JLabel kpiIncompleteVal = new JLabel("0");
    private final JLabel kpiWorkDaysVal = new JLabel("0");
    private final JLabel kpiTotalHoursVal = new JLabel("0.00");

    private final HoursBarChartPanel chartPanel = new HoursBarChartPanel();
    private final JLabel statusBanner = new JLabel("Chọn bộ lọc và nhấn Thống kê.");
    private final DefaultTableModel tableModel = UiTheme.readOnlyTableModel(
            "Mã NV", "Họ tên", "Phòng ban", "Tổng lượt", "Lượt vào", "Lượt ra",
            "Ca đủ", "Ca thiếu", "Ngày công", "Tổng giờ", "TB giờ/ngày");

    public StatisticsPanel(
            EmployeeProvider employeeProvider,
            AttendanceStatisticsService statisticsService) {
        this.employeeProvider = employeeProvider;
        this.statisticsService = statisticsService;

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
        pageBody.add(buildMainArea(), BorderLayout.CENTER);
        add(UiTheme.wrapScrollablePage(pageBody), BorderLayout.CENTER);

        refreshData();
    }

    private JPanel buildFilterBar() {
        JPanel card = UiTheme.createCardPanel(new BorderLayout(0, 6));
        card.add(UiTheme.createSectionHeader(
                "Thống kê dữ liệu chấm công",
                "Tổng hợp số lượt chấm công, ngày công và giờ làm trung bình theo nhân viên / phòng ban"), BorderLayout.NORTH);

        JPanel bar = new JPanel(UiTheme.createWrapLayout(FlowLayout.LEFT, 6, 4));
        bar.setOpaque(false);

        UiTheme.styleField(departmentCombo, 145);

        bar.add(new JLabel("Nhân viên:"));
        bar.add(employeeCombo);
        bar.add(new JLabel("Phòng ban:"));
        bar.add(departmentCombo);
        bar.add(new JLabel("Từ ngày:"));
        bar.add(fromDateField);
        bar.add(new JLabel("Đến ngày:"));
        bar.add(toDateField);

        JButton runButton = new JButton("Thống kê");
        UiTheme.stylePrimaryButton(runButton);
        runButton.setPreferredSize(new Dimension(96, 34));
        runButton.addActionListener(e -> runStatistics());
        bar.add(runButton);

        card.add(bar, BorderLayout.CENTER);
        return card;
    }

    private JPanel buildKpiRow() {
        JPanel row = new JPanel(new GridLayout(1, 5, 12, 0));
        row.setOpaque(false);
        row.add(UiTheme.createKpiCard("TỔNG LƯỢT CHẤM", kpiPunchesVal, "Lượt vào & ra ca", UiTheme.PRIMARY));
        row.add(UiTheme.createKpiCard("CA HOÀN CHỈNH", kpiCompletedVal, "Đã ghép đủ cặp", UiTheme.SUCCESS));
        row.add(UiTheme.createKpiCard("CA THIẾU DỮ LIỆU", kpiIncompleteVal, "Cần kiểm tra lại", UiTheme.WARNING));
        row.add(UiTheme.createKpiCard("TỔNG NGÀY CÔNG", kpiWorkDaysVal, "Ngày có phát sinh ca", new Color(99, 102, 241)));
        row.add(UiTheme.createKpiCard("TỔNG GIỜ LÀM", kpiTotalHoursVal, "Tổng số giờ quy đổi", new Color(13, 148, 136)));
        return row;
    }

    private JPanel buildMainArea() {
        JPanel stack = new JPanel(new BorderLayout(0, 12));
        stack.setOpaque(false);

        JPanel tableCard = UiTheme.createCardPanel(new BorderLayout(0, 6));
        tableCard.add(UiTheme.createSectionHeader("Bảng tổng hợp theo nhân viên", null), BorderLayout.NORTH);
        JTable table = new JTable(tableModel);
        UiTheme.styleTable(table);
        UiTheme.enableTableSorting(table, 0, SortOrder.ASCENDING);
        UiTheme.applyColumnWidths(table, 64, 145, 98, 70, 68, 68, 58, 62, 72, 72, 84);
        JScrollPane scrollPane = UiTheme.createTableScrollPane(table, 10);
        tableCard.add(scrollPane, BorderLayout.CENTER);

        JPanel chartCard = UiTheme.createCardPanel(new BorderLayout(0, 6));
        chartCard.add(UiTheme.createSectionHeader(
                "Biểu đồ tổng giờ làm (sắp xếp giảm dần)",
                "So sánh tổng giờ làm việc theo từng nhân viên từ cao đến thấp"), BorderLayout.NORTH);
        JScrollPane chartScroll = new JScrollPane(chartPanel);
        chartScroll.setBorder(null);
        chartScroll.setOpaque(false);
        chartScroll.getViewport().setOpaque(false);
        chartScroll.setPreferredSize(new Dimension(600, 320));
        chartCard.add(chartScroll, BorderLayout.CENTER);

        stack.add(tableCard, BorderLayout.NORTH);
        stack.add(chartCard, BorderLayout.CENTER);
        return stack;
    }

    public final void refreshData() {
        String prevEmp = employeeCombo.getSelectedItem() != null
                ? employeeCombo.getSelectedItem().value
                : null;
        List<FilterOption> empOptions = new ArrayList<>();
        empOptions.add(new FilterOption(null, "-- Tất cả nhân viên --"));

        Set<String> departments = new LinkedHashSet<>();
        for (Employee emp : employeeProvider.findAll()) {
            empOptions.add(new FilterOption(
                    emp.getEmployeeId(),
                    emp.getEmployeeId() + " — " + emp.getFullName()));
            departments.add(emp.getDepartment());
        }
        employeeCombo.setItems(empOptions);
        if (prevEmp != null) {
            employeeCombo.selectByPredicate(opt -> prevEmp.equals(opt.value));
        }

        departmentCombo.removeAllItems();
        departmentCombo.addItem(new FilterOption(null, "-- Tất cả phòng ban --"));
        for (String dept : departments) {
            departmentCombo.addItem(new FilterOption(dept, dept));
        }

        runStatistics();
    }

    private void runStatistics() {
        LocalDate fromDate;
        LocalDate toDate;
        try {
            fromDate = UiTheme.parseDate(fromDateField.getText());
            toDate = UiTheme.parseDate(toDateField.getText());
        } catch (IllegalArgumentException ex) {
            UiTheme.setBanner(statusBanner, false, ex.getMessage());
            return;
        }

        FilterOption empOpt = (FilterOption) employeeCombo.getSelectedItem();
        FilterOption deptOpt = (FilterOption) departmentCombo.getSelectedItem();

        List<AttendanceStatistics> rows;
        try {
            rows = statisticsService.calculateStatistics(
                    empOpt == null ? null : empOpt.value,
                    deptOpt == null ? null : deptOpt.value,
                    fromDate,
                    toDate);
        } catch (IllegalArgumentException ex) {
            UiTheme.setBanner(statusBanner, false, ex.getMessage());
            return;
        }

        tableModel.setRowCount(0);
        int sumPunches = 0;
        int sumCompleted = 0;
        int sumIncomplete = 0;
        int sumWorkDays = 0;
        BigDecimal sumHours = BigDecimal.ZERO;

        for (AttendanceStatistics s : rows) {
            sumPunches += s.getTotalPunches();
            sumCompleted += s.getCompletedShifts();
            sumIncomplete += s.getIncompleteShifts();
            sumWorkDays += s.getWorkDays();
            sumHours = sumHours.add(s.getTotalHours());

            tableModel.addRow(new Object[] {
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

        kpiPunchesVal.setText(String.valueOf(sumPunches));
        kpiCompletedVal.setText(String.valueOf(sumCompleted));
        kpiIncompleteVal.setText(String.valueOf(sumIncomplete));
        kpiWorkDaysVal.setText(String.valueOf(sumWorkDays));
        kpiTotalHoursVal.setText(sumHours.setScale(2).toPlainString());
        chartPanel.setData(rows);

        if (sumPunches == 0) {
            UiTheme.setNeutralBanner(statusBanner,
                    "Không có dữ liệu chấm công trong khoảng " + fromDate + " → " + toDate + ".");
        } else {
            UiTheme.setNeutralBanner(statusBanner,
                    "Đã tổng hợp " + rows.size() + " nhân viên từ " + fromDate + " đến " + toDate + ".");
        }
    }

    private static final class HoursBarChartPanel extends JPanel {
        private List<AttendanceStatistics> items = new ArrayList<>();

        HoursBarChartPanel() {
            setOpaque(false);
        }

        void setData(List<AttendanceStatistics> rows) {
            this.items = rows == null ? new ArrayList<>() : new ArrayList<>(rows);
            this.items.sort(Comparator.comparing(AttendanceStatistics::getTotalHours).reversed()
                    .thenComparing(AttendanceStatistics::getEmployeeId));
            int rowsCount = Math.max(1, this.items.size());
            setPreferredSize(new Dimension(400, Math.max(110, rowsCount * 30 + 12)));
            revalidate();
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

            int w = getWidth();
            int h = getHeight();
            Font base = getFont() != null ? getFont() : UiTheme.resolveCrispFont(12);

            if (items.isEmpty()) {
                g2.setColor(UiTheme.TEXT_SECONDARY);
                g2.setFont(base.deriveFont(Font.ITALIC, 12.5f));
                String empty = "Chưa có dữ liệu biểu đồ";
                FontMetrics fm = g2.getFontMetrics();
                g2.drawString(empty, (w - fm.stringWidth(empty)) / 2, h / 2);
                g2.dispose();
                return;
            }

            double maxHours = 1.0;
            for (AttendanceStatistics s : items) {
                maxHours = Math.max(maxHours, s.getTotalHours().doubleValue());
            }

            int maxBars = items.size();
            int labelW = 120;
            int valueW = 54;
            int leftPad = 6;
            int rightPad = 8;
            int barAreaW = Math.max(40, w - labelW - valueW - leftPad - rightPad);
            int topPad = 4;
            int rowH = 30;
            int barH = 16;

            for (int i = 0; i < maxBars; i++) {
                AttendanceStatistics s = items.get(i);
                int ry = topPad + i * rowH;
                int cy = ry + rowH / 2;

                g2.setColor(UiTheme.TEXT_PRIMARY);
                g2.setFont(base.deriveFont(Font.BOLD, 11.5f));
                String name = s.getFullName();
                FontMetrics fm = g2.getFontMetrics();
                while (fm.stringWidth(name) > labelW - 8 && name.length() > 3) {
                    name = name.substring(0, name.length() - 2) + "…";
                }
                g2.drawString(name, leftPad, cy + 4);

                int bx = leftPad + labelW;
                int by = cy - barH / 2;
                g2.setColor(UiTheme.ZEBRA_ROW);
                g2.fillRoundRect(bx, by, barAreaW, barH, 8, 8);

                double hours = s.getTotalHours().doubleValue();
                int fillW = hours <= 0 ? 0 : Math.max(8, (int) Math.round((hours / maxHours) * barAreaW));
                if (fillW > 0) {
                    g2.setPaint(new GradientPaint(bx, by, UiTheme.PRIMARY, bx + fillW, by, new Color(59, 130, 246)));
                    g2.fillRoundRect(bx, by, fillW, barH, 8, 8);
                }

                g2.setColor(UiTheme.TEXT_SECONDARY);
                g2.setFont(base.deriveFont(Font.BOLD, 11.5f));
                String valStr = s.getTotalHours().setScale(1, java.math.RoundingMode.HALF_UP).toPlainString() + "h";
                g2.drawString(valStr, bx + barAreaW + 8, cy + 4);
            }
            g2.dispose();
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
}
