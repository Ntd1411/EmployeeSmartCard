package com.nhom11.smartcard.host.ui;

import com.nhom11.smartcard.host.model.AccessAttemptLog;
import com.nhom11.smartcard.host.model.AccessDecision;
import com.nhom11.smartcard.host.model.Area;
import com.nhom11.smartcard.host.model.CardStatus;
import com.nhom11.smartcard.host.model.Employee;
import com.nhom11.smartcard.host.model.VirtualCard;
import com.nhom11.smartcard.host.provider.AccessPolicyProvider;
import com.nhom11.smartcard.host.provider.ApduSimulatorCardGateway;
import com.nhom11.smartcard.host.provider.CardGateway;
import com.nhom11.smartcard.host.provider.EmployeeProvider;
import com.nhom11.smartcard.host.provider.VirtualCardProvider;
import com.nhom11.smartcard.host.service.AccessControlService;
import com.nhom11.smartcard.host.service.CardLifecycleService;
import com.nhom11.smartcard.host.service.CardPhotoService;
import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.awt.RenderingHints;
import java.awt.event.HierarchyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.BooleanSupplier;
import javax.swing.BorderFactory;
import javax.swing.Icon;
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
 * Swing panel for interactive area access simulation and attempt audit log.
 */
public class AccessSimulationPanel extends JPanel {

    private static final int RIGHT_COL_WIDTH = 420;

    private final EmployeeProvider employeeProvider;
    private final VirtualCardProvider cardProvider;
    private final AccessPolicyProvider policyProvider;
    private final AccessControlService accessControlService;
    private final BooleanSupplier securityCheckEnabled;
    private final Runnable onCardStateChanged;
    private final ApduSimulatorCardGateway simulatorGateway;
    private final Runnable onGatewayActivity;
    private final CardLifecycleService lifecycle;
    private final Runnable requireAdmin;
    private final CardPhotoService photoService;

    private final SearchableSelector<SelectOption> cardCombo = new SearchableSelector<>(
            opt -> opt.id, opt -> opt.label, 260);
    private final JComboBox<SelectOption> areaCombo = new JComboBox<>();
    private final DateTimePickerField attemptTimeField = new DateTimePickerField(DateTimePickerField.Mode.DATE_TIME, 19);
    private final JComboBox<CardStatus> quickStatusCombo = new JComboBox<>(CardStatus.values());
    private final JCheckBox quickPinBox = new JCheckBox("PIN OK");
    private final JCheckBox quickCryptoBox = new JCheckBox("AES/RSA OK");
    private final JLabel quickControlLabel = new JLabel("Điều chỉnh thẻ:");
    private final JPanel quickPanel = new JPanel(new BorderLayout(8, 0));
    private final JPanel timeButtons = new JPanel(new GridLayout(1, 3, 6, 0));

    private final SmartCardVisualPanel cardVisual = new SmartCardVisualPanel();
    private final DoorSignalBadge doorSignal = new DoorSignalBadge();
    private final FloorPlanPanel floorPlanPanel = new FloorPlanPanel();
    private final JLabel decisionBanner = new JLabel("Chọn thẻ, khu vực, thời điểm và nhấn Kiểm tra ra vào.");
    private final JLabel contextCardTitleLabel = new JLabel("Chưa chọn thẻ");
    private final JLabel contextCardSubLabel = new JLabel("Chọn thẻ nhân viên để kiểm tra");
    private final JLabel contextAreaTitleLabel = new JLabel("Chưa chọn khu vực");
    private final JLabel contextAreaSubLabel = new JLabel("Chọn khu vực hoặc nhấn trên sơ đồ");
    private final DefaultTableModel tableModel = UiTheme.readOnlyTableModel(
            "Thời điểm", "Thẻ / NV", "Khu vực", "Kết quả", "Mã lý do", "Chi tiết");

    private boolean updatingControls = false;
    private boolean adminScope = true;
    private String restrictedEmployeeId = null;

    public AccessSimulationPanel(
            EmployeeProvider employeeProvider,
            VirtualCardProvider cardProvider,
            AccessPolicyProvider policyProvider,
            AccessControlService accessControlService,
            BooleanSupplier securityCheckEnabled,
            Runnable onCardStateChanged) {
        this(employeeProvider, cardProvider, policyProvider, accessControlService,
                securityCheckEnabled, onCardStateChanged, null, () -> { });
    }

    public AccessSimulationPanel(
            EmployeeProvider employeeProvider,
            VirtualCardProvider cardProvider,
            AccessPolicyProvider policyProvider,
            AccessControlService accessControlService,
            BooleanSupplier securityCheckEnabled,
            Runnable onCardStateChanged,
            ApduSimulatorCardGateway simulatorGateway,
            Runnable onGatewayActivity) {
        this(employeeProvider, cardProvider, policyProvider, accessControlService, securityCheckEnabled,
                onCardStateChanged, simulatorGateway, onGatewayActivity, null, () -> { }, null);
    }

    public AccessSimulationPanel(EmployeeProvider employeeProvider, VirtualCardProvider cardProvider,
            AccessPolicyProvider policyProvider, AccessControlService accessControlService,
            BooleanSupplier securityCheckEnabled, Runnable onCardStateChanged,
            ApduSimulatorCardGateway simulatorGateway, Runnable onGatewayActivity,
            CardLifecycleService lifecycle, Runnable requireAdmin) {
        this(employeeProvider, cardProvider, policyProvider, accessControlService, securityCheckEnabled,
                onCardStateChanged, simulatorGateway, onGatewayActivity, lifecycle, requireAdmin, null);
    }

    public AccessSimulationPanel(EmployeeProvider employeeProvider, VirtualCardProvider cardProvider,
            AccessPolicyProvider policyProvider, AccessControlService accessControlService,
            BooleanSupplier securityCheckEnabled, Runnable onCardStateChanged,
            ApduSimulatorCardGateway simulatorGateway, Runnable onGatewayActivity,
            CardLifecycleService lifecycle, Runnable requireAdmin, CardPhotoService photoService) {
        this.lifecycle = lifecycle;
        this.requireAdmin = requireAdmin;
        this.employeeProvider = employeeProvider;
        this.cardProvider = cardProvider;
        this.policyProvider = policyProvider;
        this.accessControlService = accessControlService;
        this.securityCheckEnabled = securityCheckEnabled;
        this.onCardStateChanged = onCardStateChanged;
        this.simulatorGateway = simulatorGateway;
        this.onGatewayActivity = onGatewayActivity;
        this.photoService = photoService;

        setLayout(new BorderLayout(12, 10));
        setBackground(UiTheme.APP_BG);
        setBorder(BorderFactory.createEmptyBorder(10, 12, 10, 12));

        // Sticky top row: compact title card on left + fixed Allow/Deny decision banner on right
        JPanel stickyTop = new JPanel(new BorderLayout(12, 0));
        stickyTop.setOpaque(false);
        JPanel titlePill = UiTheme.createCardPanel(new BorderLayout());
        titlePill.setBorder(BorderFactory.createEmptyBorder(8, 14, 8, 14));
        JLabel titleLbl = new JLabel("Kiểm tra qua cửa");
        titleLbl.setFont(titleLbl.getFont().deriveFont(Font.BOLD, 15f));
        titleLbl.setForeground(UiTheme.TEXT_PRIMARY);
        JLabel subLbl = new JLabel("Quẹt thẻ mô phỏng & kết quả tức thời");
        subLbl.setFont(subLbl.getFont().deriveFont(Font.PLAIN, 11.5f));
        subLbl.setForeground(UiTheme.TEXT_SECONDARY);
        titlePill.add(titleLbl, BorderLayout.NORTH);
        titlePill.add(subLbl, BorderLayout.SOUTH);
        stickyTop.add(titlePill, BorderLayout.WEST);

        decisionBanner.setFont(decisionBanner.getFont().deriveFont(Font.BOLD, 13.5f));
        UiTheme.setNeutralBanner(decisionBanner, "Chọn thẻ, khu vực, thời điểm và nhấn Kiểm tra ra vào.");
        stickyTop.add(decisionBanner, BorderLayout.CENTER);
        add(stickyTop, BorderLayout.NORTH);

        JPanel pageBody = new JPanel(new BorderLayout(0, 12));
        pageBody.setBackground(UiTheme.APP_BG);
        pageBody.add(buildSimulationForm(), BorderLayout.NORTH);
        pageBody.add(buildCenterContent(), BorderLayout.CENTER);
        add(UiTheme.wrapScrollablePage(pageBody), BorderLayout.CENTER);

        areaCombo.addActionListener(e -> highlightSelectedZoneButton());
        floorPlanPanel.setOnAreaSelected(this::selectAreaById);

        refreshData();
    }

    /** The host hides simulation state controls from non-admin sessions. */
    public void setAdminAccess(boolean admin) {
        quickControlLabel.setVisible(admin);
        quickPanel.setVisible(admin);
        timeButtons.setVisible(admin);
        attemptTimeField.setEditable(admin);
    }

    /** Restricts card list, logs, and simulation controls when logged in as a regular USER. */
    public void setScope(boolean admin, String employeeId) {
        this.adminScope = admin;
        this.restrictedEmployeeId = admin ? null : employeeId;
        cardCombo.setSearchable(admin);
        setAdminAccess(admin);
        if (!admin) {
            attemptTimeField.setText(LocalDateTime.now().format(UiTheme.DATE_TIME_FMT));
        }
        if (!admin && employeeId == null) {
            UiTheme.setBanner(decisionBanner, false,
                    "Tài khoản chưa gắn mã nhân viên — liên hệ quản trị viên để gán trong mục Tài khoản.");
        } else {
            UiTheme.setNeutralBanner(decisionBanner, "Chọn thẻ, khu vực, thời điểm và nhấn Kiểm tra ra vào.");
        }
        doorSignal.reset();
        refreshData();
    }

    private JPanel buildSimulationForm() {
        JPanel topWrapper = new JPanel(new BorderLayout(14, 0));
        topWrapper.setOpaque(false);

        JPanel formCard = UiTheme.createCardPanel(new BorderLayout(0, 8));
        formCard.add(UiTheme.createSectionHeader("Thông tin quẹt thẻ", null), BorderLayout.NORTH);

        JPanel form = new JPanel(new GridBagLayout());
        form.setOpaque(false);
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(6, 4, 6, 8);
        gbc.anchor = GridBagConstraints.WEST;

        // Row 0: Card & Area selectors in a balanced horizontal row
        gbc.gridx = 0;
        gbc.gridy = 0;
        gbc.weightx = 0.0;
        gbc.fill = GridBagConstraints.NONE;
        form.add(new JLabel("Thẻ nhân viên:"), gbc);

        JPanel row0 = new JPanel(new GridBagLayout());
        row0.setOpaque(false);
        GridBagConstraints r0 = new GridBagConstraints();
        r0.gridy = 0;
        r0.anchor = GridBagConstraints.WEST;

        r0.gridx = 0;
        r0.weightx = 1.0;
        r0.fill = GridBagConstraints.HORIZONTAL;
        r0.insets = new Insets(0, 0, 0, 10);
        cardCombo.addSelectionListener(this::syncQuickCardControls);
        row0.add(cardCombo, r0);

        r0.gridx = 1;
        r0.weightx = 0.0;
        r0.fill = GridBagConstraints.NONE;
        r0.insets = new Insets(0, 0, 0, 8);
        row0.add(new JLabel("Khu vực:"), r0);

        r0.gridx = 2;
        r0.weightx = 1.0;
        r0.fill = GridBagConstraints.HORIZONTAL;
        r0.insets = new Insets(0, 0, 0, 0);
        UiTheme.styleField(areaCombo, 180);
        areaCombo.addActionListener(e -> {
            highlightSelectedZoneButton();
            doorSignal.reset();
        });
        row0.add(areaCombo, r0);

        gbc.gridx = 1;
        gbc.weightx = 1.0;
        gbc.fill = GridBagConstraints.HORIZONTAL;
        form.add(row0, gbc);

        // Row 1: Timestamp field + single-line 3-button strip
        gbc.gridx = 0;
        gbc.gridy = 1;
        gbc.weightx = 0.0;
        gbc.fill = GridBagConstraints.NONE;
        form.add(new JLabel("Thời điểm:"), gbc);

        UiTheme.styleField(attemptTimeField, 170);
        attemptTimeField.setText(LocalDateTime.now().format(UiTheme.DATE_TIME_FMT));

        JButton nowBtn = new JButton("Hiện tại");
        UiTheme.styleSecondaryButton(nowBtn);
        nowBtn.setPreferredSize(new Dimension(Math.max(88, nowBtn.getPreferredSize().width), 34));
        nowBtn.addActionListener(e -> setAttemptTimeOffset(0));

        JButton pastBtn = new JButton("-3 ngày");
        UiTheme.styleSecondaryButton(pastBtn);
        pastBtn.setPreferredSize(new Dimension(Math.max(88, pastBtn.getPreferredSize().width), 34));
        pastBtn.addActionListener(e -> setAttemptTimeOffset(-3));

        JButton futureBtn = new JButton("+3 ngày");
        UiTheme.styleSecondaryButton(futureBtn);
        futureBtn.setPreferredSize(new Dimension(Math.max(88, futureBtn.getPreferredSize().width), 34));
        futureBtn.addActionListener(e -> setAttemptTimeOffset(3));

        timeButtons.setOpaque(false);
        timeButtons.add(nowBtn);
        timeButtons.add(pastBtn);
        timeButtons.add(futureBtn);

        JPanel timeRow = new JPanel(new BorderLayout(8, 0));
        timeRow.setOpaque(false);
        timeRow.add(attemptTimeField, BorderLayout.CENTER);
        timeRow.add(timeButtons, BorderLayout.EAST);

        gbc.gridx = 1;
        gbc.weightx = 1.0;
        gbc.fill = GridBagConstraints.HORIZONTAL;
        form.add(timeRow, gbc);

        // Row 2: Full-width primary CTA aligned with rows above (card lifecycle lives in Quản lý Thẻ & PIN)
        JButton evaluateBtn = new JButton("QUẸT THẺ KIỂM TRA RA VÀO");
        UiTheme.stylePrimaryButton(evaluateBtn);
        evaluateBtn.setPreferredSize(new Dimension(240, 40));
        evaluateBtn.addActionListener(e -> runEvaluation());

        gbc.gridx = 1;
        gbc.gridy = 2;
        gbc.weightx = 1.0;
        gbc.fill = GridBagConstraints.HORIZONTAL;
        gbc.insets = new Insets(10, 4, 4, 8);
        form.add(evaluateBtn, gbc);

        formCard.add(form, BorderLayout.CENTER);
        formCard.add(buildContextSummaryStrip(), BorderLayout.SOUTH);

        JPanel previewCard = UiTheme.createCardPanel(new BorderLayout(0, 8));
        previewCard.add(UiTheme.createCardPreviewHeader("Thẻ đang kiểm tra", cardVisual), BorderLayout.NORTH);
        previewCard.add(cardVisual, BorderLayout.CENTER);
        previewCard.add(doorSignal, BorderLayout.SOUTH);
        previewCard.setPreferredSize(new Dimension(RIGHT_COL_WIDTH, 336));

        topWrapper.add(formCard, BorderLayout.CENTER);
        topWrapper.add(previewCard, BorderLayout.EAST);
        return topWrapper;
    }

    private JPanel buildContextSummaryStrip() {
        JPanel strip = new JPanel(new GridLayout(1, 2, 10, 0));
        strip.setOpaque(false);
        strip.setBorder(BorderFactory.createEmptyBorder(4, 2, 0, 2));
        strip.add(createContextMiniCard("Thẻ đang chọn", contextCardTitleLabel, contextCardSubLabel));
        strip.add(createContextMiniCard("Khu vực mục tiêu", contextAreaTitleLabel, contextAreaSubLabel));
        return strip;
    }

    private static JPanel createContextMiniCard(String caption, JLabel titleLabel, JLabel subLabel) {
        JPanel box = new JPanel(new BorderLayout(0, 2)) {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(UiTheme.ZEBRA_ROW);
                g2.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 10, 10);
                g2.setColor(UiTheme.CARD_BORDER);
                g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 10, 10);
                g2.dispose();
            }
        };
        box.setOpaque(false);
        box.setBorder(BorderFactory.createEmptyBorder(8, 12, 8, 12));

        JLabel capLbl = new JLabel(caption);
        capLbl.setFont(capLbl.getFont().deriveFont(Font.BOLD, 10.5f));
        capLbl.setForeground(UiTheme.TEXT_SECONDARY);

        titleLabel.setFont(titleLabel.getFont().deriveFont(Font.BOLD, 12.5f));
        titleLabel.setForeground(UiTheme.TEXT_PRIMARY);

        subLabel.setFont(subLabel.getFont().deriveFont(Font.PLAIN, 11.5f));
        subLabel.setForeground(UiTheme.TEXT_SECONDARY);

        box.add(capLbl, BorderLayout.NORTH);
        box.add(titleLabel, BorderLayout.CENTER);
        box.add(subLabel, BorderLayout.SOUTH);
        return box;
    }

    private JPanel buildCenterContent() {
        JPanel wrapper = new JPanel(new BorderLayout(12, 0));
        wrapper.setOpaque(false);
        wrapper.add(buildLogTable(), BorderLayout.CENTER);

        JPanel mapCard = UiTheme.createCardPanel(new BorderLayout(0, 6));
        mapCard.setBorder(BorderFactory.createEmptyBorder(10, 12, 10, 12));
        mapCard.setPreferredSize(new Dimension(RIGHT_COL_WIDTH, 225));
        mapCard.add(UiTheme.createSectionHeader(
                "Sơ đồ mặt bằng kiểm soát cửa", null), BorderLayout.NORTH);
        mapCard.add(floorPlanPanel, BorderLayout.CENTER);
        wrapper.add(mapCard, BorderLayout.EAST);
        return wrapper;
    }

    private void selectAreaById(String areaId) {
        if (areaId == null) {
            return;
        }
        for (int j = 0; j < areaCombo.getItemCount(); j++) {
            if (areaId.equals(areaCombo.getItemAt(j).id)) {
                areaCombo.setSelectedIndex(j);
                break;
            }
        }
        highlightSelectedZoneButton();
    }

    private JPanel buildLogTable() {
        JPanel tableCard = UiTheme.createCardPanel(new BorderLayout(0, 6));
        JTable table = new JTable(tableModel);
        UiTheme.styleTable(table);
        UiTheme.enableTableSorting(table, 0, SortOrder.DESCENDING, "Chi tiết");
        UiTheme.applyColumnWidths(table, 132, 118, 96, 74, 132, 220);
        tableCard.add(UiTheme.createTableSectionHeader(
                "Nhật ký kiểm soát ra vào khu vực",
                "Lịch sử các lượt quẹt thẻ qua cửa kèm mã lý do cho phép hoặc từ chối",
                table), BorderLayout.NORTH);
        JScrollPane scrollPane = UiTheme.createTableScrollPane(table, 10, "Chưa có lượt quẹt thẻ kiểm tra nào");
        tableCard.add(scrollPane, BorderLayout.CENTER);
        return tableCard;
    }

    private void setAttemptTimeOffset(int daysOffset) {
        LocalDateTime dt = LocalDateTime.now().plusDays(daysOffset);
        attemptTimeField.setText(dt.format(UiTheme.DATE_TIME_FMT));
    }

    private void syncQuickCardControls() {
        SelectOption opt = (SelectOption) cardCombo.getSelectedItem();
        doorSignal.reset();
        if (opt == null) {
            cardVisual.setCard(null, null, (byte[]) null);
            contextCardTitleLabel.setText("Chưa chọn thẻ");
            contextCardSubLabel.setText("Chọn thẻ nhân viên để kiểm tra");
            return;
        }
        VirtualCard card = cardProvider.findByCardId(opt.id).orElse(null);
        if (card == null) {
            cardVisual.setCard(null, null, (byte[]) null);
            contextCardTitleLabel.setText(opt.id + " · Không tìm thấy");
            contextCardSubLabel.setText("Thẻ không tồn tại trong hệ thống");
            return;
        }
        Employee emp = employeeProvider.findById(card.getEmployeeId()).orElse(null);
        cardVisual.setCard(emp, card, photoService);

        String empDesc = emp != null ? emp.getFullName() + " (" + emp.getDepartment() + ")" : card.getEmployeeId();
        contextCardTitleLabel.setText(card.getCardId() + " · " + card.getStatus());
        contextCardSubLabel.setText(empDesc + " · PIN: " + (card.isPinVerified() ? "OK" : "Chưa")
                + " · AES/RSA: " + (card.isCryptoVerified() ? "OK" : "-"));

        updatingControls = true;
        quickStatusCombo.setSelectedItem(card.getStatus());
        quickPinBox.setSelected(card.isPinVerified());
        quickCryptoBox.setSelected(card.isCryptoVerified());
        updatingControls = false;
    }

    private void highlightSelectedZoneButton() {
        SelectOption current = (SelectOption) areaCombo.getSelectedItem();
        String activeId = current != null ? current.id : null;
        floorPlanPanel.setSelectedArea(activeId);
        if (current == null) {
            contextAreaTitleLabel.setText("Chưa chọn khu vực");
            contextAreaSubLabel.setText("Chọn khu vực hoặc nhấn trên sơ đồ");
            return;
        }
        contextAreaTitleLabel.setText(current.label);
        Area matched = null;
        for (Area a : policyProvider.findAllAreas()) {
            if (current.id.equals(a.getAreaId())) {
                matched = a;
                break;
            }
        }
        if (matched != null) {
            contextAreaSubLabel.setText("Mã vùng #" + matched.getAreaCode() + " · Mức bảo mật " + matched.getSecurityLevel());
        } else {
            contextAreaSubLabel.setText("Mã khu vực: " + current.id);
        }
    }

    private void applyQuickCardControls() {
        if (updatingControls) {
            return;
        }
        SelectOption opt = (SelectOption) cardCombo.getSelectedItem();
        if (opt == null) {
            return;
        }
        VirtualCard card = cardProvider.findByCardId(opt.id).orElse(null);
        if (card == null) {
            return;
        }
        try {
            requireAdmin.run();
            CardStatus targetStatus = (CardStatus) quickStatusCombo.getSelectedItem();
            boolean syncedChip = false;
            if (lifecycle != null) {
                CardLifecycleService.CardStatusSyncHook syncHook = null;
                if (simulatorGateway != null && simulatorGateway.isConnected()) {
                    syncHook = (id, status) -> {
                        CardGateway.CardGatewayResult chipResult = simulatorGateway.setCardStatus(id, status);
                        onGatewayActivity.run();
                        if (!chipResult.isSuccess()) {
                            throw new IllegalStateException(
                                    "Không thể đồng bộ trạng thái thẻ lên jcsl: " + chipResult.getMessage());
                        }
                    };
                    syncedChip = card.getStatus() != targetStatus;
                }
                lifecycle.changeStatus(card.getCardId(), targetStatus, syncHook);
            } else {
                card.setStatus(targetStatus);
                if (targetStatus != CardStatus.ACTIVE) {
                    card.setPinVerified(false);
                    card.setCryptoVerified(false);
                }
            }
            refreshData();
            onCardStateChanged.run();
            String scope = syncedChip ? "jcsl và host" : "host";
            UiTheme.setNeutralBanner(decisionBanner,
                    "Đã cập nhật trạng thái " + scope + " cho " + card.getCardId() + ": " + targetStatus);
        } catch (Exception ex) {
            syncQuickCardControls();
            UiTheme.setBanner(decisionBanner, false, ex.getMessage());
        }
    }

    private void runEvaluation() {
        SelectOption cardOpt = (SelectOption) cardCombo.getSelectedItem();
        SelectOption areaOpt = (SelectOption) areaCombo.getSelectedItem();
        if (cardOpt == null || areaOpt == null) {
            UiTheme.setBanner(decisionBanner, false, "Vui lòng chọn đầy đủ thẻ và khu vực.");
            return;
        }
        LocalDateTime attemptTime;
        try {
            if (!adminScope) {
                attemptTime = LocalDateTime.now();
                attemptTimeField.setText(attemptTime.format(UiTheme.DATE_TIME_FMT));
            } else {
                attemptTime = UiTheme.parseDateTime(attemptTimeField.getText());
            }
        } catch (IllegalArgumentException ex) {
            UiTheme.setBanner(decisionBanner, false, ex.getMessage());
            return;
        }

        AccessAttemptLog log = accessControlService.evaluateAccess(
                cardOpt.id,
                areaOpt.id,
                attemptTime,
                securityCheckEnabled.getAsBoolean());

        boolean allowed = log.getDecision() == AccessDecision.ALLOW;
        String prefix = allowed ? "CHO PHÉP VÀO CỬA (ALLOW)" : "TỪ CHỐI TRUY CẬP (DENY)";
        UiTheme.setBanner(decisionBanner, allowed,
                prefix + " — [" + log.getReasonCode().name() + "] " + log.getReasonDetail());
        cardVisual.triggerScanFeedback(allowed);
        doorSignal.showDecision(allowed, areaOpt.id + " · " + log.getReasonCode().name());
        floorPlanPanel.flashDecision(areaOpt.id, allowed);
        ToastManager.show(
                this,
                allowed ? ToastManager.Type.SUCCESS : ToastManager.Type.WARNING,
                allowed ? "Mở cửa thành công · " + areaOpt.id : "Từ chối truy cập · " + areaOpt.id,
                log.getReasonCode().name() + " — " + log.getReasonDetail());
        refreshLogs();
        onGatewayActivity.run();
    }

    public String getSelectedCardId() {
        Object selected = cardCombo.getSelectedItem();
        return selected instanceof SelectOption ? ((SelectOption) selected).id : null;
    }

    public final void refreshData() {
        String prevCard = cardCombo.getSelectedItem() instanceof SelectOption
                ? ((SelectOption) cardCombo.getSelectedItem()).id
                : null;
        String prevArea = areaCombo.getSelectedItem() instanceof SelectOption
                ? ((SelectOption) areaCombo.getSelectedItem()).id
                : null;

        List<SelectOption> cardOptions = new ArrayList<>();
        for (VirtualCard card : cardProvider.findAll()) {
            if (!adminScope && (restrictedEmployeeId == null || !restrictedEmployeeId.equals(card.getEmployeeId()))) {
                continue;
            }
            String empInfo = employeeProvider.findById(card.getEmployeeId())
                    .map(Employee::getFullName)
                    .orElse(card.getEmployeeId());
            cardOptions.add(new SelectOption(
                    card.getCardId(),
                    card.getCardId() + " — " + empInfo + " [" + card.getStatus() + "]"));
        }
        cardCombo.setItems(cardOptions);
        if (prevCard != null) {
            cardCombo.selectByPredicate(opt -> prevCard.equals(opt.id));
        }

        areaCombo.removeAllItems();
        for (Area area : policyProvider.findAllAreas()) {
            areaCombo.addItem(new SelectOption(
                    area.getAreaId(),
                    area.getAreaId() + " — " + area.getAreaName()));
        }

        restoreSelection(areaCombo, prevArea);
        highlightSelectedZoneButton();
        syncQuickCardControls();
        refreshLogs();
    }

    private void refreshLogs() {
        tableModel.setRowCount(0);
        List<AccessAttemptLog> logs = new ArrayList<>(accessControlService.listAllLogs());
        Collections.reverse(logs);
        for (AccessAttemptLog log : logs) {
            if (!adminScope && (restrictedEmployeeId == null || !restrictedEmployeeId.equals(log.getEmployeeId()))) {
                continue;
            }
            String empTag = log.getEmployeeId() == null ? "-" : log.getEmployeeId();
            String ruleHint = log.getMatchedRuleId() != null ? " [" + log.getMatchedRuleId() + "]" : "";
            tableModel.addRow(new Object[] {
                    log.getAttemptTime().format(UiTheme.DATE_TIME_FMT),
                    log.getCardId() + " · " + empTag,
                    log.getAreaId(),
                    log.getDecision().name(),
                    log.getReasonCode().name(),
                    log.getReasonDetail() + ruleHint
            });
        }
    }

    private static void restoreSelection(JComboBox<SelectOption> combo, String id) {
        if (id == null) {
            return;
        }
        for (int i = 0; i < combo.getItemCount(); i++) {
            if (id.equals(combo.getItemAt(i).id)) {
                combo.setSelectedIndex(i);
                return;
            }
        }
    }

    private static final class SelectOption {
        final String id;
        final String label;

        SelectOption(String id, String label) {
            this.id = id;
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    private static final class DoorSignalBadge extends JPanel {
        private enum State { IDLE, ALLOW, DENY }

        private State state = State.IDLE;
        private String subtitle = "Chọn khu vực và nhấn Quẹt thẻ kiểm tra";
        private double pulseProgress = 0.0;
        private long pulseStartMs = 0L;
        private final Timer pulseTimer;

        DoorSignalBadge() {
            setOpaque(false);
            setPreferredSize(new Dimension(320, 48));

            pulseTimer = new Timer(16, e -> {
                if (!isShowing()) {
                    pulseProgress = 0.0;
                    ((Timer) e.getSource()).stop();
                    return;
                }
                double elapsed = System.currentTimeMillis() - pulseStartMs;
                pulseProgress = Math.min(1.0, elapsed / 900.0);
                if (pulseProgress >= 1.0) {
                    pulseProgress = 0.0;
                    ((Timer) e.getSource()).stop();
                }
                repaint();
            });
            pulseTimer.setRepeats(true);

            addHierarchyListener(e -> {
                if ((e.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) != 0 && !isShowing()) {
                    pulseTimer.stop();
                }
            });
        }

        void reset() {
            state = State.IDLE;
            subtitle = "Chọn khu vực và nhấn Quẹt thẻ kiểm tra";
            pulseProgress = 0.0;
            pulseTimer.stop();
            repaint();
        }

        void showDecision(boolean allowed, String detail) {
            state = allowed ? State.ALLOW : State.DENY;
            subtitle = (detail == null || detail.isBlank()) ? (allowed ? "Truy cập hợp lệ" : "Không đủ quyền") : detail;
            pulseStartMs = System.currentTimeMillis();
            pulseProgress = 0.001;
            if (isShowing() && !pulseTimer.isRunning()) {
                pulseTimer.start();
            } else if (!isShowing()) {
                pulseProgress = 0.0;
            }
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

            Color bg;
            Color border;
            Color accent;
            Color titleColor;
            String title;
            if (state == State.ALLOW) {
                bg = UiTheme.COLOR_ALLOW_BG;
                border = UiTheme.isDarkMode() ? UiTheme.SUCCESS : new Color(134, 239, 172);
                accent = UiTheme.SUCCESS;
                titleColor = UiTheme.COLOR_ALLOW_FG;
                title = "MỞ CỬA · CHO PHÉP";
            } else if (state == State.DENY) {
                bg = UiTheme.COLOR_DENY_BG;
                border = UiTheme.isDarkMode() ? UiTheme.DANGER : new Color(252, 165, 165);
                accent = UiTheme.DANGER;
                titleColor = UiTheme.COLOR_DENY_FG;
                title = "KHÓA CỬA · TỪ CHỐI";
            } else {
                bg = UiTheme.ZEBRA_ROW;
                border = UiTheme.CARD_BORDER;
                accent = UiTheme.TEXT_SECONDARY;
                titleColor = UiTheme.TEXT_PRIMARY;
                title = "TRẠNG THÁI CỬA · CHỜ QUẸT";
            }

            g2.setColor(bg);
            g2.fillRoundRect(0, 0, w - 1, h - 1, 12, 12);
            g2.setColor(border);
            g2.drawRoundRect(0, 0, w - 1, h - 1, 12, 12);

            int bx = 12;
            int by = (h - 28) / 2;
            int bSize = 28;
            if (pulseProgress > 0.0 && pulseProgress < 1.0) {
                int extra = (int) Math.round(pulseProgress * 12);
                int pa = Math.max(0, Math.min(255, (int) Math.round((1.0 - pulseProgress) * 160)));
                g2.setColor(new Color(accent.getRed(), accent.getGreen(), accent.getBlue(), pa));
                g2.drawOval(bx - extra / 2, by - extra / 2, bSize + extra, bSize + extra);
            }
            g2.setColor(accent);
            g2.fillOval(bx, by, bSize, bSize);

            // Vector door lock/unlock inside beacon
            g2.setColor(Color.WHITE);
            g2.setStroke(new BasicStroke(1.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            int ix = bx + 8;
            int iy = by + 7;
            g2.drawRoundRect(ix + 1, iy + 6, 10, 7, 2, 2);
            if (state == State.ALLOW) {
                g2.drawArc(ix + 3, iy, 6, 7, 0, 135);
            } else {
                g2.drawArc(ix + 3, iy + 1, 6, 7, 0, 180);
            }

            Font base = getFont() != null ? getFont() : UiTheme.resolveCrispFont(12);
            g2.setFont(base.deriveFont(Font.BOLD, 12f));
            g2.setColor(titleColor);
            FontMetrics tfm = g2.getFontMetrics();
            g2.drawString(title, bx + bSize + 10, 19);

            g2.setFont(base.deriveFont(Font.PLAIN, 11f));
            g2.setColor(UiTheme.TEXT_SECONDARY);
            FontMetrics sfm = g2.getFontMetrics();
            int avail = Math.max(40, w - (bx + bSize + 20));
            String sub = subtitle;
            if (sfm.stringWidth(sub) > avail) {
                while (sub.length() > 3 && sfm.stringWidth(sub + "...") > avail) {
                    sub = sub.substring(0, sub.length() - 1);
                }
                sub = sub + "...";
            }
            g2.drawString(sub, bx + bSize + 10, Math.min(h - 8, 19 + tfm.getHeight() - 1));
            g2.dispose();
        }
    }
}
