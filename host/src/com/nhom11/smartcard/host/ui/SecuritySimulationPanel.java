package com.nhom11.smartcard.host.ui;

import com.nhom11.smartcard.host.crypto.AesCardCipher;
import com.nhom11.smartcard.host.model.Employee;
import com.nhom11.smartcard.host.model.SecurityTestLog;
import com.nhom11.smartcard.host.model.VirtualCard;
import com.nhom11.smartcard.host.provider.EmployeeProvider;
import com.nhom11.smartcard.host.provider.VirtualCardProvider;
import com.nhom11.smartcard.host.service.CardCryptoService;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.ArrayList;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.SortOrder;
import javax.swing.table.DefaultTableModel;

/**
 * Swing panel for US09: AES-GCM payload encryption/verification, RSA-2048 challenge-response,
 * and interactive forgery/tamper simulation scenarios.
 */
public final class SecuritySimulationPanel extends JPanel {

    private final EmployeeProvider employeeProvider;
    private final VirtualCardProvider cardProvider;
    private final CardCryptoService cryptoService;
    private final Runnable onSecurityStateChanged;

    private final SearchableSelector<CardOption> cardCombo = new SearchableSelector<>(
            opt -> opt.card.getCardId(),
            CardOption::toString,
            260);
    private final JPasswordField pinField = new JPasswordField(10);
    private final JPanel adminToolsPanel = new JPanel(UiTheme.createWrapLayout(FlowLayout.LEFT, 8, 4));

    private final JLabel inspectionLabel = new JLabel("-");
    private final JLabel decryptedLabel = new JLabel("<html><i>Chưa giải mã — nhấn 'Xác minh AES & RSA' để kiểm tra.</i></html>");
    private final DefaultTableModel logTableModel = UiTheme.readOnlyTableModel(
            "Thời điểm", "Mã thẻ", "Thao tác", "Kết quả", "Chi tiết");
    private final JTable logTable = new JTable(logTableModel);
    private final JLabel statusBanner = new JLabel("Chọn thẻ, nhập PIN đã xác thực và nhấn 'Xác minh AES & RSA'.");
    private final CryptoFlowStripPanel cryptoFlowStrip = new CryptoFlowStripPanel();

    private boolean adminScope = true;
    private String restrictedEmployeeId = null;
    private String lastInspectedCardId = null;

    public SecuritySimulationPanel(
            EmployeeProvider employeeProvider,
            VirtualCardProvider cardProvider,
            CardCryptoService cryptoService,
            Runnable onSecurityStateChanged) {
        this.employeeProvider = employeeProvider;
        this.cardProvider = cardProvider;
        this.cryptoService = cryptoService;
        this.onSecurityStateChanged = onSecurityStateChanged;

        setLayout(new BorderLayout(10, 10));
        setBackground(UiTheme.APP_BG);
        setBorder(BorderFactory.createEmptyBorder(10, 12, 10, 12));

        statusBanner.setFont(statusBanner.getFont().deriveFont(Font.BOLD, 13f));
        UiTheme.setNeutralBanner(statusBanner, "Chọn thẻ, nhập PIN và nhấn 'Xác minh AES & RSA'.");
        add(statusBanner, BorderLayout.NORTH);

        JPanel pageBody = new JPanel(new BorderLayout(0, 10));
        pageBody.setBackground(UiTheme.APP_BG);
        pageBody.add(buildControlPanel(), BorderLayout.NORTH);
        pageBody.add(buildCenterArea(), BorderLayout.CENTER);
        add(UiTheme.wrapScrollablePage(pageBody), BorderLayout.CENTER);

        refreshData();
    }

    /** Restricts visible cards and hides tamper/admin controls for non-admin sessions. */
    public void setScope(boolean admin, String employeeId) {
        this.adminScope = admin;
        this.restrictedEmployeeId = admin ? null : employeeId;
        cardCombo.setSearchable(admin);
        adminToolsPanel.setVisible(admin);
        pinField.setText("");
        if (!admin && employeeId == null) {
            UiTheme.setBanner(statusBanner, false,
                    "Tài khoản chưa gắn mã nhân viên — liên hệ quản trị viên để gán trong tab Tài khoản.");
        } else {
            UiTheme.setNeutralBanner(statusBanner,
                    admin ? "Quản trị viên: có thể xác minh AES/RSA hoặc chạy các kịch bản mô phỏng giả mạo."
                            : "Người dùng: nhập PIN để xác minh toàn vẹn AES & chữ ký RSA của thẻ cá nhân.");
        }
        refreshData();
    }

    /** Reloads card selector, cryptographic inspection, and audit logs. */
    public void refreshData() {
        CardOption prev = cardCombo.getSelectedItem();
        String prevId = prev == null ? null : prev.card.getCardId();

        List<CardOption> options = new ArrayList<>();
        for (VirtualCard vc : cardProvider.findAll()) {
            if (!adminScope && (restrictedEmployeeId == null || !restrictedEmployeeId.equals(vc.getEmployeeId()))) {
                continue;
            }
            Employee emp = employeeProvider.findById(vc.getEmployeeId()).orElse(null);
            options.add(new CardOption(vc, emp));
        }
        cardCombo.setItems(options);
        if (prevId != null) {
            cardCombo.selectByPredicate(opt -> prevId.equals(opt.card.getCardId()));
        }
        updateInspectionView();
    }

    private JPanel buildControlPanel() {
        JPanel card = UiTheme.createCardPanel(new BorderLayout(0, 6));
        card.setBorder(BorderFactory.createEmptyBorder(10, 14, 10, 14));
        card.add(UiTheme.createSectionHeader("Bảo mật thẻ AES-128 & RSA-1024", null), BorderLayout.NORTH);

        JPanel wrapper = new JPanel();
        wrapper.setLayout(new BoxLayout(wrapper, BoxLayout.Y_AXIS));
        wrapper.setOpaque(false);

        UiTheme.styleField(pinField, 120);

        JPanel row1 = new JPanel(new GridBagLayout());
        row1.setOpaque(false);
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(4, 6, 4, 6);
        gbc.anchor = GridBagConstraints.WEST;

        gbc.gridx = 0;
        gbc.gridy = 0;
        row1.add(new JLabel("Thẻ nhân viên:"), gbc);

        gbc.gridx = 1;
        gbc.fill = GridBagConstraints.HORIZONTAL;
        gbc.weightx = 1.0;
        cardCombo.addSelectionListener(this::updateInspectionView);
        row1.add(cardCombo, gbc);

        gbc.gridx = 2;
        gbc.fill = GridBagConstraints.NONE;
        gbc.weightx = 0.0;
        row1.add(new JLabel("PIN mở khóa AES/RSA:"), gbc);

        gbc.gridx = 3;
        row1.add(pinField, gbc);

        JButton verifyBtn = new JButton("Xác minh AES & RSA");
        UiTheme.stylePrimaryButton(verifyBtn);
        verifyBtn.addActionListener(e -> handleVerifyCrypto());
        gbc.gridx = 4;
        row1.add(verifyBtn, gbc);

        JButton syncBtn = new JButton("Đồng bộ / Khôi phục AES");
        UiTheme.styleSuccessButton(syncBtn);
        syncBtn.setToolTipText("Mã hóa lại hồ sơ nhân viên hiện tại lên thẻ bằng khóa AES (cần PIN)");
        syncBtn.addActionListener(e -> handleSyncOrRestoreAes());

        JButton rsaForgeryBtn = new JButton("Thử giả mạo RSA (Clone)");
        UiTheme.styleWarningButton(rsaForgeryBtn);
        rsaForgeryBtn.addActionListener(e -> handleRsaForgeryDemo());

        JButton aesTamperBtn = new JButton("Thử sửa 1 bit AES");
        UiTheme.styleDangerButton(aesTamperBtn);
        aesTamperBtn.addActionListener(e -> handleAesTamperDemo());

        JButton swapAttackBtn = new JButton("Thử tráo bản mã thẻ khác");
        UiTheme.styleDangerButton(swapAttackBtn);
        swapAttackBtn.addActionListener(e -> handleCrossCardSwapDemo());

        adminToolsPanel.setOpaque(false);
        adminToolsPanel.add(new JLabel("Kịch bản kiểm thử (Admin):"));
        // Increasing danger order left -> right: Safe Restore -> Warning -> Danger
        adminToolsPanel.add(syncBtn);
        adminToolsPanel.add(rsaForgeryBtn);
        adminToolsPanel.add(aesTamperBtn);
        adminToolsPanel.add(swapAttackBtn);

        wrapper.add(row1);
        wrapper.add(adminToolsPanel);
        card.add(wrapper, BorderLayout.CENTER);
        return card;
    }

    private JPanel buildCenterArea() {
        JPanel stack = new JPanel(new BorderLayout(0, 10));
        stack.setOpaque(false);

        JPanel topDetails = new JPanel(new GridLayout(1, 2, 12, 0));
        topDetails.setOpaque(false);

        JPanel inspCard = UiTheme.createCardPanel(new BorderLayout(0, 4));
        inspCard.add(UiTheme.createSectionHeader(
                "Dữ liệu mã hóa lưu trên Chip / Thẻ",
                "Ciphertext AES & Public Key RSA đã đăng ký"), BorderLayout.NORTH);
        inspectionLabel.setVerticalAlignment(javax.swing.SwingConstants.TOP);
        JScrollPane inspScroll = new JScrollPane(inspectionLabel);
        inspScroll.setBorder(null);
        inspScroll.setOpaque(false);
        inspScroll.getViewport().setOpaque(false);
        inspCard.add(inspScroll, BorderLayout.CENTER);

        JPanel decCard = UiTheme.createCardPanel(new BorderLayout(0, 4));
        decCard.add(UiTheme.createSectionHeader(
                "Giải mã Plaintext & Xác thực RSA Challenge-Response",
                "Đối chiếu chữ ký RSA và dữ liệu giải mã sau khi xác thực PIN"), BorderLayout.NORTH);
        decryptedLabel.setVerticalAlignment(javax.swing.SwingConstants.TOP);
        JScrollPane decScroll = new JScrollPane(decryptedLabel);
        decScroll.setBorder(null);
        decScroll.setOpaque(false);
        decScroll.getViewport().setOpaque(false);
        decCard.add(decScroll, BorderLayout.CENTER);

        topDetails.add(inspCard);
        topDetails.add(decCard);
        topDetails.setPreferredSize(new Dimension(900, 152));

        UiTheme.styleTable(logTable);
        UiTheme.enableTableSorting(logTable, 0, SortOrder.DESCENDING, "Chi tiết");
        UiTheme.applyColumnWidths(logTable, 140, 88, 130, 96, 440);
        JPanel logCard = UiTheme.createCardPanel(new BorderLayout(0, 6));
        logCard.add(UiTheme.createSectionHeader("Nhật ký kiểm tra bảo mật AES/RSA & phát hiện giả mạo", null), BorderLayout.NORTH);
        JScrollPane logScroll = UiTheme.createTableScrollPane(logTable, 10);
        logCard.add(logScroll, BorderLayout.CENTER);

        stack.add(centerTopWithPipeline(topDetails), BorderLayout.NORTH);
        stack.add(logCard, BorderLayout.CENTER);
        return stack;
    }

    private JPanel centerTopWithPipeline(JPanel topDetails) {
        JPanel flowCard = UiTheme.createCardPanel(new BorderLayout(0, 4));
        flowCard.setBorder(BorderFactory.createEmptyBorder(10, 14, 8, 14));
        flowCard.add(cryptoFlowStrip, BorderLayout.CENTER);

        JPanel wrapper = new JPanel(new BorderLayout(0, 10));
        wrapper.setOpaque(false);
        wrapper.add(flowCard, BorderLayout.NORTH);
        wrapper.add(topDetails, BorderLayout.CENTER);
        return wrapper;
    }

    private void updateInspectionView() {
        CardOption opt = (CardOption) cardCombo.getSelectedItem();
        if (opt == null) {
            lastInspectedCardId = null;
            cryptoFlowStrip.reset();
            inspectionLabel.setText("<html><i>Không có thẻ khả dụng.</i></html>");
            logTableModel.setRowCount(0);
            return;
        }
        String cardId = opt.card.getCardId();
        if (!cardId.equals(lastInspectedCardId)) {
            lastInspectedCardId = cardId;
            cryptoFlowStrip.reset();
        }
        var viewOpt = cryptoService.inspectCard(cardId);
        if (viewOpt.isEmpty()) {
            inspectionLabel.setText("<html><i>Thẻ " + cardId + " chưa có hồ sơ bảo mật.</i></html>");
        } else {
            CardCryptoService.CryptoInspectionView v = viewOpt.get();
            String pinText = v.isPinVerified() ? "<font color='#15803D'>Đã xác thực</font>" : "Chưa xác thực";
            String cryptoText = v.isCryptoVerified()
                    ? "<font color='#15803D'>Hợp lệ (AES + RSA)</font>"
                    : "<font color='#B91C1C'>Chưa xác minh / Không hợp lệ</font>";
            inspectionLabel.setText("<html>"
                    + "<b>Mã thẻ:</b> " + v.getCardId() + " (" + v.getCardStatus() + ")<br/>"
                    + "<b>PIN:</b> " + pinText + " · <b>AES/RSA:</b> " + cryptoText + "<br/>"
                    + "<b>RSA SHA-256 Fingerprint:</b> <code>" + v.getRsaFingerprint() + "</code><br/>"
                    + "<b>RSA Public Key:</b> <code>" + v.getRsaPublicKeyPreview() + "</code><br/>"
                    + "<b>AES-GCM IV:</b> <code>" + v.getProfileIvB64() + "</code><br/>"
                    + "<b>AES Ciphertext:</b> <code>" + v.getEncryptedProfilePreview() + "</code>"
                    + "</html>");
        }

        logTableModel.setRowCount(0);
        List<SecurityTestLog> logs = cryptoService.findLogs(cardId);
        int start = Math.max(0, logs.size() - 60);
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

    private void handleVerifyCrypto() {
        CardOption opt = (CardOption) cardCombo.getSelectedItem();
        if (opt == null) {
            return;
        }
        char[] pin = pinField.getPassword();
        try {
            CardCryptoService.CryptoVerificationResult res = cryptoService.verifyCardSecurity(
                    opt.card.getCardId(), pin);
            renderResult(res);
            updateInspectionView();
            onSecurityStateChanged.run();
        } finally {
            Arrays.fill(pin, '\0');
        }
    }

    private void handleSyncOrRestoreAes() {
        CardOption opt = (CardOption) cardCombo.getSelectedItem();
        if (opt == null) {
            return;
        }
        char[] pin = pinField.getPassword();
        try {
            CardCryptoService.CryptoVerificationResult res = cryptoService.syncCardProfileWithEmployee(
                    opt.card.getCardId(), pin);
            renderResult(res);
            updateInspectionView();
            onSecurityStateChanged.run();
        } finally {
            Arrays.fill(pin, '\0');
        }
    }

    private void handleRsaForgeryDemo() {
        CardOption opt = (CardOption) cardCombo.getSelectedItem();
        if (opt == null) {
            return;
        }
        CardCryptoService.CryptoVerificationResult res = cryptoService.simulateRsaForgeryAttack(opt.card.getCardId());
        renderResult(res);
        updateInspectionView();
        onSecurityStateChanged.run();
    }

    private void handleAesTamperDemo() {
        CardOption opt = (CardOption) cardCombo.getSelectedItem();
        if (opt == null) {
            return;
        }
        CardCryptoService.CryptoVerificationResult res = cryptoService.simulateAesTamperAttack(opt.card.getCardId());
        renderResult(res);
        updateInspectionView();
        onSecurityStateChanged.run();
    }

    private void handleCrossCardSwapDemo() {
        CardOption targetOpt = (CardOption) cardCombo.getSelectedItem();
        if (targetOpt == null) {
            return;
        }
        List<String> otherCards = new ArrayList<>();
        for (VirtualCard vc : cardProvider.findAll()) {
            if (!vc.getCardId().equals(targetOpt.card.getCardId())) {
                otherCards.add(vc.getCardId());
            }
        }
        if (otherCards.isEmpty()) {
            UiTheme.setBanner(statusBanner, false, "Cần tối thiểu 2 thẻ để mô phỏng tráo bản mã.");
            return;
        }
        Object chosen = JOptionPane.showInputDialog(
                this,
                "Chọn thẻ nguồn để lấy trộm bản mã AES đưa vào thẻ đích " + targetOpt.card.getCardId() + ":",
                "Mô phỏng tráo dữ liệu giữa 2 thẻ",
                JOptionPane.PLAIN_MESSAGE,
                null,
                otherCards.toArray(),
                otherCards.get(0));
        if (chosen == null) {
            return;
        }
        char[] pin = pinField.getPassword();
        try {
            CardCryptoService.CryptoVerificationResult res = cryptoService.simulateCrossCardSwapAttack(
                    chosen.toString(), targetOpt.card.getCardId(), pin);
            renderResult(res);
            updateInspectionView();
            onSecurityStateChanged.run();
        } finally {
            Arrays.fill(pin, '\0');
        }
    }

    private void renderResult(CardCryptoService.CryptoVerificationResult res) {
        cryptoFlowStrip.animateFromResult(res);
        ToastManager.show(
                this,
                res.isSuccess() ? ToastManager.Type.SUCCESS : ToastManager.Type.ERROR,
                res.isSuccess() ? "Xác minh AES/RSA thành công" : "Cảnh báo bảo mật thẻ",
                res.getMessage());
        if (res.isSuccess()) {
            AesCardCipher.CardProfilePayload p = res.getDecryptedPayload();
            String modePill = res.isVerifiedOnChip()
                    ? "<span style='background:#DCFCE7;color:#15803D;padding:2px 6px;'><b>THỰC THI TRỰC TIẾP TRÊN CHIP JCSL</b></span>"
                    : "<span style='background:#EFF6FF;color:#1D4ED8;padding:2px 6px;'><b>CHẾ ĐỘ THẺ ẢO NỘI BỘ</b></span>";
            String chipCtLine = (res.getChipCiphertextPreview() != null && !"-".equals(res.getChipCiphertextPreview()))
                    ? "<b>Ciphertext AES trên Chip:</b> <code>" + res.getChipCiphertextPreview() + "</code><br/>"
                    : "";
            String syncWarning = res.isProfileOutOfSync()
                    ? "<br/><font color='#B45309'><b>Cảnh báo đồng bộ:</b> Hồ sơ nhân sự (US05) đã thay đổi sau lần mã hóa gần nhất.</font>"
                    : "";
            decryptedLabel.setText("<html>"
                    + modePill + "<br/>"
                    + "<b>Hồ sơ giải mã AES:</b> " + p.getEmployeeId() + " — " + p.getFullName()
                    + " (" + p.getDepartment() + " / " + p.getPosition() + ")<br/>"
                    + chipCtLine
                    + "<b>Challenge Nonce:</b> <code>" + res.getChallengeHex() + "</code><br/>"
                    + "<b>RSA Signature:</b> <code>" + res.getSignatureHex() + "</code>"
                    + syncWarning
                    + "</html>");
            UiTheme.setBanner(statusBanner, true, res.getMessage());
        } else if (res.isForgeryDetected()) {
            decryptedLabel.setText("<html>"
                    + "<font color='#B91C1C'><b>CẢNH BÁO GIẢ MẠO / SAI LỆCH DỮ LIỆU</b></font><br/>"
                    + res.getMessage()
                    + "</html>");
            UiTheme.setBanner(statusBanner, false, res.getMessage());
        } else {
            decryptedLabel.setText("<html><i>" + res.getMessage() + "</i></html>");
            UiTheme.setBanner(statusBanner, false, res.getMessage());
        }
    }

    private static final class CardOption {
        final VirtualCard card;
        final Employee employee;

        CardOption(VirtualCard card, Employee employee) {
            this.card = card;
            this.employee = employee;
        }

        @Override
        public String toString() {
            String owner = employee == null ? card.getEmployeeId() : employee.getFullName();
            return card.getCardId() + " — " + owner + " [" + card.getStatus() + "]";
        }
    }
}
