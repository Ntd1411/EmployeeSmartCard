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
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridLayout;
import java.awt.RenderingHints;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JCheckBox;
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
import javax.swing.SortOrder;
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.swing.table.DefaultTableModel;

/**
 * Swing panel covering virtual card issuance, lifecycle management, and PIN verification & change.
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
    private final JCheckBox showRevokedBox = new JCheckBox("Hiện thẻ đã thu hồi", false);
    private final JPanel adminFilterBar = new JPanel(UiTheme.createWrapLayout(FlowLayout.LEFT, 8, 4));
    private final JPanel adminActionBar = new JPanel(UiTheme.createWrapLayout(FlowLayout.LEFT, 8, 4));
    private final JButton issueBtn = new JButton("Cấp thẻ mới");
    private final JButton lockBtn = new JButton("Khóa thẻ");
    private final JButton unlockBtn = new JButton("Mở khóa thẻ");
    private final JButton revokeBtn = new JButton("Thu hồi thẻ");
    private final JButton deleteCardBtn = new JButton("Xóa thẻ đã thu hồi");
    private final JButton adminResetPinBtn = new JButton("Đặt lại PIN (Admin)");

    private final JButton verifyPinBtn = new JButton("Xác thực PIN");
    private final JButton changePinBtn = new JButton("Đổi mã PIN");
    private final JButton lockSessionBtn = new JButton("Khóa phiên thẻ");

    private final DefaultTableModel cardTableModel = UiTheme.readOnlyTableModel(
            "Mã thẻ", "Nhân viên", "Trạng thái", "PIN", "AES/RSA", "Ngày cấp");
    private final JTable cardTable = new JTable(cardTableModel);

    private final DefaultTableModel logTableModel = UiTheme.readOnlyTableModel(
            "Thời điểm", "Mã thẻ", "Thao tác", "Kết quả", "Chi tiết");
    private final JTable logTable = new JTable(logTableModel);

    private final SmartCardVisualPanel cardVisual = new SmartCardVisualPanel();
    private final JLabel statusBanner = new JLabel("Sẵn sàng quản lý thẻ nhân viên.");
    private final EmployeePhotoWidget photoWidget;

    private final JLabel detailIssuedLabel = new JLabel("Chưa chọn thẻ");
    private final SummaryTile summaryStatusTile = new SummaryTile("Trạng thái thẻ");
    private final SummaryTile summaryPinTile = new SummaryTile("Xác thực PIN");
    private final SummaryTile summaryCryptoTile = new SummaryTile("Mã hóa AES/RSA");
    private final SummaryTile summaryOwnerTile = new SummaryTile("Chủ thẻ");
    private final JLabel detailAidLabel = new JLabel("AID: —");
    private final JLabel detailRsaMetaLabel = new JLabel("RSA Public Key: —");
    private final JLabel detailUpdatedLabel = new JLabel("Cập nhật: —");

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

        setLayout(new BorderLayout(10, 10));
        setBackground(UiTheme.APP_BG);
        setBorder(BorderFactory.createEmptyBorder(10, 12, 10, 12));

        statusBanner.setFont(statusBanner.getFont().deriveFont(Font.BOLD, 13f));
        UiTheme.setNeutralBanner(statusBanner, "Chọn một thẻ để xác thực PIN, đổi PIN hoặc quản lý trạng thái.");
        add(statusBanner, BorderLayout.NORTH);

        JPanel pageBody = new JPanel(new BorderLayout(0, 10));
        pageBody.setBackground(UiTheme.APP_BG);
        pageBody.add(buildToolbar(), BorderLayout.NORTH);
        pageBody.add(buildMainArea(), BorderLayout.CENTER);
        add(UiTheme.wrapScrollablePage(pageBody), BorderLayout.CENTER);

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
                    "Tài khoản chưa gắn mã nhân viên — liên hệ quản trị viên để gán trong mục Tài khoản.");
        } else {
            UiTheme.setNeutralBanner(statusBanner,
                    admin ? "Quản trị viên: có thể cấp thẻ mới, khóa/thu hồi và đặt lại PIN."
                            : "Người dùng: chỉ xem thẻ cá nhân, xác thực PIN và tự đổi mã PIN.");
        }
        refreshData();
    }

    /** Returns the currently selected card ID in the table, if any. */
    public String getSelectedCardId() {
        int viewRow = cardTable.getSelectedRow();
        if (viewRow >= 0) {
            int modelRow = cardTable.convertRowIndexToModel(viewRow);
            if (modelRow >= 0 && modelRow < visibleCards.size()) {
                return visibleCards.get(modelRow).getCard().getCardId();
            }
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
                boolean showRevoked = showRevokedBox.isSelected() || "REVOKED".equals(statusFilter);
                if (!showRevoked && vc.getStatus() == CardStatus.REVOKED) {
                    continue;
                }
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
            String cryptoLabel = vc.isCryptoVerified() ? "Hợp lệ" : "Chưa xác minh";
            String empDisplay = vc.getEmployeeId() + (emp != null ? " — " + emp.getFullName() : "");
            cardTableModel.addRow(new Object[] {
                    vc.getCardId(),
                    empDisplay,
                    vc.getStatus().name(),
                    pinLabel,
                    cryptoLabel,
                    vc.getIssuedAt().format(UiTheme.DATE_FMT)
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
            int viewIdx = cardTable.convertRowIndexToView(selectIdx);
            if (viewIdx >= 0) {
                cardTable.setRowSelectionInterval(viewIdx, viewIdx);
            }
        }
        onCardSelectionChanged();
    }

    private String getSelectedCardIdRaw() {
        int viewRow = cardTable.getSelectedRow();
        if (viewRow >= 0) {
            int modelRow = cardTable.convertRowIndexToModel(viewRow);
            if (modelRow >= 0 && modelRow < visibleCards.size()) {
                return visibleCards.get(modelRow).getCard().getCardId();
            }
        }
        return null;
    }

    private JPanel buildToolbar() {
        JPanel card = UiTheme.createCardPanel(new BorderLayout(0, 6));
        card.setBorder(BorderFactory.createEmptyBorder(10, 14, 10, 14));
        card.add(UiTheme.createSectionHeader("Quản lý Thẻ thông minh & Mã PIN", null), BorderLayout.NORTH);

        JPanel bars = new JPanel();
        bars.setLayout(new BoxLayout(bars, BoxLayout.Y_AXIS));
        bars.setOpaque(false);

        UiTheme.styleField(searchField, 165);
        UiTheme.styleField(statusFilterCombo, 138);

        adminFilterBar.setOpaque(false);
        adminFilterBar.add(new JLabel("Tìm kiếm:"));
        searchField.putClientProperty("JTextField.placeholderText", "Mã thẻ, mã NV, họ tên...");
        adminFilterBar.add(searchField);
        searchField.addActionListener(e -> refreshData());
        JButton searchBtn = new JButton("Lọc");
        UiTheme.styleSecondaryButton(searchBtn);
        searchBtn.addActionListener(e -> refreshData());
        adminFilterBar.add(searchBtn);
        adminFilterBar.add(new JLabel("Trạng thái:"));
        statusFilterCombo.addActionListener(e -> refreshData());
        adminFilterBar.add(statusFilterCombo);
        showRevokedBox.setOpaque(false);
        showRevokedBox.setToolTipText("Bỏ chọn để ẩn các thẻ đã thu hồi (REVOKED) giúp danh sách gọn hơn");
        showRevokedBox.addActionListener(e -> refreshData());
        adminFilterBar.add(showRevokedBox);

        JButton refreshBtn = new JButton("Làm mới");
        UiTheme.styleSecondaryButton(refreshBtn);
        refreshBtn.addActionListener(e -> refreshData());
        adminFilterBar.add(refreshBtn);

        UiTheme.stylePrimaryButton(issueBtn);
        issueBtn.addActionListener(e -> handleIssueCard());
        UiTheme.styleWarningButton(lockBtn);
        lockBtn.addActionListener(e -> handleLifecycleChange(CardStatus.LOCKED));
        UiTheme.styleSuccessButton(unlockBtn);
        unlockBtn.addActionListener(e -> handleLifecycleChange(CardStatus.ACTIVE));
        UiTheme.styleDangerButton(revokeBtn);
        revokeBtn.addActionListener(e -> handleLifecycleChange(CardStatus.REVOKED));
        UiTheme.styleDangerButton(deleteCardBtn);
        deleteCardBtn.setToolTipText("Xóa vĩnh viễn thẻ đã REVOKED cùng hồ sơ mật mã & ảnh thẻ");
        deleteCardBtn.addActionListener(e -> handleDeleteRevokedCard());
        UiTheme.styleSecondaryButton(adminResetPinBtn);
        adminResetPinBtn.addActionListener(e -> handleAdminResetPin());

        adminActionBar.setOpaque(false);
        // CRUD + increasing danger order: Create -> Restore -> Update -> Lock -> Revoke -> Delete
        adminActionBar.add(issueBtn);
        adminActionBar.add(unlockBtn);
        adminActionBar.add(adminResetPinBtn);
        adminActionBar.add(lockBtn);
        adminActionBar.add(revokeBtn);
        adminActionBar.add(deleteCardBtn);

        UiTheme.stylePrimaryButton(verifyPinBtn);
        verifyPinBtn.addActionListener(e -> handleVerifyPin());
        UiTheme.styleSecondaryButton(changePinBtn);
        changePinBtn.addActionListener(e -> handleChangePin());
        UiTheme.styleWarningButton(lockSessionBtn);
        lockSessionBtn.addActionListener(e -> handleLockSession());

        // Merge PIN actions onto the same action strip for ADMIN so toolbar stays a clean 2-row layout
        JPanel combinedActionBar = new JPanel(UiTheme.createWrapLayout(FlowLayout.LEFT, 6, 4));
        combinedActionBar.setOpaque(false);
        combinedActionBar.add(adminActionBar);
        combinedActionBar.add(verifyPinBtn);
        combinedActionBar.add(changePinBtn);
        combinedActionBar.add(lockSessionBtn);

        bars.add(adminFilterBar);
        bars.add(combinedActionBar);
        card.add(bars, BorderLayout.CENTER);
        return card;
    }

    private JSplitPane buildMainArea() {
        UiTheme.styleTable(cardTable);
        UiTheme.applyColumnWidths(cardTable, 78, 175, 86, 130, 105, 90);
        cardTable.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        UiTheme.enableTableSorting(cardTable, 0, SortOrder.ASCENDING);
        cardTable.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                onCardSelectionChanged();
            }
        });
        JPanel cardListCard = UiTheme.createCardPanel(new BorderLayout(0, 6));
        cardListCard.add(UiTheme.createTableSectionHeader("Danh sách thẻ nhân viên", null, cardTable), BorderLayout.NORTH);
        JScrollPane cardScroll = UiTheme.createTableScrollPane(cardTable, 7, "Chưa có thẻ nào phù hợp bộ lọc");
        cardListCard.add(cardScroll, BorderLayout.CENTER);

        UiTheme.styleTable(logTable);
        UiTheme.enableTableSorting(logTable, 0, SortOrder.DESCENDING, "Chi tiết");
        UiTheme.applyColumnWidths(logTable, 135, 75, 100, 82, 220);
        JPanel logCard = UiTheme.createCardPanel(new BorderLayout(0, 6));
        logCard.add(UiTheme.createTableSectionHeader("Nhật ký xác thực PIN & cấp thẻ gần đây", null, logTable), BorderLayout.NORTH);
        JScrollPane logScroll = UiTheme.createTableScrollPane(logTable, 7, "Chưa có nhật ký PIN / cấp thẻ");
        logCard.add(logScroll, BorderLayout.CENTER);

        JPanel leftStack = new JPanel(new BorderLayout(0, 10));
        leftStack.setOpaque(false);
        leftStack.add(cardListCard, BorderLayout.NORTH);
        leftStack.add(logCard, BorderLayout.CENTER);

        JPanel rightCol = new JPanel(new BorderLayout(0, 10));
        rightCol.setOpaque(false);

        JPanel topRightStack = new JPanel(new BorderLayout(0, 10));
        topRightStack.setOpaque(false);

        JPanel visualCardBox = UiTheme.createCardPanel(new BorderLayout(0, 4));
        visualCardBox.add(UiTheme.createCardPreviewHeader("Xem trước thẻ thông minh", cardVisual), BorderLayout.NORTH);
        visualCardBox.add(cardVisual, BorderLayout.CENTER);
        topRightStack.add(visualCardBox, BorderLayout.NORTH);

        if (photoWidget != null) {
            JPanel photoCard = UiTheme.createCardPanel(new BorderLayout());
            photoCard.add(photoWidget, BorderLayout.CENTER);
            topRightStack.add(photoCard, BorderLayout.CENTER);
        }

        rightCol.add(topRightStack, BorderLayout.NORTH);
        rightCol.add(buildCardDetailSummaryCard(), BorderLayout.CENTER);

        JPanel rightWrap = new JPanel(new BorderLayout());
        rightWrap.setOpaque(false);
        rightWrap.setMinimumSize(new Dimension(372, 0));
        rightWrap.add(rightCol, BorderLayout.CENTER);

        JSplitPane mainSplit = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, leftStack, rightWrap);
        mainSplit.setResizeWeight(0.64);
        mainSplit.setOpaque(false);
        mainSplit.setBorder(null);
        return mainSplit;
    }

    private JPanel buildCardDetailSummaryCard() {
        JPanel card = UiTheme.createCardPanel(new BorderLayout(0, 8));

        JPanel hdr = new JPanel(new BorderLayout(8, 0));
        hdr.setOpaque(false);
        JLabel titleLbl = new JLabel("Tình trạng & Bảo mật thẻ");
        titleLbl.setFont(titleLbl.getFont().deriveFont(Font.BOLD, 14f));
        titleLbl.setForeground(UiTheme.TEXT_PRIMARY);
        detailIssuedLabel.setFont(detailIssuedLabel.getFont().deriveFont(Font.PLAIN, 11.5f));
        detailIssuedLabel.setForeground(UiTheme.TEXT_SECONDARY);
        hdr.add(titleLbl, BorderLayout.WEST);
        hdr.add(detailIssuedLabel, BorderLayout.EAST);
        card.add(hdr, BorderLayout.NORTH);

        JPanel body = new JPanel(new BorderLayout(0, 8));
        body.setOpaque(false);

        JPanel tiles = new JPanel(new GridLayout(2, 2, 8, 8));
        tiles.setOpaque(false);
        tiles.add(summaryStatusTile);
        tiles.add(summaryPinTile);
        tiles.add(summaryCryptoTile);
        tiles.add(summaryOwnerTile);
        body.add(tiles, BorderLayout.NORTH);

        JPanel metaBox = new JPanel(new GridLayout(3, 1, 0, 3)) {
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
        metaBox.setOpaque(false);
        metaBox.setBorder(BorderFactory.createEmptyBorder(8, 10, 8, 10));

        detailAidLabel.setFont(new Font(Font.MONOSPACED, Font.BOLD, 11));
        detailAidLabel.setForeground(UiTheme.TEXT_PRIMARY);
        detailRsaMetaLabel.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 11));
        detailRsaMetaLabel.setForeground(UiTheme.TEXT_SECONDARY);
        detailUpdatedLabel.setFont(detailUpdatedLabel.getFont().deriveFont(Font.PLAIN, 11.5f));
        detailUpdatedLabel.setForeground(UiTheme.TEXT_SECONDARY);

        metaBox.add(detailAidLabel);
        metaBox.add(detailRsaMetaLabel);
        metaBox.add(detailUpdatedLabel);

        JPanel metaWrap = new JPanel(new BorderLayout());
        metaWrap.setOpaque(false);
        metaWrap.add(metaBox, BorderLayout.NORTH);
        body.add(metaWrap, BorderLayout.CENTER);

        card.add(body, BorderLayout.CENTER);
        return card;
    }

    private enum TileTone {
        NEUTRAL, ALLOW, WARN, DENY, INFO
    }

    private static final class SummaryTile extends JPanel {
        private final JLabel valueLabel = new JLabel("—");
        private TileTone tone = TileTone.NEUTRAL;

        SummaryTile(String title) {
            super(new BorderLayout(0, 2));
            setOpaque(false);
            setBorder(BorderFactory.createEmptyBorder(7, 10, 7, 10));

            JLabel titleLbl = new JLabel(title);
            titleLbl.setFont(titleLbl.getFont().deriveFont(Font.PLAIN, 11f));
            titleLbl.setForeground(UiTheme.TEXT_SECONDARY);

            valueLabel.setFont(valueLabel.getFont().deriveFont(Font.BOLD, 12f));
            valueLabel.setForeground(resolveTileFg(TileTone.NEUTRAL));

            add(titleLbl, BorderLayout.NORTH);
            add(valueLabel, BorderLayout.CENTER);
        }

        void setState(String value, TileTone tone) {
            this.tone = tone == null ? TileTone.NEUTRAL : tone;
            valueLabel.setText(value == null ? "—" : value);
            valueLabel.setForeground(resolveTileFg(this.tone));
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            valueLabel.setForeground(resolveTileFg(tone));
            g2.setColor(resolveTileBg(tone));
            g2.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 9, 9);
            g2.setColor(UiTheme.CARD_BORDER);
            g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 9, 9);
            g2.dispose();
        }
    }

    private static Color resolveTileBg(TileTone tone) {
        if (tone == null) {
            return UiTheme.ZEBRA_ROW;
        }
        return switch (tone) {
            case ALLOW -> UiTheme.COLOR_ALLOW_BG;
            case WARN -> UiTheme.COLOR_WARN_BG;
            case DENY -> UiTheme.COLOR_DENY_BG;
            case INFO -> UiTheme.COLOR_INFO_BG;
            case NEUTRAL -> UiTheme.ZEBRA_ROW;
        };
    }

    private static Color resolveTileFg(TileTone tone) {
        if (tone == null) {
            return UiTheme.TEXT_SECONDARY;
        }
        return switch (tone) {
            case ALLOW -> UiTheme.COLOR_ALLOW_FG;
            case WARN -> UiTheme.COLOR_WARN_FG;
            case DENY -> UiTheme.COLOR_DENY_FG;
            case INFO -> UiTheme.COLOR_INFO_FG;
            case NEUTRAL -> UiTheme.TEXT_PRIMARY;
        };
    }

    private void onCardSelectionChanged() {
        int viewRow = cardTable.getSelectedRow();
        CardIssuanceService.CardSummary selected = null;
        if (viewRow >= 0) {
            int modelRow = cardTable.convertRowIndexToModel(viewRow);
            if (modelRow >= 0 && modelRow < visibleCards.size()) {
                selected = visibleCards.get(modelRow);
            }
        }

        boolean hasSelection = selected != null;
        verifyPinBtn.setEnabled(hasSelection);
        changePinBtn.setEnabled(hasSelection);
        lockSessionBtn.setEnabled(hasSelection);
        lockBtn.setEnabled(adminScope && hasSelection);
        unlockBtn.setEnabled(adminScope && hasSelection);
        revokeBtn.setEnabled(adminScope && hasSelection);
        deleteCardBtn.setEnabled(adminScope && hasSelection && selected.getCard().getStatus() == CardStatus.REVOKED);
        adminResetPinBtn.setEnabled(adminScope && hasSelection);

        if (selected == null) {
            cardVisual.setCard(null, null, (byte[]) null);
            detailIssuedLabel.setText("Chưa chọn thẻ");
            summaryStatusTile.setState("—", TileTone.NEUTRAL);
            summaryPinTile.setState("—", TileTone.NEUTRAL);
            summaryCryptoTile.setState("—", TileTone.NEUTRAL);
            summaryOwnerTile.setState("—", TileTone.NEUTRAL);
            detailAidLabel.setText("AID: —");
            detailRsaMetaLabel.setText("RSA Public Key: —");
            detailUpdatedLabel.setText("Cập nhật: —");
            if (photoWidget != null) {
                photoWidget.setTargetCard(null, false);
            }
            refreshLogs(null);
            return;
        }

        VirtualCard vc = selected.getCard();
        Employee emp = selected.getEmployee();
        CardSecurityProfile sec = selected.getSecurityProfile();
        cardVisual.setCard(emp, vc, photoService);

        detailIssuedLabel.setText(vc.getIssuedAt() != null
                ? "Cấp: " + vc.getIssuedAt().format(UiTheme.DATE_FMT)
                : vc.getCardId());
        TileTone stTone = vc.getStatus() == CardStatus.ACTIVE ? TileTone.ALLOW
                : (vc.getStatus() == CardStatus.LOCKED ? TileTone.WARN : TileTone.DENY);
        summaryStatusTile.setState(vc.getStatus().name(), stTone);

        if (sec != null && sec.isPinLocked()) {
            summaryPinTile.setState("Khóa PIN (0/3)", TileTone.DENY);
        } else {
            int tries = sec != null ? sec.getPinTriesRemaining() : 3;
            summaryPinTile.setState((vc.isPinVerified() ? "Đã xác thực" : "Chưa xác thực") + " (" + tries + "/3)",
                    vc.isPinVerified() ? TileTone.ALLOW : TileTone.WARN);
        }

        summaryCryptoTile.setState(vc.isCryptoVerified() ? "Hợp lệ" : "Chưa xác minh",
                vc.isCryptoVerified() ? TileTone.ALLOW : TileTone.WARN);
        summaryOwnerTile.setState(vc.getEmployeeId() + (emp != null ? " · " + emp.getFullName() : ""), TileTone.INFO);

        String aidStr;
        try {
            aidStr = ApduSimulatorCardGateway.formatAidHex(
                    ApduSimulatorCardGateway.resolveAppletAid(vc.getCardId()));
        } catch (Exception ignored) {
            aidStr = "11 22 33 44 55";
        }
        detailAidLabel.setText("AID: " + aidStr);
        if (sec != null) {
            String pk = sec.getRsaPublicKeyB64();
            String pkPreview = pk.length() > 24 ? pk.substring(0, 24) + "..." : pk;
            detailRsaMetaLabel.setText("RSA Pub: " + pkPreview);
            detailUpdatedLabel.setText("Cập nhật bảo mật: " + sec.getUpdatedAt().format(UiTheme.DATE_TIME_FMT));
        } else {
            detailRsaMetaLabel.setText("RSA Public Key: Chưa khởi tạo");
            detailUpdatedLabel.setText("Cập nhật bảo mật: —");
        }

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

        SearchableSelector<EmployeeOption> empCombo = new SearchableSelector<>(
                opt -> opt.employee.getEmployeeId(),
                EmployeeOption::toString,
                280);
        empCombo.setSearchable(true);
        List<EmployeeOption> empOptions = new ArrayList<>();
        for (Employee emp : activeEmployees) {
            empOptions.add(new EmployeeOption(emp));
        }
        empCombo.setItems(empOptions);
        JTextField cardIdField = new JTextField(issuanceService.nextAutoCardId(), 14);
        JPasswordField pinField = new JPasswordField("1234", 12);
        JPasswordField confirmPinField = new JPasswordField("1234", 12);
        JTextField photoPathField = new JTextField(18);
        photoPathField.setEditable(false);
        final Path[] chosenPhoto = new Path[1];
        JButton browsePhotoBtn = new JButton("Chọn ảnh (tùy chọn)...");
        UiTheme.styleSecondaryButton(browsePhotoBtn);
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
                : "Chế độ Thẻ ảo nội bộ: lưu thông tin thẻ vào SQLite.");
        modeHintLabel.setForeground(chipConnected ? UiTheme.COLOR_ALLOW_FG : UiTheme.COLOR_NEUTRAL_FG);

        JPanel form = new JPanel(new GridLayout(0, 2, 8, 6));
        form.add(new JLabel("Nhân viên sở hữu thẻ:"));
        form.add(empCombo);
        form.add(new JLabel("Mã thẻ:"));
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
                this, dialogBody, "Cấp thẻ nhân viên mới",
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

    private void handleDeleteRevokedCard() {
        String cardId = getSelectedCardIdRaw();
        if (cardId == null) {
            return;
        }
        int confirm = JOptionPane.showConfirmDialog(
                this,
                "Xóa vĩnh viễn thẻ đã thu hồi " + cardId + "?\n"
                        + "Hồ sơ mật mã (AES/RSA) và ảnh gắn thẻ sẽ bị xóa khỏi CSDL; "
                        + "lịch sử chấm công và ra vào trước đây vẫn được giữ để kiểm toán.",
                "Xác nhận xóa thẻ đã thu hồi",
                JOptionPane.YES_NO_OPTION,
                JOptionPane.WARNING_MESSAGE);
        if (confirm != JOptionPane.YES_OPTION) {
            return;
        }
        try {
            issuanceService.deleteRevokedCard(cardId);
            refreshData();
            onCardsChanged.run();
            UiTheme.setBanner(statusBanner, true,
                    "Đã xóa vĩnh viễn thẻ đã thu hồi " + cardId + ".");
            ToastManager.show(this, ToastManager.Type.SUCCESS,
                    "Đã xóa thẻ " + cardId,
                    "Thẻ đã thu hồi cùng hồ sơ mật mã và ảnh gắn thẻ đã được xóa.");
        } catch (Exception ex) {
            UiTheme.setBanner(statusBanner, false, ex.getMessage());
            ToastManager.show(this, ToastManager.Type.ERROR,
                    "Không thể xóa thẻ",
                    ex.getMessage());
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
