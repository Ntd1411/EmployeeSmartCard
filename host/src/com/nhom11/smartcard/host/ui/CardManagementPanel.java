package com.nhom11.smartcard.host.ui;

import com.nhom11.smartcard.host.model.CardSecurityProfile;
import com.nhom11.smartcard.host.model.CardStatus;
import com.nhom11.smartcard.host.model.Employee;
import com.nhom11.smartcard.host.model.SecurityTestLog;
import com.nhom11.smartcard.host.model.VirtualCard;
import com.nhom11.smartcard.host.provider.ApduSimulatorCardGateway;
import com.nhom11.smartcard.host.provider.CardGateway;
import com.nhom11.smartcard.host.provider.EmployeeProvider;
import com.nhom11.smartcard.host.service.CardIssuanceService;
import com.nhom11.smartcard.host.service.CardLifecycleService;
import com.nhom11.smartcard.host.service.CardPhotoService;
import com.nhom11.smartcard.host.service.CardPinService;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridLayout;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.swing.table.DefaultTableModel;

/**
 * Swing panel covering US07 (simulated virtual card issuance & management) and US08 (PIN verification & change).
 */
public final class CardManagementPanel extends JPanel {

    private final EmployeeProvider employeeProvider;
    private final CardIssuanceService issuanceService;
    private final CardPinService pinService;
    private final CardLifecycleService lifecycleService;
    private final CardPhotoService photoService;
    private final ApduSimulatorCardGateway simulatorGateway;
    private final Runnable onGatewayActivity;
    private final Runnable onCardsChanged;

    private final JTextField searchField = new JTextField(16);
    private final JComboBox<String> statusFilterCombo = new JComboBox<>(
            new String[] { "Tất cả trạng thái", "ACTIVE", "LOCKED", "REVOKED" });
    private final JPanel adminFilterBar = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 4));
    private final JPanel adminActionBar = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 4));
    private final JButton issueBtn = new JButton("Cấp thẻ ảo mới");
    private final JButton lockBtn = new JButton("Khóa thẻ");
    private final JButton unlockBtn = new JButton("Mở khóa thẻ");
    private final JButton revokeBtn = new JButton("Thu hồi thẻ");
    private final JButton adminResetPinBtn = new JButton("Đặt lại PIN (Admin)");

    private final JButton verifyPinBtn = new JButton("Xác thực PIN");
    private final JButton changePinBtn = new JButton("Đổi mã PIN");
    private final JButton lockSessionBtn = new JButton("Khóa phiên thẻ");

    private final DefaultTableModel cardTableModel = UiTheme.readOnlyTableModel(
            "Mã thẻ", "Mã NV", "Họ tên", "Phòng ban", "Chức vụ", "Trạng thái", "PIN", "AES/RSA", "Ngày cấp");
    private final JTable cardTable = new JTable(cardTableModel);

    private final DefaultTableModel logTableModel = UiTheme.readOnlyTableModel(
            "Thời điểm", "Mã thẻ", "Thao tác", "Kết quả", "Chi tiết");
    private final JTable logTable = new JTable(logTableModel);

    private final JLabel selectedSummaryLabel = new JLabel("Chưa chọn thẻ.");
    private final JLabel statusBanner = new JLabel("Sẵn sàng quản lý thẻ nhân viên mô phỏng.");
    private final EmployeePhotoWidget photoWidget;

    private final List<CardIssuanceService.CardSummary> visibleCards = new ArrayList<>();
    private boolean adminScope = true;
    private String restrictedEmployeeId = null;

    public CardManagementPanel(
            EmployeeProvider employeeProvider,
            CardIssuanceService issuanceService,
            CardPinService pinService,
            CardLifecycleService lifecycleService,
            CardPhotoService photoService,
            ApduSimulatorCardGateway simulatorGateway,
            Runnable onGatewayActivity,
            Runnable onCardsChanged) {
        this.employeeProvider = employeeProvider;
        this.issuanceService = issuanceService;
        this.pinService = pinService;
        this.lifecycleService = lifecycleService;
        this.photoService = photoService;
        this.simulatorGateway = simulatorGateway;
        this.onGatewayActivity = onGatewayActivity;
        this.onCardsChanged = onCardsChanged;
        this.photoWidget = photoService != null ? new EmployeePhotoWidget(photoService, onGatewayActivity) : null;

        setLayout(new BorderLayout(8, 8));
        setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));

        add(buildToolbar(), BorderLayout.NORTH);
        add(buildMainArea(), BorderLayout.CENTER);
        statusBanner.setFont(statusBanner.getFont().deriveFont(Font.BOLD, 13f));
        UiTheme.setNeutralBanner(statusBanner, "Chọn một thẻ ảo để xác thực PIN, đổi PIN hoặc quản lý trạng thái.");
        add(statusBanner, BorderLayout.SOUTH);

        refreshData();
    }

    /** Restricts panel actions and visible cards according to login role. */
    public void setScope(boolean admin, String employeeId) {
        this.adminScope = admin;
        this.restrictedEmployeeId = admin ? null : employeeId;
        adminFilterBar.setVisible(admin);
        adminActionBar.setVisible(admin);
        if (!admin && employeeId == null) {
            UiTheme.setBanner(statusBanner, false,
                    "Tài khoản chưa gắn mã nhân viên — liên hệ quản trị viên để gán trong tab Tài khoản.");
        } else {
            UiTheme.setNeutralBanner(statusBanner,
                    admin ? "Quản trị viên: có thể cấp thẻ mới, khóa/thu hồi và đặt lại PIN."
                            : "Người dùng: chỉ xem thẻ cá nhân, xác thực PIN và tự đổi mã PIN.");
        }
        refreshData();
    }

    /** Returns the currently selected card ID in the table, if any. */
    public String getSelectedCardId() {
        int row = cardTable.getSelectedRow();
        if (row >= 0 && row < visibleCards.size()) {
            return visibleCards.get(row).getCard().getCardId();
        }
        return visibleCards.isEmpty() ? null : visibleCards.get(0).getCard().getCardId();
    }

    /** Reloads card table, selected detail panel, photo preview, and security logs. */
    public void refreshData() {
        String previousSelection = getSelectedCardIdRaw();
        visibleCards.clear();
        cardTableModel.setRowCount(0);

        String keyword = adminScope ? searchField.getText().trim().toLowerCase(Locale.ROOT) : "";
        String statusFilter = adminScope ? (String) statusFilterCombo.getSelectedItem() : "Tất cả trạng thái";

        for (CardIssuanceService.CardSummary summary : issuanceService.findCardSummaries()) {
            VirtualCard vc = summary.getCard();
            Employee emp = summary.getEmployee();
            CardSecurityProfile sec = summary.getSecurityProfile();

            if (!adminScope) {
                if (restrictedEmployeeId == null || !restrictedEmployeeId.equals(vc.getEmployeeId())) {
                    continue;
                }
            } else {
                if (statusFilter != null && !"Tất cả trạng thái".equals(statusFilter)
                        && !vc.getStatus().name().equals(statusFilter)) {
                    continue;
                }
                if (!keyword.isEmpty()) {
                    String empName = emp != null ? emp.getFullName().toLowerCase(Locale.ROOT) : "";
                    String dept = emp != null ? emp.getDepartment().toLowerCase(Locale.ROOT) : "";
                    if (!vc.getCardId().toLowerCase(Locale.ROOT).contains(keyword)
                            && !vc.getEmployeeId().toLowerCase(Locale.ROOT).contains(keyword)
                            && !empName.contains(keyword)
                            && !dept.contains(keyword)) {
                        continue;
                    }
                }
            }

            visibleCards.add(summary);
            String pinLabel;
            if (sec != null && sec.isPinLocked()) {
                pinLabel = "Khóa PIN (0/3)";
            } else {
                int tries = sec != null ? sec.getPinTriesRemaining() : CardIssuanceService.DEFAULT_PIN_TRIES;
                pinLabel = (vc.isPinVerified() ? "Đã xác thực" : "Chưa xác thực") + " (" + tries + "/3)";
            }
            String cryptoLabel = vc.isCryptoVerified() ? "Đã xác minh" : "Chưa xác minh";
            cardTableModel.addRow(new Object[] {
                    vc.getCardId(),
                    vc.getEmployeeId(),
                    emp != null ? emp.getFullName() : "-",
                    emp != null ? emp.getDepartment() : "-",
                    emp != null ? emp.getPosition() : "-",
                    vc.getStatus().name(),
                    pinLabel,
                    cryptoLabel,
                    vc.getIssuedAt().format(UiTheme.DATE_TIME_FMT)
            });
        }

        if (!visibleCards.isEmpty()) {
            int selectIdx = 0;
            if (previousSelection != null) {
                for (int i = 0; i < visibleCards.size(); i++) {
                    if (previousSelection.equals(visibleCards.get(i).getCard().getCardId())) {
                        selectIdx = i;
                        break;
                    }
                }
            }
            cardTable.setRowSelectionInterval(selectIdx, selectIdx);
        }
        onCardSelectionChanged();
    }

    private String getSelectedCardIdRaw() {
        int row = cardTable.getSelectedRow();
        if (row >= 0 && row < visibleCards.size()) {
            return visibleCards.get(row).getCard().getCardId();
        }
        return null;
    }

    private JPanel buildToolbar() {
        JPanel north = new JPanel(new GridLayout(0, 1, 4, 4));
        north.setBorder(BorderFactory.createTitledBorder("US07 · US08 — Quản lý thẻ ảo & Xác thực mã PIN"));

        adminFilterBar.add(new JLabel("Tìm kiếm:"));
        adminFilterBar.add(searchField);
        searchField.addActionListener(e -> refreshData());
        JButton searchBtn = new JButton("Lọc");
        searchBtn.addActionListener(e -> refreshData());
        adminFilterBar.add(searchBtn);
        adminFilterBar.add(new JLabel("Trạng thái:"));
        statusFilterCombo.addActionListener(e -> refreshData());
        adminFilterBar.add(statusFilterCombo);

        issueBtn.setFont(issueBtn.getFont().deriveFont(Font.BOLD));
        issueBtn.addActionListener(e -> handleIssueCard());
        lockBtn.addActionListener(e -> handleLifecycleChange(CardStatus.LOCKED));
        unlockBtn.addActionListener(e -> handleLifecycleChange(CardStatus.ACTIVE));
        revokeBtn.addActionListener(e -> handleLifecycleChange(CardStatus.REVOKED));
        adminResetPinBtn.addActionListener(e -> handleAdminResetPin());

        adminActionBar.add(issueBtn);
        adminActionBar.add(lockBtn);
        adminActionBar.add(unlockBtn);
        adminActionBar.add(revokeBtn);
        adminActionBar.add(adminResetPinBtn);

        JPanel userPinBar = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 4));
        verifyPinBtn.setFont(verifyPinBtn.getFont().deriveFont(Font.BOLD));
        verifyPinBtn.addActionListener(e -> handleVerifyPin());
        changePinBtn.addActionListener(e -> handleChangePin());
        lockSessionBtn.addActionListener(e -> handleLockSession());
        JButton refreshBtn = new JButton("Làm mới");
        refreshBtn.addActionListener(e -> refreshData());
        userPinBar.add(verifyPinBtn);
        userPinBar.add(changePinBtn);
        userPinBar.add(lockSessionBtn);
        userPinBar.add(refreshBtn);

        north.add(adminFilterBar);
        north.add(adminActionBar);
        north.add(userPinBar);
        return north;
    }

    private JSplitPane buildMainArea() {
        UiTheme.styleTable(cardTable);
        cardTable.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        cardTable.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                onCardSelectionChanged();
            }
        });
        JScrollPane cardScroll = new JScrollPane(cardTable);
        cardScroll.setBorder(BorderFactory.createTitledBorder("Danh sách thẻ nhân viên mô phỏng"));

        UiTheme.styleTable(logTable);
        JScrollPane logScroll = new JScrollPane(logTable);
        logScroll.setBorder(BorderFactory.createTitledBorder("Nhật ký xác thực PIN & cấp thẻ gần đây"));
        logScroll.setPreferredSize(new Dimension(600, 170));

        JSplitPane leftVertical = new JSplitPane(JSplitPane.VERTICAL_SPLIT, cardScroll, logScroll);
        leftVertical.setResizeWeight(0.65);

        JPanel rightSide = new JPanel(new BorderLayout(8, 8));
        rightSide.setPreferredSize(new Dimension(280, 400));
        selectedSummaryLabel.setBorder(BorderFactory.createTitledBorder("Chi tiết thẻ đang chọn"));
        rightSide.add(selectedSummaryLabel, BorderLayout.NORTH);
        if (photoWidget != null) {
            rightSide.add(photoWidget, BorderLayout.CENTER);
        }

        JSplitPane mainSplit = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, leftVertical, rightSide);
        mainSplit.setResizeWeight(0.76);
        return mainSplit;
    }

    private void onCardSelectionChanged() {
        int row = cardTable.getSelectedRow();
        CardIssuanceService.CardSummary selected = (row >= 0 && row < visibleCards.size())
                ? visibleCards.get(row)
                : null;

        boolean hasSelection = selected != null;
        verifyPinBtn.setEnabled(hasSelection);
        changePinBtn.setEnabled(hasSelection);
        lockSessionBtn.setEnabled(hasSelection);
        lockBtn.setEnabled(adminScope && hasSelection);
        unlockBtn.setEnabled(adminScope && hasSelection);
        revokeBtn.setEnabled(adminScope && hasSelection);
        adminResetPinBtn.setEnabled(adminScope && hasSelection);

        if (selected == null) {
            selectedSummaryLabel.setText("<html><i>Không có thẻ nào phù hợp.</i></html>");
            if (photoWidget != null) {
                photoWidget.setTargetCard(null, false);
            }
            refreshLogs(null);
            return;
        }

        VirtualCard vc = selected.getCard();
        Employee emp = selected.getEmployee();
        CardSecurityProfile sec = selected.getSecurityProfile();
        String pinState = (sec != null && sec.isPinLocked())
                ? "<font color='#B91C1C'>Bị khóa (0/3)</font>"
                : (vc.isPinVerified() ? "<font color='#15803D'>Đã xác thực</font>" : "Chưa xác thực")
                        + " (" + (sec != null ? sec.getPinTriesRemaining() : 3) + "/3)";
        String cryptoState = vc.isCryptoVerified()
                ? "<font color='#15803D'>Hợp lệ</font>"
                : "Chưa xác minh";
        selectedSummaryLabel.setText("<html>"
                + "<b>Mã thẻ:</b> " + vc.getCardId() + "<br/>"
                + "<b>Nhân viên:</b> " + vc.getEmployeeId() + (emp != null ? " — " + emp.getFullName() : "") + "<br/>"
                + "<b>Đơn vị:</b> " + (emp != null ? emp.getDepartment() + " / " + emp.getPosition() : "-") + "<br/>"
                + "<b>Trạng thái thẻ:</b> " + vc.getStatus() + "<br/>"
                + "<b>Trạng thái PIN:</b> " + pinState + "<br/>"
                + "<b>AES / RSA:</b> " + cryptoState
                + "</html>");
        if (photoWidget != null) {
            photoWidget.setTargetCard(vc.getCardId(), adminScope);
        }
        refreshLogs(vc.getCardId());
    }

    private void refreshLogs(String cardId) {
        logTableModel.setRowCount(0);
        if (cardId == null) {
            return;
        }
        List<SecurityTestLog> logs = issuanceService.findSecurityLogs(cardId);
        int start = Math.max(0, logs.size() - 50);
        for (int i = logs.size() - 1; i >= start; i--) {
            SecurityTestLog log = logs.get(i);
            logTableModel.addRow(new Object[] {
                    log.getCreatedAt().format(UiTheme.DATE_TIME_FMT),
                    log.getCardId(),
                    log.getOperation().name(),
                    log.getOutcome().name(),
                    log.getDetail()
            });
        }
    }

    private void handleIssueCard() {
        List<Employee> activeEmployees = new ArrayList<>();
        for (Employee emp : employeeProvider.findAll()) {
            if (emp.isActive()) {
                activeEmployees.add(emp);
            }
        }
        if (activeEmployees.isEmpty()) {
            JOptionPane.showMessageDialog(this, "Không có nhân viên đang hoạt động để cấp thẻ.",
                    "Không thể cấp thẻ", JOptionPane.WARNING_MESSAGE);
            return;
        }

        JComboBox<EmployeeOption> empCombo = new JComboBox<>();
        for (Employee emp : activeEmployees) {
            empCombo.addItem(new EmployeeOption(emp));
        }
        JTextField cardIdField = new JTextField(issuanceService.nextAutoCardId(), 14);
        JPasswordField pinField = new JPasswordField("1234", 12);
        JPasswordField confirmPinField = new JPasswordField("1234", 12);
        JTextField photoPathField = new JTextField(18);
        photoPathField.setEditable(false);
        final Path[] chosenPhoto = new Path[1];
        JButton browsePhotoBtn = new JButton("Chọn ảnh (tùy chọn)...");
        browsePhotoBtn.addActionListener(ev -> {
            JFileChooser chooser = new JFileChooser();
            chooser.setFileFilter(new FileNameExtensionFilter("Ảnh (JPG, PNG, BMP, GIF)", "jpg", "jpeg", "png", "bmp", "gif"));
            if (chooser.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
                chosenPhoto[0] = chooser.getSelectedFile().toPath();
                photoPathField.setText(chosenPhoto[0].getFileName().toString());
            }
        });

        JPanel photoPickRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 0));
        photoPickRow.add(photoPathField);
        photoPickRow.add(browsePhotoBtn);

        boolean chipConnected = simulatorGateway != null && simulatorGateway.isConnected();
        JLabel modeHintLabel = new JLabel(chipConnected
                ? "Chế độ jcsl: sẽ cài instance AID mới, PIN, hồ sơ AES và ảnh trực tiếp lên chip."
                : "Chế độ Thẻ ảo nội bộ: chỉ lưu vào SQLite.");
        modeHintLabel.setForeground(chipConnected ? UiTheme.COLOR_ALLOW_FG : UiTheme.COLOR_NEUTRAL_FG);

        JPanel form = new JPanel(new GridLayout(0, 2, 8, 6));
        form.add(new JLabel("Nhân viên sở hữu thẻ:"));
        form.add(empCombo);
        form.add(new JLabel("Mã thẻ ảo:"));
        form.add(cardIdField);
        form.add(new JLabel("Mã PIN khởi tạo (4-8 số):"));
        form.add(pinField);
        form.add(new JLabel("Xác nhận PIN:"));
        form.add(confirmPinField);
        form.add(new JLabel("Ảnh thẻ (≤ 16 KiB):"));
        form.add(photoPickRow);

        JPanel dialogBody = new JPanel(new BorderLayout(0, 8));
        dialogBody.add(modeHintLabel, BorderLayout.NORTH);
        dialogBody.add(form, BorderLayout.CENTER);

        int choice = JOptionPane.showConfirmDialog(
                this, dialogBody, "Cấp thẻ nhân viên mô phỏng mới (US07)",
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
        if (choice != JOptionPane.OK_OPTION) {
            return;
        }

        char[] pin = pinField.getPassword();
        char[] confirm = confirmPinField.getPassword();
        try {
            if (!Arrays.equals(pin, confirm)) {
                UiTheme.setBanner(statusBanner, false, "Xác nhận mã PIN khởi tạo không khớp.");
                return;
            }
            EmployeeOption empOpt = (EmployeeOption) empCombo.getSelectedItem();
            VirtualCard created = issuanceService.issueCard(
                    empOpt.employee.getEmployeeId(),
                    cardIdField.getText(),
                    pin,
                    chosenPhoto[0]);
            onGatewayActivity.run();
            refreshData();
            selectCardInTable(created.getCardId());
            onCardsChanged.run();
            String chipNote = (simulatorGateway != null && simulatorGateway.isConnected())
                    ? " (đã cài lên chip jcsl — AID "
                            + ApduSimulatorCardGateway.formatAidHex(
                                    ApduSimulatorCardGateway.resolveAppletAid(created.getCardId()))
                            + ")"
                    : "";
            UiTheme.setBanner(statusBanner, true,
                    "Đã cấp thẻ " + created.getCardId() + " cho nhân viên " + empOpt.employee.getFullName() + chipNote + ".");
        } catch (Exception ex) {
            UiTheme.setBanner(statusBanner, false, ex.getMessage());
        } finally {
            Arrays.fill(pin, '\0');
            Arrays.fill(confirm, '\0');
        }
    }

    private void handleLifecycleChange(CardStatus targetStatus) {
        String cardId = getSelectedCardIdRaw();
        if (cardId == null) {
            return;
        }
        if (targetStatus == CardStatus.REVOKED) {
            int confirm = JOptionPane.showConfirmDialog(
                    this,
                    "Thu hồi vĩnh viễn thẻ " + cardId + "? Thẻ đã thu hồi không thể mở lại.",
                    "Xác nhận thu hồi thẻ",
                    JOptionPane.YES_NO_OPTION,
                    JOptionPane.WARNING_MESSAGE);
            if (confirm != JOptionPane.YES_OPTION) {
                return;
            }
        }
        try {
            CardLifecycleService.CardStatusSyncHook syncHook = null;
            if (simulatorGateway != null && simulatorGateway.isConnected()) {
                syncHook = (id, status) -> {
                    CardGateway.CardGatewayResult chipResult = simulatorGateway.setCardStatus(id, status);
                    onGatewayActivity.run();
                    if (!chipResult.isSuccess()) {
                        throw new IllegalStateException("Không thể đồng bộ lên jcsl: " + chipResult.getMessage());
                    }
                };
            }
            lifecycleService.changeStatus(cardId, targetStatus, syncHook);
            refreshData();
            onCardsChanged.run();
            UiTheme.setBanner(statusBanner, true,
                    "Đã cập nhật trạng thái thẻ " + cardId + " → " + targetStatus + ".");
        } catch (Exception ex) {
            UiTheme.setBanner(statusBanner, false, ex.getMessage());
        }
    }

    private void handleVerifyPin() {
        String cardId = getSelectedCardIdRaw();
        if (cardId == null) {
            return;
        }
        CardPinService.PinActionResult result = PinDialog.promptAndVerify(this, pinService, cardId, onGatewayActivity);
        if (result != null) {
            refreshData();
            onCardsChanged.run();
            UiTheme.setBanner(statusBanner, result.isSuccess(), result.getMessage());
        }
    }

    private void handleChangePin() {
        String cardId = getSelectedCardIdRaw();
        if (cardId == null) {
            return;
        }
        CardPinService.PinActionResult result = PinDialog.promptAndChangePin(this, pinService, cardId, onGatewayActivity);
        if (result != null) {
            refreshData();
            onCardsChanged.run();
            UiTheme.setBanner(statusBanner, result.isSuccess(), result.getMessage());
        }
    }

    private void handleAdminResetPin() {
        String cardId = getSelectedCardIdRaw();
        if (cardId == null) {
            return;
        }
        CardPinService.PinActionResult result = PinDialog.promptAdminResetPin(this, pinService, cardId, onGatewayActivity);
        if (result != null) {
            refreshData();
            onCardsChanged.run();
            UiTheme.setBanner(statusBanner, result.isSuccess(), result.getMessage());
        }
    }

    private void handleLockSession() {
        String cardId = getSelectedCardIdRaw();
        if (cardId == null) {
            return;
        }
        pinService.lockSession(cardId);
        refreshData();
        onCardsChanged.run();
        UiTheme.setNeutralBanner(statusBanner, "Đã khóa phiên xác thực PIN & AES/RSA của thẻ " + cardId + ".");
    }

    private void selectCardInTable(String cardId) {
        for (int i = 0; i < visibleCards.size(); i++) {
            if (cardId.equals(visibleCards.get(i).getCard().getCardId())) {
                cardTable.setRowSelectionInterval(i, i);
                return;
            }
        }
    }

    private static final class EmployeeOption {
        final Employee employee;

        EmployeeOption(Employee employee) {
            this.employee = employee;
        }

        @Override
        public String toString() {
            return employee.getEmployeeId() + " — " + employee.getFullName()
                    + " (" + employee.getDepartment() + " / " + employee.getPosition() + ")";
        }
    }
}
