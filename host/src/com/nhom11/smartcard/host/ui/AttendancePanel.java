package com.nhom11.smartcard.host.ui;

import com.nhom11.smartcard.host.model.AttendanceEventType;
import com.nhom11.smartcard.host.model.AttendanceRecord;
import com.nhom11.smartcard.host.model.Employee;
import com.nhom11.smartcard.host.model.VirtualCard;
import com.nhom11.smartcard.host.provider.EmployeeProvider;
import com.nhom11.smartcard.host.provider.VirtualCardProvider;
import com.nhom11.smartcard.host.service.AttendanceService;
import com.nhom11.smartcard.host.service.CardPhotoService;
import com.nhom11.smartcard.host.service.PunchResult;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.awt.RenderingHints;
import java.awt.event.HierarchyEvent;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.function.BooleanSupplier;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.SortOrder;
import javax.swing.SwingConstants;
import javax.swing.Timer;
import javax.swing.table.DefaultTableModel;

/**
 * Swing panel for check-in and check-out punching and live punch history.
 */
public class AttendancePanel extends JPanel {

    private static final DateTimeFormatter CLOCK_TIME_FMT = DateTimeFormatter.ofPattern("HH:mm:ss");
    private static final DateTimeFormatter CLOCK_DATE_FMT = DateTimeFormatter.ofPattern("EEEE, dd/MM/yyyy");

    private final EmployeeProvider employeeProvider;
    private final VirtualCardProvider cardProvider;
    private final AttendanceService attendanceService;
    private final BooleanSupplier securityCheckEnabled;
    private final Runnable onGatewayActivity;
    private final CardPhotoService photoService;

    private final SearchableSelector<CardOption> cardCombo = new SearchableSelector<>(
            opt -> opt.cardId, opt -> opt.label, 280);
    private final JLabel cardInfoLabel = new JLabel("-");
    private final DateTimePickerField timestampField = new DateTimePickerField(DateTimePickerField.Mode.DATE_TIME, 19);
    private final JCheckBox useCurrentTimeCheckbox = new JCheckBox("Tự lấy giờ hiện tại", true);
    private final JButton nowButton = new JButton("Giờ hiện tại");
    private final JCheckBox allowOrphanCheckbox = new JCheckBox("Cho phép ghi ca thiếu cặp (test)");
    private final JPanel timeTools = new JPanel(UiTheme.createWrapLayout(FlowLayout.LEFT, 8, 4));
    private final JLabel statusBanner = new JLabel("Chọn thẻ và nhấn Vào ca / Ra ca để chấm công.");
    private final DefaultTableModel tableModel = UiTheme.readOnlyTableModel(
            "Mã bản ghi", "Mã NV", "Họ tên", "Mã thẻ", "Loại", "Thời điểm", "Nguồn", "Ghi chú");
    private final SmartCardVisualPanel cardVisual = new SmartCardVisualPanel();
    private final JLabel clockTimeLabel = new JLabel("00:00:00", SwingConstants.RIGHT);
    private final JLabel clockDateLabel = new JLabel("", SwingConstants.RIGHT);
    private final JLabel todayStateLabel = new JLabel("Chưa chấm công");
    private final JLabel todayLastPunchLabel = new JLabel("Chưa có hôm nay");
    private final JLabel todayCountLabel = new JLabel("0 lượt (0 vào · 0 ra)");

    private boolean adminScope = true;
    private String restrictedEmployeeId = null;

    public AttendancePanel(
            EmployeeProvider employeeProvider,
            VirtualCardProvider cardProvider,
            AttendanceService attendanceService,
            BooleanSupplier securityCheckEnabled) {
        this(employeeProvider, cardProvider, attendanceService, securityCheckEnabled, () -> { }, null);
    }

    public AttendancePanel(
            EmployeeProvider employeeProvider,
            VirtualCardProvider cardProvider,
            AttendanceService attendanceService,
            BooleanSupplier securityCheckEnabled,
            Runnable onGatewayActivity) {
        this(employeeProvider, cardProvider, attendanceService, securityCheckEnabled, onGatewayActivity, null);
    }

    public AttendancePanel(
            EmployeeProvider employeeProvider,
            VirtualCardProvider cardProvider,
            AttendanceService attendanceService,
            BooleanSupplier securityCheckEnabled,
            Runnable onGatewayActivity,
            CardPhotoService photoService) {
        this.employeeProvider = employeeProvider;
        this.cardProvider = cardProvider;
        this.attendanceService = attendanceService;
        this.securityCheckEnabled = securityCheckEnabled;
        this.onGatewayActivity = onGatewayActivity;
        this.photoService = photoService;

        setLayout(new BorderLayout(12, 10));
        setBackground(UiTheme.APP_BG);
        setBorder(BorderFactory.createEmptyBorder(10, 12, 10, 12));

        statusBanner.setFont(statusBanner.getFont().deriveFont(Font.BOLD, 13f));
        UiTheme.setNeutralBanner(statusBanner, "Chọn thẻ và nhấn Vào ca / Ra ca để chấm công.");
        add(statusBanner, BorderLayout.NORTH);

        JPanel pageBody = new JPanel(new BorderLayout(0, 12));
        pageBody.setBackground(UiTheme.APP_BG);
        pageBody.add(buildControlPanel(), BorderLayout.NORTH);
        pageBody.add(buildTablePanel(), BorderLayout.CENTER);
        add(UiTheme.wrapScrollablePage(pageBody), BorderLayout.CENTER);

        startLiveClock();
        refreshData();
    }

    private void startLiveClock() {
        updateClockText();
        Timer timer = new Timer(1000, e -> updateClockText());
        timer.setRepeats(true);
        addHierarchyListener(e -> {
            if ((e.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) != 0) {
                if (isShowing()) {
                    updateClockText();
                    if (!timer.isRunning()) {
                        timer.start();
                    }
                } else {
                    timer.stop();
                }
            }
        });
    }

    private void updateClockText() {
        LocalDateTime now = LocalDateTime.now();
        clockTimeLabel.setText(now.format(CLOCK_TIME_FMT));
        clockDateLabel.setText(now.format(CLOCK_DATE_FMT));
    }

    private JPanel buildControlPanel() {
        JPanel topWrapper = new JPanel(new BorderLayout(14, 0));
        topWrapper.setOpaque(false);

        JPanel formCard = UiTheme.createCardPanel(new BorderLayout(0, 10));

        JPanel headerRow = new JPanel(new BorderLayout(16, 0));
        headerRow.setOpaque(false);
        headerRow.add(UiTheme.createSectionHeader(
                "Chấm công vào ca / ra ca",
                "Quẹt thẻ để ghi nhận thời điểm vào hoặc ra ca làm việc"), BorderLayout.CENTER);

        JPanel clockBox = new JPanel(new BorderLayout(0, 2));
        clockBox.setOpaque(false);
        clockBox.setBorder(BorderFactory.createEmptyBorder(0, 8, 0, 4));
        clockTimeLabel.setFont(clockTimeLabel.getFont().deriveFont(Font.BOLD, 24f));
        clockTimeLabel.setForeground(UiTheme.PRIMARY);
        clockDateLabel.setFont(clockDateLabel.getFont().deriveFont(Font.PLAIN, 11.5f));
        clockDateLabel.setForeground(UiTheme.TEXT_SECONDARY);
        clockBox.add(clockTimeLabel, BorderLayout.NORTH);
        clockBox.add(clockDateLabel, BorderLayout.SOUTH);
        headerRow.add(clockBox, BorderLayout.EAST);

        formCard.add(headerRow, BorderLayout.NORTH);

        JPanel form = new JPanel(new GridBagLayout());
        form.setOpaque(false);
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(6, 4, 6, 8);
        gbc.anchor = GridBagConstraints.WEST;

        gbc.gridx = 0;
        gbc.gridy = 0;
        form.add(new JLabel("Thẻ nhân viên:"), gbc);

        gbc.gridx = 1;
        gbc.fill = GridBagConstraints.HORIZONTAL;
        gbc.weightx = 1.0;
        cardCombo.addSelectionListener(this::updateSelectedCardInfo);
        form.add(cardCombo, gbc);

        gbc.gridx = 0;
        gbc.gridy = 1;
        gbc.fill = GridBagConstraints.NONE;
        gbc.weightx = 0.0;
        form.add(new JLabel("Thông tin thẻ:"), gbc);

        gbc.gridx = 1;
        gbc.fill = GridBagConstraints.HORIZONTAL;
        gbc.weightx = 1.0;
        cardInfoLabel.setFont(cardInfoLabel.getFont().deriveFont(Font.BOLD, 12.5f));
        cardInfoLabel.setForeground(UiTheme.TEXT_PRIMARY);
        form.add(cardInfoLabel, gbc);

        gbc.gridx = 0;
        gbc.gridy = 2;
        gbc.fill = GridBagConstraints.NONE;
        gbc.weightx = 0.0;
        form.add(new JLabel("Thời điểm:"), gbc);

        gbc.gridx = 1;
        gbc.fill = GridBagConstraints.HORIZONTAL;
        gbc.weightx = 1.0;
        timestampField.setText(LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS).format(UiTheme.DATE_TIME_FMT));
        timestampField.setEnabled(false);
        timestampField.setPreferredSize(new Dimension(220, 34));
        form.add(timestampField, gbc);

        useCurrentTimeCheckbox.setOpaque(false);
        allowOrphanCheckbox.setOpaque(false);
        useCurrentTimeCheckbox.addActionListener(e -> {
            boolean autoNow = useCurrentTimeCheckbox.isSelected();
            timestampField.setEnabled(!autoNow);
            if (autoNow) {
                timestampField.setText(LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS).format(UiTheme.DATE_TIME_FMT));
            }
        });

        UiTheme.styleSecondaryButton(nowButton);
        nowButton.addActionListener(e -> timestampField.setText(
                LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS).format(UiTheme.DATE_TIME_FMT)));

        timeTools.setOpaque(false);
        timeTools.add(useCurrentTimeCheckbox);
        timeTools.add(nowButton);
        timeTools.add(allowOrphanCheckbox);

        gbc.gridx = 0;
        gbc.gridy = 3;
        gbc.gridwidth = 2;
        gbc.fill = GridBagConstraints.BOTH;
        form.add(timeTools, gbc);

        JButton checkInBtn = new JButton("VÀO CA (CHECK_IN)");
        UiTheme.styleSuccessButton(checkInBtn);
        checkInBtn.setPreferredSize(new Dimension(140, 40));
        checkInBtn.addActionListener(e -> executePunch(AttendanceEventType.CHECK_IN));

        JButton checkOutBtn = new JButton("RA CA (CHECK_OUT)");
        UiTheme.stylePrimaryButton(checkOutBtn);
        checkOutBtn.setPreferredSize(new Dimension(140, 40));
        checkOutBtn.addActionListener(e -> executePunch(AttendanceEventType.CHECK_OUT));

        JPanel buttonRow = new JPanel(new java.awt.GridLayout(1, 2, 10, 0));
        buttonRow.setOpaque(false);
        buttonRow.add(checkInBtn);
        buttonRow.add(checkOutBtn);

        gbc.gridx = 0;
        gbc.gridy = 4;
        gbc.gridwidth = 2;
        gbc.fill = GridBagConstraints.HORIZONTAL;
        form.add(buttonRow, gbc);

        formCard.add(form, BorderLayout.CENTER);
        formCard.add(buildTodayShiftSummaryStrip(), BorderLayout.SOUTH);

        JPanel cardPreviewBox = UiTheme.createCardPanel(new BorderLayout(0, 4));
        cardPreviewBox.add(UiTheme.createCardPreviewHeader("Thẻ đang quẹt", cardVisual), BorderLayout.NORTH);
        cardPreviewBox.add(cardVisual, BorderLayout.CENTER);

        topWrapper.add(formCard, BorderLayout.CENTER);
        topWrapper.add(cardPreviewBox, BorderLayout.EAST);
        return topWrapper;
    }

    private JPanel buildTodayShiftSummaryStrip() {
        JPanel strip = new JPanel(new GridLayout(1, 3, 8, 0));
        strip.setOpaque(false);
        strip.setBorder(BorderFactory.createEmptyBorder(2, 2, 0, 2));
        strip.add(createSummaryTile("Trạng thái hôm nay", todayStateLabel));
        strip.add(createSummaryTile("Lượt gần nhất", todayLastPunchLabel));
        strip.add(createSummaryTile("Tổng lượt hôm nay", todayCountLabel));
        return strip;
    }

    private static JPanel createSummaryTile(String caption, JLabel valueLabel) {
        JPanel tile = new JPanel(new BorderLayout(0, 2)) {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(UiTheme.ZEBRA_ROW);
                g2.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 9, 9);
                g2.setColor(UiTheme.CARD_BORDER);
                g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 9, 9);
                g2.dispose();
            }
        };
        tile.setOpaque(false);
        tile.setBorder(BorderFactory.createEmptyBorder(7, 10, 7, 10));

        JLabel capLbl = new JLabel(caption);
        capLbl.setFont(capLbl.getFont().deriveFont(Font.PLAIN, 10.5f));
        capLbl.setForeground(UiTheme.TEXT_SECONDARY);

        valueLabel.setFont(valueLabel.getFont().deriveFont(Font.BOLD, 12f));
        valueLabel.setForeground(UiTheme.TEXT_PRIMARY);

        tile.add(capLbl, BorderLayout.NORTH);
        tile.add(valueLabel, BorderLayout.CENTER);
        return tile;
    }

    private JPanel buildTablePanel() {
        JPanel tableCard = UiTheme.createCardPanel(new BorderLayout(0, 6));
        JTable table = new JTable(tableModel);
        UiTheme.styleTable(table);
        UiTheme.enableTableSorting(table, 5, SortOrder.DESCENDING, "Ghi chú", "Nguồn");
        tableCard.add(UiTheme.createTableSectionHeader(
                "Lịch sử chấm công gần đây",
                "Các bản ghi mới nhất hiển thị ở trên cùng",
                table), BorderLayout.NORTH);
        JScrollPane scrollPane = UiTheme.createTableScrollPane(table, 10, "Chưa có lượt chấm công nào");
        tableCard.add(scrollPane, BorderLayout.CENTER);
        return tableCard;
    }

    private void executePunch(AttendanceEventType eventType) {
        CardOption selected = (CardOption) cardCombo.getSelectedItem();
        if (selected == null) {
            UiTheme.setBanner(statusBanner, false, "Không có thẻ nào được chọn.");
            return;
        }
        LocalDateTime ts;
        try {
            if (!adminScope || useCurrentTimeCheckbox.isSelected()) {
                ts = LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS);
                timestampField.setText(ts.format(UiTheme.DATE_TIME_FMT));
            } else {
                ts = UiTheme.parseDateTime(timestampField.getText());
            }
        } catch (IllegalArgumentException ex) {
            UiTheme.setBanner(statusBanner, false, ex.getMessage());
            return;
        }

        PunchResult result = attendanceService.punch(
                selected.cardId,
                eventType,
                ts,
                securityCheckEnabled.getAsBoolean(),
                adminScope && allowOrphanCheckbox.isSelected());

        String swHex = String.format("0x%04X", result.getCardStatusWord());
        UiTheme.setBanner(statusBanner, result.isAccepted(),
                result.getMessage() + " (SW=" + swHex + ")");
        cardVisual.triggerScanFeedback(result.isAccepted());
        refreshTable();
        onGatewayActivity.run();
    }

    /** Restricts card selection, history, and debug controls when logged in as a regular USER. */
    public void setScope(boolean admin, String employeeId) {
        this.adminScope = admin;
        this.restrictedEmployeeId = admin ? null : employeeId;
        cardCombo.setSearchable(admin);
        timeTools.setVisible(admin);
        if (!admin) {
            useCurrentTimeCheckbox.setSelected(true);
            allowOrphanCheckbox.setSelected(false);
            timestampField.setEnabled(false);
        }
        UiTheme.setNeutralBanner(statusBanner, "Chọn thẻ và nhấn Vào ca / Ra ca để chấm công.");
        refreshData();
    }

    public String getSelectedCardId() {
        Object selected = cardCombo.getSelectedItem();
        return selected instanceof CardOption ? ((CardOption) selected).cardId : null;
    }

    public final void refreshData() {
        String prevCardId = cardCombo.getSelectedItem() instanceof CardOption
                ? ((CardOption) cardCombo.getSelectedItem()).cardId
                : null;
        List<CardOption> cardOptions = new ArrayList<>();
        for (VirtualCard card : cardProvider.findAll()) {
            if (!adminScope && (restrictedEmployeeId == null || !restrictedEmployeeId.equals(card.getEmployeeId()))) {
                continue;
            }
            String empName = employeeProvider.findById(card.getEmployeeId())
                    .map(Employee::getFullName)
                    .orElse("Không rõ");
            cardOptions.add(new CardOption(card.getCardId(),
                    card.getCardId() + " — " + empName + " [" + card.getStatus() + "]"));
        }
        cardCombo.setItems(cardOptions);
        if (prevCardId != null) {
            cardCombo.selectByPredicate(opt -> prevCardId.equals(opt.cardId));
        }
        updateSelectedCardInfo();
        refreshTable();
        if (!adminScope && restrictedEmployeeId == null) {
            UiTheme.setBanner(statusBanner, false,
                    "Tài khoản chưa gắn mã nhân viên — liên hệ quản trị viên để gán trong mục Tài khoản.");
        }
    }

    private void updateSelectedCardInfo() {
        CardOption selected = (CardOption) cardCombo.getSelectedItem();
        if (selected == null) {
            cardInfoLabel.setText("-");
            cardVisual.setCard(null, null, (byte[]) null);
            refreshTodayShiftSummary();
            return;
        }
        VirtualCard card = cardProvider.findByCardId(selected.cardId).orElse(null);
        if (card == null) {
            cardInfoLabel.setText("Không tìm thấy thẻ");
            cardVisual.setCard(null, null, (byte[]) null);
            refreshTodayShiftSummary();
            return;
        }
        Employee emp = employeeProvider.findById(card.getEmployeeId()).orElse(null);
        cardVisual.setCard(emp, card, photoService);
        String empInfo = emp != null
                ? emp.getFullName() + " (" + emp.getDepartment() + ")"
                : card.getEmployeeId();
        cardInfoLabel.setText(empInfo
                + " | Trạng thái: " + card.getStatus()
                + " | PIN: " + (card.isPinVerified() ? "OK" : "Chưa")
                + " | Crypto: " + (card.isCryptoVerified() ? "OK" : "Chưa"));
        refreshTodayShiftSummary();
    }

    private void refreshTodayShiftSummary() {
        CardOption selected = (CardOption) cardCombo.getSelectedItem();
        if (selected == null) {
            todayStateLabel.setText("Chưa chọn thẻ");
            todayStateLabel.setForeground(UiTheme.TEXT_SECONDARY);
            todayLastPunchLabel.setText("—");
            todayCountLabel.setText("0 lượt (0 vào · 0 ra)");
            return;
        }
        VirtualCard card = cardProvider.findByCardId(selected.cardId).orElse(null);
        String targetEmpId = card != null ? card.getEmployeeId() : null;
        LocalDate today = LocalDate.now();
        int inCount = 0;
        int outCount = 0;
        AttendanceRecord latest = null;
        for (AttendanceRecord r : attendanceService.listAllRecords()) {
            boolean match = selected.cardId.equals(r.getCardId())
                    || (targetEmpId != null && targetEmpId.equals(r.getEmployeeId()));
            if (!match || !r.getTimestamp().toLocalDate().equals(today)) {
                continue;
            }
            if (r.getEventType() == AttendanceEventType.CHECK_IN) {
                inCount++;
            } else {
                outCount++;
            }
            if (latest == null || r.getTimestamp().isAfter(latest.getTimestamp())) {
                latest = r;
            }
        }
        if (latest == null) {
            todayStateLabel.setText("Chưa chấm công");
            todayStateLabel.setForeground(UiTheme.TEXT_SECONDARY);
            todayLastPunchLabel.setText("Chưa có hôm nay");
        } else if (latest.getEventType() == AttendanceEventType.CHECK_IN) {
            todayStateLabel.setText("Đang trong ca");
            todayStateLabel.setForeground(UiTheme.COLOR_ALLOW_FG);
            todayLastPunchLabel.setText("CHECK_IN · " + latest.getTimestamp().format(CLOCK_TIME_FMT));
        } else {
            todayStateLabel.setText("Đã ra ca");
            todayStateLabel.setForeground(UiTheme.COLOR_INFO_FG);
            todayLastPunchLabel.setText("CHECK_OUT · " + latest.getTimestamp().format(CLOCK_TIME_FMT));
        }
        todayCountLabel.setText((inCount + outCount) + " lượt (" + inCount + " vào · " + outCount + " ra)");
    }

    private void refreshTable() {
        tableModel.setRowCount(0);
        List<AttendanceRecord> sorted = new ArrayList<>(attendanceService.listAllRecords());
        Collections.reverse(sorted);
        sorted.sort(Comparator.comparing(AttendanceRecord::getTimestamp).reversed());
        for (AttendanceRecord r : sorted) {
            if (!adminScope && (restrictedEmployeeId == null || !restrictedEmployeeId.equals(r.getEmployeeId()))) {
                continue;
            }
            String empName = employeeProvider.findById(r.getEmployeeId())
                    .map(Employee::getFullName)
                    .orElse(r.getEmployeeId());
            tableModel.addRow(new Object[] {
                    r.getRecordId(),
                    r.getEmployeeId(),
                    empName,
                    r.getCardId(),
                    r.getEventType().name(),
                    r.getTimestamp().format(UiTheme.DATE_TIME_FMT),
                    r.getSource(),
                    r.getNote()
            });
        }
        refreshTodayShiftSummary();
    }

    private static final class CardOption {
        final String cardId;
        final String label;

        CardOption(String cardId, String label) {
            this.cardId = cardId;
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }
}
