package com.nhom11.smartcard.host.ui;

import com.nhom11.smartcard.host.crypto.AesCardCipher;
import com.nhom11.smartcard.host.model.CardSecurityProfile;
import com.nhom11.smartcard.host.model.CardStatus;
import com.nhom11.smartcard.host.model.Employee;
import com.nhom11.smartcard.host.model.SecurityTestLog;
import com.nhom11.smartcard.host.model.VirtualCard;
import com.nhom11.smartcard.host.provider.EmployeeProvider;
import com.nhom11.smartcard.host.provider.VirtualCardProvider;
import com.nhom11.smartcard.host.service.CardCryptoService;
import com.nhom11.smartcard.host.service.CardIssuanceService;
import com.nhom11.smartcard.host.service.CardPhotoService;
import com.nhom11.smartcard.host.service.CardPinService;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridLayout;
import java.util.Arrays;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTable;
import javax.swing.SortOrder;
import javax.swing.SwingConstants;
import javax.swing.table.DefaultTableModel;

/**
 * Dedicated Employee Portal panel combining personal 3D smart card view, PIN self-service,
 * personal AES/RSA security verification, and card-specific audit history for USER sessions.
 */
public final class UserCardPortalPanel extends JPanel {

    private final EmployeeProvider employeeProvider;
    private final VirtualCardProvider cardProvider;
    private final CardIssuanceService issuanceService;
    private final CardPinService pinService;
    private final CardCryptoService cryptoService;
    private final CardPhotoService photoService;
    private final Runnable onGatewayActivity;
    private final Runnable onStateChanged;

    private final SmartCardVisualPanel cardVisual = new SmartCardVisualPanel();
    private final JLabel cardMetaLabel = new JLabel("-");
    private final JButton verifyPinBtn = new JButton("Xác thực PIN");
    private final JButton changePinBtn = new JButton("Đổi mã PIN");
    private final JButton lockSessionBtn = new JButton("Khóa phiên");

    private final JPasswordField pinField = new JPasswordField(12);
    private final JButton verifyCryptoBtn = new JButton("Xác minh AES & RSA");
    private final JLabel inspectionLabel = new JLabel("-");
    private final JLabel decryptedLabel = new JLabel(
            "<html><i>Nhập mã PIN và nhấn 'Xác minh AES & RSA' để kiểm tra toàn vẹn thẻ cá nhân.</i></html>");

    private final DefaultTableModel logTableModel = UiTheme.readOnlyTableModel(
            "Thời điểm", "Mã thẻ", "Thao tác", "Kết quả", "Chi tiết");
    private final JTable logTable = new JTable(logTableModel);
    private final JLabel statusBanner = new JLabel("Sẵn sàng kiểm tra thẻ và bảo mật cá nhân.");
    private final CryptoFlowStripPanel cryptoFlowStrip = new CryptoFlowStripPanel();

    private String employeeId = null;
    private VirtualCard activePersonalCard = null;

    public UserCardPortalPanel(
            EmployeeProvider employeeProvider,
            VirtualCardProvider cardProvider,
            CardIssuanceService issuanceService,
            CardPinService pinService,
            CardCryptoService cryptoService,
            CardPhotoService photoService,
            Runnable onGatewayActivity,
            Runnable onStateChanged) {
        this.employeeProvider = employeeProvider;
        this.cardProvider = cardProvider;
        this.issuanceService = issuanceService;
        this.pinService = pinService;
        this.cryptoService = cryptoService;
        this.photoService = photoService;
        this.onGatewayActivity = onGatewayActivity;
        this.onStateChanged = onStateChanged;

        setLayout(new BorderLayout(12, 10));
        setBackground(UiTheme.APP_BG);
        setBorder(BorderFactory.createEmptyBorder(10, 14, 10, 14));

        statusBanner.setFont(statusBanner.getFont().deriveFont(Font.BOLD, 13f));
        UiTheme.setNeutralBanner(statusBanner, "Quản lý thẻ cá nhân, mã PIN và xác minh bảo mật AES/RSA.");
        add(statusBanner, BorderLayout.NORTH);

        JPanel pageBody = new JPanel(new BorderLayout(0, 12));
        pageBody.setBackground(UiTheme.APP_BG);
        pageBody.add(buildTopWorkspace(), BorderLayout.NORTH);
        pageBody.add(buildHistoryCard(), BorderLayout.CENTER);
        add(UiTheme.wrapScrollablePage(pageBody), BorderLayout.CENTER);

        refreshData();
    }

    /** Binds the portal strictly to a single employee's cards and security profile. */
    public void setEmployeeScope(String employeeId) {
        this.employeeId = (employeeId == null || employeeId.isBlank()) ? null : employeeId.trim();
        pinField.setText("");
        cryptoFlowStrip.reset();
        decryptedLabel.setText(
                "<html><i>Nhập mã PIN và nhấn 'Xác minh AES & RSA' để kiểm tra toàn vẹn thẻ cá nhân.</i></html>");
        refreshData();
    }

    /** Returns the employee's preferred card ID (ACTIVE > LOCKED > REVOKED). */
    public String getSelectedCardId() {
        return activePersonalCard == null ? null : activePersonalCard.getCardId();
    }

    /** Reloads personal card preview, PIN tries, cryptographic inspection, and personal security logs. */
    public void refreshData() {
        activePersonalCard = resolvePersonalCard();

        if (employeeId == null) {
            setControlsEnabled(false);
            cardVisual.setCard(null, null, (byte[]) null);
            cardMetaLabel.setText("<html><i>Tài khoản chưa gắn mã nhân viên. Liên hệ Quản trị viên để gán trong mục Tài khoản.</i></html>");
            inspectionLabel.setText("<html><i>Chưa có dữ liệu thẻ.</i></html>");
            logTableModel.setRowCount(0);
            UiTheme.setBanner(statusBanner, false,
                    "Tài khoản chưa gắn mã nhân viên — chưa thể quản lý thẻ cá nhân.");
            return;
        }

        Employee emp = employeeProvider.findById(employeeId).orElse(null);
        if (activePersonalCard == null) {
            setControlsEnabled(false);
            cardVisual.setCard(emp, null, (byte[]) null);
            cardMetaLabel.setText("<html><b>Nhân viên:</b> " + employeeId
                    + "<br/><i>Chưa được cấp thẻ thông minh.</i></html>");
            inspectionLabel.setText("<html><i>Nhân viên chưa có thẻ gắn kết.</i></html>");
            logTableModel.setRowCount(0);
            UiTheme.setBanner(statusBanner, false,
                    "Nhân viên " + employeeId + " chưa được cấp thẻ thông minh.");
            return;
        }

        String cardId = activePersonalCard.getCardId();
        cardVisual.setCard(emp, activePersonalCard, photoService);

        boolean activeStatus = activePersonalCard.getStatus() == CardStatus.ACTIVE;
        int tries = pinService.getTriesRemaining(cardId);
        boolean pinLocked = pinService.isPinLocked(cardId);
        setControlsEnabled(activeStatus && !pinLocked);
        lockSessionBtn.setEnabled(activePersonalCard.isPinVerified() || activePersonalCard.isCryptoVerified());

        String statusColor = activeStatus ? "#15803D" : "#B91C1C";
        String pinState = pinLocked
                ? "<font color='#B91C1C'>Bị khóa (0/3)</font>"
                : (activePersonalCard.isPinVerified()
                        ? "<font color='#15803D'>Đã xác thực (" + tries + "/3)</font>"
                        : "Chưa xác thực (" + tries + "/3)");
        String cryptoState = activePersonalCard.isCryptoVerified()
                ? "<font color='#15803D'>Hợp lệ (AES + RSA)</font>"
                : "<font color='#B45309'>Chưa xác minh</font>";

        cardMetaLabel.setText("<html>"
                + "<b>Mã thẻ:</b> " + cardId
                + " · <b>Trạng thái:</b> <font color='" + statusColor + "'>" + activePersonalCard.getStatus() + "</font><br/>"
                + "<b>PIN:</b> " + pinState + " · <b>AES/RSA:</b> " + cryptoState
                + "</html>");

        var inspOpt = cryptoService.inspectCard(cardId);
        if (inspOpt.isEmpty()) {
            inspectionLabel.setText("<html><i>Thẻ " + cardId + " chưa khởi tạo hồ sơ mật mã.</i></html>");
        } else {
            CardCryptoService.CryptoInspectionView v = inspOpt.get();
            inspectionLabel.setText("<html>"
                    + "<b>RSA SHA-256 Fingerprint:</b> <code>" + v.getRsaFingerprint() + "</code><br/>"
                    + "<b>RSA Public Key:</b> <code>" + v.getRsaPublicKeyPreview() + "</code><br/>"
                    + "<b>AES-GCM IV:</b> <code>" + v.getProfileIvB64() + "</code><br/>"
                    + "<b>AES Ciphertext:</b> <code>" + v.getEncryptedProfilePreview() + "</code>"
                    + "</html>");
        }

        logTableModel.setRowCount(0);
        List<SecurityTestLog> logs = cryptoService.findLogs(cardId);
        int start = Math.max(0, logs.size() - 40);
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

        if (activePersonalCard.getStatus() == CardStatus.REVOKED) {
            UiTheme.setBanner(statusBanner, false, "Thẻ " + cardId + " đã bị thu hồi (REVOKED).");
        } else if (activePersonalCard.getStatus() == CardStatus.LOCKED || pinLocked) {
            UiTheme.setBanner(statusBanner, false, "Thẻ hoặc mã PIN đang bị khóa — liên hệ Quản trị viên để mở khóa.");
        } else {
            UiTheme.setNeutralBanner(statusBanner, "Thẻ cá nhân " + cardId + " sẵn sàng. Hãy xác thực PIN và kiểm tra AES/RSA.");
        }
    }

    private JPanel buildTopWorkspace() {
        JPanel top = new JPanel(new BorderLayout(14, 0));
        top.setOpaque(false);

        // Left: Personal 3D Smart Card + PIN actions
        JPanel leftCard = UiTheme.createCardPanel(new BorderLayout(0, 8));
        leftCard.setPreferredSize(new Dimension(380, 330));
        leftCard.add(UiTheme.createCardPreviewHeader("Thẻ thông minh của tôi", cardVisual), BorderLayout.NORTH);

        JPanel centerStack = new JPanel(new BorderLayout(0, 8));
        centerStack.setOpaque(false);
        centerStack.add(cardVisual, BorderLayout.CENTER);
        cardMetaLabel.setBorder(BorderFactory.createEmptyBorder(4, 2, 2, 2));
        centerStack.add(cardMetaLabel, BorderLayout.SOUTH);
        leftCard.add(centerStack, BorderLayout.CENTER);

        JPanel pinButtons = new JPanel(new GridLayout(1, 3, 8, 0));
        pinButtons.setOpaque(false);
        UiTheme.stylePrimaryButton(verifyPinBtn);
        UiTheme.styleSecondaryButton(changePinBtn);
        UiTheme.styleWarningButton(lockSessionBtn);
        verifyPinBtn.addActionListener(e -> handleVerifyPin());
        changePinBtn.addActionListener(e -> handleChangePin());
        lockSessionBtn.addActionListener(e -> handleLockSession());
        pinButtons.add(verifyPinBtn);
        pinButtons.add(changePinBtn);
        pinButtons.add(lockSessionBtn);
        leftCard.add(pinButtons, BorderLayout.SOUTH);

        // Right: Personal AES-128 & RSA Challenge-Response center
        JPanel rightCard = UiTheme.createCardPanel(new BorderLayout(0, 10));
        rightCard.add(UiTheme.createSectionHeader(
                "Bảo mật thẻ cá nhân (AES-128 & RSA)",
                "Kiểm tra toàn vẹn dữ liệu hồ sơ mã hóa và chữ ký chống giả mạo trên thẻ của bạn"),
                BorderLayout.NORTH);

        JPanel rightBody = new JPanel(new BorderLayout(0, 10));
        rightBody.setOpaque(false);

        JPanel verifyBar = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 2));
        verifyBar.setOpaque(false);
        UiTheme.styleField(pinField, 140);
        pinField.putClientProperty("JTextField.placeholderText", "Mã PIN thẻ...");
        pinField.putClientProperty("FlatLaf.style", "showRevealButton: true");
        UiTheme.styleSuccessButton(verifyCryptoBtn);
        verifyCryptoBtn.addActionListener(e -> handleVerifyCrypto());
        pinField.addActionListener(e -> handleVerifyCrypto());

        verifyBar.add(new JLabel("PIN mở khóa:"));
        verifyBar.add(pinField);
        verifyBar.add(verifyCryptoBtn);
        JPanel rightTop = new JPanel(new BorderLayout(0, 8));
        rightTop.setOpaque(false);
        rightTop.add(verifyBar, BorderLayout.NORTH);
        rightTop.add(cryptoFlowStrip, BorderLayout.CENTER);
        rightBody.add(rightTop, BorderLayout.NORTH);

        JPanel infoGrid = new JPanel(new GridLayout(2, 1, 0, 8));
        infoGrid.setOpaque(false);

        JPanel inspSub = createSubBox("Thông số mật mã lưu trên thẻ", inspectionLabel);
        JPanel decSub = createSubBox("Kết quả giải mã & Chữ ký RSA Challenge-Response", decryptedLabel);
        infoGrid.add(inspSub);
        infoGrid.add(decSub);
        rightBody.add(infoGrid, BorderLayout.CENTER);

        rightCard.add(rightBody, BorderLayout.CENTER);

        top.add(leftCard, BorderLayout.WEST);
        top.add(rightCard, BorderLayout.CENTER);
        return top;
    }

    private static JPanel createSubBox(String title, JLabel contentLabel) {
        JPanel box = new JPanel(new BorderLayout(0, 4)) {
            @Override
            protected void paintComponent(java.awt.Graphics g) {
                java.awt.Graphics2D g2 = (java.awt.Graphics2D) g.create();
                g2.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(UiTheme.ZEBRA_ROW);
                g2.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 10, 10);
                g2.setColor(UiTheme.CARD_BORDER);
                g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 10, 10);
                g2.dispose();
            }
        };
        box.setOpaque(false);
        box.setBorder(BorderFactory.createEmptyBorder(8, 10, 8, 10));
        JLabel hdr = new JLabel(title);
        hdr.setFont(hdr.getFont().deriveFont(Font.BOLD, 12f));
        hdr.setForeground(UiTheme.TEXT_PRIMARY);
        box.add(hdr, BorderLayout.NORTH);

        contentLabel.setVerticalAlignment(SwingConstants.TOP);
        JScrollPane scroll = new JScrollPane(contentLabel);
        scroll.setBorder(null);
        scroll.setOpaque(false);
        scroll.getViewport().setOpaque(false);
        box.add(scroll, BorderLayout.CENTER);
        return box;
    }

    private JPanel buildHistoryCard() {
        UiTheme.styleTable(logTable);
        UiTheme.enableTableSorting(logTable, 0, SortOrder.DESCENDING, "Chi tiết");
        UiTheme.applyColumnWidths(logTable, 140, 88, 130, 96, 420);
        JPanel card = UiTheme.createCardPanel(new BorderLayout(0, 6));
        card.add(UiTheme.createSectionHeader(
                "Nhật ký PIN & Bảo mật thẻ cá nhân",
                "Lịch sử xác thực PIN, đổi PIN và kiểm tra AES/RSA của riêng thẻ nhân viên"),
                BorderLayout.NORTH);
        JScrollPane scroll = UiTheme.createTableScrollPane(logTable, 10);
        card.add(scroll, BorderLayout.CENTER);
        return card;
    }

    private VirtualCard resolvePersonalCard() {
        if (employeeId == null) {
            return null;
        }
        return issuanceService.findPreferredCardForEmployee(employeeId).orElse(null);
    }

    private void setControlsEnabled(boolean enabled) {
        verifyPinBtn.setEnabled(enabled);
        changePinBtn.setEnabled(enabled);
        pinField.setEnabled(enabled);
        verifyCryptoBtn.setEnabled(enabled);
        if (!enabled) {
            lockSessionBtn.setEnabled(false);
        }
    }

    private void handleVerifyPin() {
        if (activePersonalCard == null) {
            return;
        }
        var res = PinDialog.promptAndVerify(this, pinService, activePersonalCard.getCardId(), onGatewayActivity);
        refreshData();
        if (res != null) {
            UiTheme.setBanner(statusBanner, res.isSuccess(), res.getMessage());
            onStateChanged.run();
        }
    }

    private void handleChangePin() {
        if (activePersonalCard == null) {
            return;
        }
        var res = PinDialog.promptAndChangePin(this, pinService, activePersonalCard.getCardId(), onGatewayActivity);
        refreshData();
        if (res != null) {
            UiTheme.setBanner(statusBanner, res.isSuccess(), res.getMessage());
            onStateChanged.run();
        }
    }

    private void handleLockSession() {
        if (activePersonalCard == null) {
            return;
        }
        pinService.lockSession(activePersonalCard.getCardId());
        if (onGatewayActivity != null) {
            onGatewayActivity.run();
        }
        cryptoFlowStrip.reset();
        refreshData();
        UiTheme.setNeutralBanner(statusBanner, "Đã khóa phiên xác thực thẻ " + activePersonalCard.getCardId() + ".");
        ToastManager.show(this, ToastManager.Type.INFO, "Đã khóa phiên thẻ",
                "Phiên xác thực của thẻ " + activePersonalCard.getCardId() + " đã được khóa an toàn.");
        onStateChanged.run();
    }

    private void handleVerifyCrypto() {
        if (activePersonalCard == null) {
            return;
        }
        char[] pin = pinField.getPassword();
        try {
            CardCryptoService.CryptoVerificationResult res =
                    cryptoService.verifyCardSecurity(activePersonalCard.getCardId(), pin);
            cryptoFlowStrip.animateFromResult(res);
            ToastManager.show(
                    this,
                    res.isSuccess() ? ToastManager.Type.SUCCESS : ToastManager.Type.ERROR,
                    res.isSuccess() ? "Xác minh bảo mật thành công" : "Xác minh bảo mật thất bại",
                    res.getMessage());
            if (res.isSuccess()) {
                AesCardCipher.CardProfilePayload p = res.getDecryptedPayload();
                String modePill = res.isVerifiedOnChip()
                        ? "<span style='background:#DCFCE7;color:#15803D;padding:2px 6px;'><b>THỰC THI TRỰC TIẾP TRÊN CHIP JCSL</b></span>"
                        : "<span style='background:#EFF6FF;color:#1D4ED8;padding:2px 6px;'><b>CHẾ ĐỘ THẺ ẢO NỘI BỘ</b></span>";
                String chipCtLine = (res.getChipCiphertextPreview() != null && !"-".equals(res.getChipCiphertextPreview()))
                        ? "<b>Ciphertext AES trên Chip:</b> <code>" + res.getChipCiphertextPreview() + "</code><br/>"
                        : "";
                decryptedLabel.setText("<html>"
                        + modePill + "<br/>"
                        + "<b>Hồ sơ giải mã:</b> " + p.getEmployeeId() + " — " + p.getFullName()
                        + " (" + p.getDepartment() + " / " + p.getPosition() + ")<br/>"
                        + chipCtLine
                        + "<b>Challenge Nonce:</b> <code>" + res.getChallengeHex() + "</code><br/>"
                        + "<b>RSA Signature:</b> <code>" + res.getSignatureHex() + "</code>"
                        + "</html>");
                UiTheme.setBanner(statusBanner, true, res.getMessage());
            } else {
                decryptedLabel.setText("<html><font color='#B91C1C'><b>" + res.getMessage() + "</b></font></html>");
                UiTheme.setBanner(statusBanner, false, res.getMessage());
            }
            if (onGatewayActivity != null) {
                onGatewayActivity.run();
            }
            refreshData();
            onStateChanged.run();
        } finally {
            Arrays.fill(pin, '\0');
            pinField.setText("");
        }
    }
}
