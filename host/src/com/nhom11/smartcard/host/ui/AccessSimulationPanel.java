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
import javax.swing.Timer;
import javax.swing.table.DefaultTableModel;

/**
 * Swing panel for interactive area access simulation and attempt audit log.
 */
public class AccessSimulationPanel extends JPanel {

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
    private final JPanel zoneButtonsPanel = new JPanel(UiTheme.createWrapLayout(FlowLayout.LEFT, 6, 3));
    private final DateTimePickerField attemptTimeField = new DateTimePickerField(DateTimePickerField.Mode.DATE_TIME, 19);
    private final JComboBox<CardStatus> quickStatusCombo = new JComboBox<>(CardStatus.values());
    private final JCheckBox quickPinBox = new JCheckBox("PIN đã xác thực");
    private final JCheckBox quickCryptoBox = new JCheckBox("AES/RSA hợp lệ");
    private final JLabel quickControlLabel = new JLabel("Điều chỉnh thẻ:");
    private final JPanel quickPanel = new JPanel(UiTheme.createWrapLayout(FlowLayout.LEFT, 8, 4));
    private final JPanel timeButtons = new JPanel(UiTheme.createWrapLayout(FlowLayout.LEFT, 6, 4));

    private final SmartCardVisualPanel cardVisual = new SmartCardVisualPanel();
    private final DoorSignalBadge doorSignal = new DoorSignalBadge();
    private final JLabel decisionBanner = new JLabel("Chọn thẻ, khu vực, thời điểm và nhấn Kiểm tra ra vào.");
    private final DefaultTableModel tableModel = UiTheme.readOnlyTableModel(
            "Mã log", "Mã thẻ", "Mã NV", "Khu vực", "Thời điểm", "Kết quả", "Mã lý do", "Quy tắc khớp", "Chi tiết");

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
        pageBody.add(buildLogTable(), BorderLayout.CENTER);
        add(UiTheme.wrapScrollablePage(pageBody), BorderLayout.CENTER);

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
        formCard.add(UiTheme.createSectionHeader(
                "Kiểm soát ra vào khu vực",
                "Chọn thẻ nhân viên và khu vực cửa cần kiểm tra quyền truy cập"), BorderLayout.NORTH);

        JPanel form = new JPanel(new GridBagLayout());
        form.setOpaque(false);
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(5, 4, 5, 8);
        gbc.anchor = GridBagConstraints.WEST;

        gbc.gridx = 0;
        gbc.gridy = 0;
        form.add(new JLabel("Thẻ nhân viên:"), gbc);

        gbc.gridx = 1;
        gbc.fill = GridBagConstraints.HORIZONTAL;
        gbc.weightx = 1.0;
        cardCombo.addSelectionListener(this::syncQuickCardControls);
        form.add(cardCombo, gbc);

        gbc.gridx = 2;
        gbc.fill = GridBagConstraints.NONE;
        gbc.weightx = 0.0;
        form.add(new JLabel("Khu vực:"), gbc);

        gbc.gridx = 3;
        gbc.fill = GridBagConstraints.HORIZONTAL;
        gbc.weightx = 1.0;
        areaCombo.setPreferredSize(new Dimension(200, 34));
        areaCombo.addActionListener(e -> {
            highlightSelectedZoneButton();
            doorSignal.reset();
        });
        form.add(areaCombo, gbc);

        gbc.gridx = 0;
        gbc.gridy = 1;
        gbc.fill = GridBagConstraints.NONE;
        gbc.weightx = 0.0;
        form.add(new JLabel("Chọn nhanh cửa:"), gbc);

        gbc.gridx = 1;
        gbc.gridwidth = 3;
        gbc.fill = GridBagConstraints.BOTH;
        zoneButtonsPanel.setOpaque(false);
        form.add(zoneButtonsPanel, gbc);

        gbc.gridx = 0;
        gbc.gridy = 2;
        gbc.gridwidth = 1;
        gbc.fill = GridBagConstraints.NONE;
        gbc.weightx = 0.0;
        form.add(new JLabel("Thời điểm:"), gbc);

        gbc.gridx = 1;
        gbc.fill = GridBagConstraints.HORIZONTAL;
        gbc.weightx = 1.0;
        attemptTimeField.setText(LocalDateTime.now().format(UiTheme.DATE_TIME_FMT));
        attemptTimeField.setPreferredSize(new Dimension(170, 34));
        form.add(attemptTimeField, gbc);

        JButton nowBtn = new JButton("Hiện tại");
        UiTheme.styleSecondaryButton(nowBtn);
        nowBtn.addActionListener(e -> setAttemptTimeOffset(0));
        JButton futureBtn = new JButton("+3 ngày");
        UiTheme.styleSecondaryButton(futureBtn);
        futureBtn.addActionListener(e -> setAttemptTimeOffset(3));
        JButton pastBtn = new JButton("-3 ngày");
        UiTheme.styleSecondaryButton(pastBtn);
        pastBtn.addActionListener(e -> setAttemptTimeOffset(-3));

        timeButtons.setOpaque(false);
        timeButtons.add(nowBtn);
        timeButtons.add(futureBtn);
        timeButtons.add(pastBtn);

        gbc.gridx = 2;
        gbc.gridwidth = 2;
        gbc.fill = GridBagConstraints.BOTH;
        form.add(timeButtons, gbc);

        gbc.gridx = 0;
        gbc.gridy = 3;
        gbc.gridwidth = 1;
        gbc.fill = GridBagConstraints.NONE;
        gbc.weightx = 0.0;
        form.add(quickControlLabel, gbc);

        quickPanel.setOpaque(false);
        quickPanel.add(quickStatusCombo);
        quickPinBox.setOpaque(false);
        quickPinBox.setEnabled(false);
        quickPinBox.setToolTipText("Trạng thái PIN được quản lý thực qua mục Thẻ & PIN");
        quickCryptoBox.setOpaque(false);
        quickCryptoBox.setEnabled(false);
        quickCryptoBox.setToolTipText("Trạng thái AES/RSA được xác minh qua mục Bảo mật");
        quickPanel.add(quickPinBox);
        quickPanel.add(quickCryptoBox);
        JButton applyCardBtn = new JButton("Áp dụng trạng thái");
        UiTheme.styleSecondaryButton(applyCardBtn);
        applyCardBtn.addActionListener(e -> applyQuickCardControls());
        quickPanel.add(applyCardBtn);

        gbc.gridx = 1;
        gbc.gridwidth = 3;
        gbc.fill = GridBagConstraints.BOTH;
        form.add(quickPanel, gbc);

        JButton evaluateBtn = new JButton("QUẸT THẺ KIỂM TRA RA VÀO");
        UiTheme.stylePrimaryButton(evaluateBtn);
        evaluateBtn.setPreferredSize(new Dimension(240, 40));
        evaluateBtn.addActionListener(e -> runEvaluation());

        gbc.gridx = 1;
        gbc.gridy = 4;
        gbc.gridwidth = 3;
        gbc.fill = GridBagConstraints.NONE;
        form.add(evaluateBtn, gbc);

        formCard.add(form, BorderLayout.CENTER);

        JPanel previewCard = UiTheme.createCardPanel(new BorderLayout(0, 8));
        previewCard.add(UiTheme.createCardPreviewHeader("Thẻ đang kiểm tra", cardVisual), BorderLayout.NORTH);
        previewCard.add(cardVisual, BorderLayout.CENTER);
        previewCard.add(doorSignal, BorderLayout.SOUTH);

        topWrapper.add(formCard, BorderLayout.CENTER);
        topWrapper.add(previewCard, BorderLayout.EAST);
        return topWrapper;
    }

    private JPanel buildLogTable() {
        JPanel tableCard = UiTheme.createCardPanel(new BorderLayout(0, 6));
        tableCard.add(UiTheme.createSectionHeader(
                "Nhật ký kiểm soát ra vào khu vực",
                "Lịch sử các lượt quẹt thẻ qua cửa kèm mã lý do cho phép hoặc từ chối"), BorderLayout.NORTH);
        JTable table = new JTable(tableModel);
        UiTheme.styleTable(table);
        UiTheme.enableTableSorting(table, 4, SortOrder.DESCENDING, "Chi tiết");
        JScrollPane scrollPane = UiTheme.createTableScrollPane(table, 10);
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
            return;
        }
        VirtualCard card = cardProvider.findByCardId(opt.id).orElse(null);
        if (card == null) {
            cardVisual.setCard(null, null, (byte[]) null);
            return;
        }
        Employee emp = employeeProvider.findById(card.getEmployeeId()).orElse(null);
        cardVisual.setCard(emp, card, photoService);

        updatingControls = true;
        quickStatusCombo.setSelectedItem(card.getStatus());
        quickPinBox.setSelected(card.isPinVerified());
        quickCryptoBox.setSelected(card.isCryptoVerified());
        updatingControls = false;
    }

    private void rebuildZoneButtons() {
        zoneButtonsPanel.removeAll();
        for (int i = 0; i < areaCombo.getItemCount(); i++) {
            SelectOption opt = areaCombo.getItemAt(i);
            ZoneChipButton zBtn = new ZoneChipButton(opt.id, opt.label);
            zBtn.addActionListener(e -> {
                for (int j = 0; j < areaCombo.getItemCount(); j++) {
                    if (opt.id.equals(areaCombo.getItemAt(j).id)) {
                        areaCombo.setSelectedIndex(j);
                        break;
                    }
                }
                highlightSelectedZoneButton();
            });
            zoneButtonsPanel.add(zBtn);
        }
        highlightSelectedZoneButton();
        zoneButtonsPanel.revalidate();
        zoneButtonsPanel.repaint();
    }

    private void highlightSelectedZoneButton() {
        SelectOption current = (SelectOption) areaCombo.getSelectedItem();
        String activeId = current != null ? current.id : null;
        for (Component comp : zoneButtonsPanel.getComponents()) {
            if (comp instanceof ZoneChipButton) {
                ZoneChipButton chip = (ZoneChipButton) comp;
                chip.setSelectedChip(activeId != null && activeId.equals(chip.areaId));
            }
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
        rebuildZoneButtons();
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
            tableModel.addRow(new Object[] {
                    log.getLogId(),
                    log.getCardId(),
                    log.getEmployeeId() == null ? "-" : log.getEmployeeId(),
                    log.getAreaId(),
                    log.getAttemptTime().format(UiTheme.DATE_TIME_FMT),
                    log.getDecision().name(),
                    log.getReasonCode().name(),
                    log.getMatchedRuleId() == null ? "-" : log.getMatchedRuleId(),
                    log.getReasonDetail()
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

    private static final class ZoneChipButton extends JButton {
        final String areaId;
        private boolean selectedChip = false;
        private float hover = 0f;
        private boolean hovering = false;
        private final Timer hoverTimer;

        ZoneChipButton(String areaId, String label) {
            super(label);
            this.areaId = areaId;
            setIconTextGap(6);
            setFont(getFont().deriveFont(Font.BOLD, 11.5f));
            setOpaque(false);
            setContentAreaFilled(false);
            setBorderPainted(false);
            setFocusPainted(false);
            setBorder(BorderFactory.createEmptyBorder(4, 10, 4, 11));
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));

            hoverTimer = new Timer(16, e -> {
                if (!isShowing()) {
                    hover = hovering ? 1f : 0f;
                    ((Timer) e.getSource()).stop();
                    return;
                }
                float target = hovering ? 1f : 0f;
                float diff = target - hover;
                if (Math.abs(diff) <= 0.05f) {
                    hover = target;
                    ((Timer) e.getSource()).stop();
                } else {
                    hover += diff * 0.25f;
                }
                repaint();
            });
            hoverTimer.setRepeats(true);

            addMouseListener(new MouseAdapter() {
                @Override
                public void mouseEntered(MouseEvent e) {
                    hovering = true;
                    if (isShowing() && !hoverTimer.isRunning()) {
                        hoverTimer.start();
                    }
                }

                @Override
                public void mouseExited(MouseEvent e) {
                    hovering = false;
                    if (isShowing() && !hoverTimer.isRunning()) {
                        hoverTimer.start();
                    }
                }
            });

            addHierarchyListener(e -> {
                if ((e.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) != 0 && !isShowing()) {
                    hoverTimer.stop();
                }
            });

            updateAppearance();
        }

        void setSelectedChip(boolean selected) {
            this.selectedChip = selected;
            updateAppearance();
            repaint();
        }

        private void updateAppearance() {
            Color fg = selectedChip ? Color.WHITE : UiTheme.TEXT_PRIMARY;
            setForeground(fg);
            setIcon(new DoorChipIcon(selectedChip, fg));
        }

        @Override
        public Dimension getPreferredSize() {
            Dimension d = super.getPreferredSize();
            return new Dimension(d.width, 28);
        }

        @Override
        public Dimension getMinimumSize() {
            return getPreferredSize();
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int w = getWidth();
            int h = getHeight();
            int arc = 18;

            if (selectedChip) {
                g2.setPaint(new GradientPaint(0, 0, new Color(29, 78, 216), w, h, new Color(37, 99, 235)));
                g2.fillRoundRect(0, 0, w - 1, h - 1, arc, arc);
            } else {
                Color bg = UiTheme.blendColor(Color.WHITE, new Color(239, 246, 255), hover);
                Color border = UiTheme.blendColor(new Color(203, 213, 225), new Color(147, 197, 253), hover);
                g2.setColor(bg);
                g2.fillRoundRect(0, 0, w - 1, h - 1, arc, arc);
                g2.setColor(border);
                g2.drawRoundRect(0, 0, w - 1, h - 1, arc, arc);
            }
            g2.dispose();
            super.paintComponent(g);
        }
    }

    private static final class DoorChipIcon implements Icon {
        private final boolean unlockedStyle;
        private final Color color;

        DoorChipIcon(boolean unlockedStyle, Color color) {
            this.unlockedStyle = unlockedStyle;
            this.color = color;
        }

        @Override
        public int getIconWidth() {
            return 13;
        }

        @Override
        public int getIconHeight() {
            return 13;
        }

        @Override
        public void paintIcon(Component c, Graphics g, int x, int y) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(color);
            g2.setStroke(new BasicStroke(1.4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g2.drawRoundRect(x + 2, y + 6, 9, 6, 2, 2);
            if (unlockedStyle) {
                g2.drawArc(x + 4, y + 1, 5, 6, 0, 140);
            } else {
                g2.drawArc(x + 4, y + 2, 5, 6, 0, 180);
            }
            g2.dispose();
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
            String title;
            if (state == State.ALLOW) {
                bg = new Color(236, 253, 245);
                border = new Color(134, 239, 172);
                accent = new Color(22, 163, 74);
                title = "MỞ CỬA · CHO PHÉP";
            } else if (state == State.DENY) {
                bg = new Color(254, 242, 242);
                border = new Color(252, 165, 165);
                accent = new Color(220, 38, 38);
                title = "KHÓA CỬA · TỪ CHỐI";
            } else {
                bg = new Color(248, 250, 252);
                border = UiTheme.CARD_BORDER;
                accent = new Color(100, 116, 139);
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
            g2.setColor(state == State.IDLE ? UiTheme.TEXT_PRIMARY : accent.darker());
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
