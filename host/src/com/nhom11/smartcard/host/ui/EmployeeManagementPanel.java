package com.nhom11.smartcard.host.ui;

import com.nhom11.smartcard.host.model.CardStatus;
import com.nhom11.smartcard.host.model.Employee;
import com.nhom11.smartcard.host.model.VirtualCard;
import com.nhom11.smartcard.host.provider.VirtualCardProvider;
import com.nhom11.smartcard.host.service.CardPhotoService;
import com.nhom11.smartcard.host.service.EmployeeManagementService;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridLayout;
import java.awt.RenderingHints;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Supplier;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.SortOrder;
import javax.swing.SwingConstants;
import javax.swing.table.DefaultTableModel;

/**
 * Swing panel for US05: employee profile management (CRUD, search, and 16 KiB card photo view/upload).
 */
public final class EmployeeManagementPanel extends JPanel {

    private final EmployeeManagementService employeeService;
    private final VirtualCardProvider cardProvider;
    private final CardPhotoService photoService;
    private final Runnable onEmployeesChanged;
    private final Supplier<List<String>> departmentsSupplier;
    private final Supplier<List<String>> positionsSupplier;
    private final Consumer<String> onEmployeeIdentityUpdated;

    private final JTextField searchField = new JTextField(18);
    private final JComboBox<String> statusFilterCombo = new JComboBox<>(
            new String[] { "Tất cả trạng thái", "Đang làm việc", "Ngừng làm việc" });
    private final JButton addBtn = new JButton("Thêm nhân viên");
    private final JButton editBtn = new JButton("Sửa hồ sơ");
    private final JButton toggleActiveBtn = new JButton("Ngừng / Kích hoạt");
    private final JButton deleteBtn = new JButton("Xóa nhân viên");

    private final DefaultTableModel tableModel = UiTheme.readOnlyTableModel(
            "Mã NV", "Họ tên", "Phòng ban", "Chức vụ", "Trạng thái", "Thẻ liên kết");
    private final JTable table = new JTable(tableModel);
    private final List<Employee> visibleEmployees = new ArrayList<>();

    private final SemanticPillLabel detailStatusPill = new SemanticPillLabel("-");
    private final SemanticPillLabel detailIdPill = new SemanticPillLabel("-");
    private final JLabel detailNameLabel = new JLabel("-");
    private final JLabel detailHeadlineSubLabel = new JLabel("-");
    private final JLabel detailDeptLabel = new JLabel("-");
    private final JLabel detailPosLabel = new JLabel("-");
    private final JLabel detailStatusLabel = new JLabel("-");
    private final JLabel detailCardLabel = new JLabel("-");
    private final JLabel detailIssuedLabel = new JLabel("Chưa cấp thẻ");
    private final SecurityTile cardValidityTile = new SecurityTile("Hiệu lực thẻ");
    private final SecurityTile pinStateTile = new SecurityTile("Xác thực PIN");
    private final SecurityTile cryptoStateTile = new SecurityTile("Bảo mật chip");
    private final EmployeePhotoWidget photoWidget;
    private final JLabel statusBanner = new JLabel("Quản lý hồ sơ nhân viên.");

    private boolean adminScope = false;
    private boolean refreshing = false;

    public EmployeeManagementPanel(
            EmployeeManagementService employeeService,
            VirtualCardProvider cardProvider,
            CardPhotoService photoService,
            Runnable onGatewayActivity,
            Runnable onEmployeesChanged) {
        this(employeeService, cardProvider, photoService, onGatewayActivity, onEmployeesChanged, null, null, null);
    }

    public EmployeeManagementPanel(
            EmployeeManagementService employeeService,
            VirtualCardProvider cardProvider,
            CardPhotoService photoService,
            Runnable onGatewayActivity,
            Runnable onEmployeesChanged,
            Consumer<String> onEmployeeIdentityUpdated) {
        this(employeeService, cardProvider, photoService, onGatewayActivity, onEmployeesChanged,
                onEmployeeIdentityUpdated, null, null);
    }

    public EmployeeManagementPanel(
            EmployeeManagementService employeeService,
            VirtualCardProvider cardProvider,
            CardPhotoService photoService,
            Runnable onGatewayActivity,
            Runnable onEmployeesChanged,
            Consumer<String> onEmployeeIdentityUpdated,
            Supplier<List<String>> departmentsSupplier,
            Supplier<List<String>> positionsSupplier) {
        this.employeeService = employeeService;
        this.cardProvider = cardProvider;
        this.photoService = photoService;
        this.onEmployeesChanged = onEmployeesChanged;
        this.onEmployeeIdentityUpdated = onEmployeeIdentityUpdated;
        this.departmentsSupplier = departmentsSupplier;
        this.positionsSupplier = positionsSupplier;
        this.photoWidget = photoService != null
                ? new EmployeePhotoWidget(photoService, onGatewayActivity)
                : null;

        setLayout(new BorderLayout(10, 10));
        setBackground(UiTheme.APP_BG);
        setBorder(BorderFactory.createEmptyBorder(10, 12, 10, 12));

        statusBanner.setFont(statusBanner.getFont().deriveFont(Font.BOLD, 13f));
        UiTheme.setNeutralBanner(statusBanner, "Chọn nhân viên để xem chi tiết, cập nhật hồ sơ hoặc nạp ảnh thẻ.");
        add(statusBanner, BorderLayout.NORTH);

        JPanel pageBody = new JPanel(new BorderLayout(0, 10));
        pageBody.setBackground(UiTheme.APP_BG);
        pageBody.add(buildToolbar(), BorderLayout.NORTH);
        pageBody.add(buildCenterArea(), BorderLayout.CENTER);
        add(UiTheme.wrapScrollablePage(pageBody), BorderLayout.CENTER);

        refreshData();
    }

    /** Restricts write controls to ADMIN sessions. */
    public void setScope(boolean admin) {
        this.adminScope = admin;
        addBtn.setEnabled(admin);
        editBtn.setEnabled(admin);
        toggleActiveBtn.setEnabled(admin);
        deleteBtn.setEnabled(admin);
        refreshData();
    }

    /** Reloads employee rows from SQLite while keeping selection when possible. */
    public void refreshData() {
        if (refreshing) {
            return;
        }
        refreshing = true;
        try {
            String prevId = getSelectedEmployeeId();
            visibleEmployees.clear();
            tableModel.setRowCount(0);

            String keyword = searchField.getText();
            Boolean activeFilter = resolveActiveFilter();
            List<Employee> list = employeeService.search(keyword, activeFilter);
            for (Employee emp : list) {
                visibleEmployees.add(emp);
                tableModel.addRow(new Object[] {
                    emp.getEmployeeId(),
                    emp.getFullName(),
                    emp.getDepartment(),
                    emp.getPosition(),
                    emp.isActive() ? "Đang làm việc" : "Ngừng làm việc",
                    describeLinkedCards(emp.getEmployeeId())
                });
            }

            int targetRow = -1;
            if (prevId != null) {
                for (int i = 0; i < visibleEmployees.size(); i++) {
                    if (prevId.equals(visibleEmployees.get(i).getEmployeeId())) {
                        targetRow = i;
                        break;
                    }
                }
            }
            if (targetRow >= 0) {
                int viewRow = table.convertRowIndexToView(targetRow);
                if (viewRow >= 0) {
                    table.setRowSelectionInterval(viewRow, viewRow);
                }
            } else if (table.getRowCount() > 0) {
                table.setRowSelectionInterval(0, 0);
            }
        } finally {
            refreshing = false;
        }
        updateSelectedDetails();
    }

    private JPanel buildToolbar() {
        JPanel card = UiTheme.createCardPanel(new BorderLayout(0, 6));
        card.add(UiTheme.createSectionHeader("Quản lý hồ sơ nhân viên", null), BorderLayout.NORTH);

        JPanel wrapper = new JPanel();
        wrapper.setLayout(new BoxLayout(wrapper, BoxLayout.Y_AXIS));
        wrapper.setOpaque(false);

        UiTheme.styleField(searchField, 185);
        UiTheme.styleField(statusFilterCombo, 150);

        JPanel searchRow = new JPanel(UiTheme.createWrapLayout(FlowLayout.LEFT, 8, 4));
        searchRow.setOpaque(false);
        searchRow.add(new JLabel("Tìm kiếm:"));
        searchField.setToolTipText("Nhập mã NV, họ tên, phòng ban hoặc chức vụ");
        searchField.putClientProperty("JTextField.placeholderText", "Mã NV, họ tên, phòng ban...");
        searchField.addActionListener(e -> refreshData());
        searchRow.add(searchField);
        searchRow.add(new JLabel("Trạng thái:"));
        statusFilterCombo.addActionListener(e -> refreshData());
        searchRow.add(statusFilterCombo);

        JButton searchBtn = new JButton("Tìm kiếm");
        UiTheme.stylePrimaryButton(searchBtn);
        searchBtn.addActionListener(e -> refreshData());
        JButton clearBtn = new JButton("Xóa lọc");
        UiTheme.styleSecondaryButton(clearBtn);
        clearBtn.addActionListener(e -> {
            searchField.setText("");
            statusFilterCombo.setSelectedIndex(0);
            refreshData();
        });
        searchRow.add(searchBtn);
        searchRow.add(clearBtn);

        JPanel actionRow = new JPanel(UiTheme.createWrapLayout(FlowLayout.LEFT, 8, 4));
        actionRow.setOpaque(false);
        UiTheme.stylePrimaryButton(addBtn);
        UiTheme.styleSecondaryButton(editBtn);
        UiTheme.styleWarningButton(toggleActiveBtn);
        UiTheme.styleDangerButton(deleteBtn);
        addBtn.addActionListener(e -> openEmployeeDialog(null));
        editBtn.addActionListener(e -> {
            Employee selected = getSelectedEmployee();
            if (selected == null) {
                UiTheme.setBanner(statusBanner, false, "Vui lòng chọn một nhân viên cần sửa.");
                return;
            }
            openEmployeeDialog(selected);
        });
        toggleActiveBtn.addActionListener(e -> toggleSelectedEmployeeActive());
        deleteBtn.addActionListener(e -> deleteSelectedEmployee());

        actionRow.add(addBtn);
        actionRow.add(editBtn);
        actionRow.add(toggleActiveBtn);
        actionRow.add(deleteBtn);

        wrapper.add(searchRow);
        wrapper.add(actionRow);
        card.add(wrapper, BorderLayout.CENTER);
        return card;
    }

    private JSplitPane buildCenterArea() {
        UiTheme.styleTable(table);
        UiTheme.applyColumnWidths(table, 72, 150, 100, 118, 112, 165);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        UiTheme.enableTableSorting(table, 0, SortOrder.ASCENDING);
        table.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting() && !refreshing) {
                updateSelectedDetails();
            }
        });
        JPanel tableCard = UiTheme.createCardPanel(new BorderLayout(0, 6));
        tableCard.add(UiTheme.createTableSectionHeader("Danh sách nhân viên", null, table), BorderLayout.NORTH);
        JScrollPane tableScroll = UiTheme.createTableScrollPane(table, 10, "Chưa có nhân viên nào phù hợp bộ lọc");
        tableCard.add(tableScroll, BorderLayout.CENTER);

        JPanel rightPanel = UiTheme.createCardPanel(new BorderLayout(0, 10));

        // 1. Top: Header + Identity Spotlight Banner + 2x2 Attribute Grid
        JPanel infoSection = new JPanel(new BorderLayout(0, 8));
        infoSection.setOpaque(false);

        JPanel detailHeader = new JPanel(new BorderLayout(8, 0));
        detailHeader.setOpaque(false);
        JLabel detailTitleLbl = new JLabel("Chi tiết hồ sơ nhân viên");
        detailTitleLbl.setFont(detailTitleLbl.getFont().deriveFont(Font.BOLD, 15f));
        detailTitleLbl.setForeground(UiTheme.TEXT_PRIMARY);
        detailHeader.add(detailTitleLbl, BorderLayout.WEST);
        detailHeader.add(detailStatusPill, BorderLayout.EAST);
        infoSection.add(detailHeader, BorderLayout.NORTH);

        JPanel spotlightAndAttrs = new JPanel(new BorderLayout(0, 8));
        spotlightAndAttrs.setOpaque(false);
        spotlightAndAttrs.add(buildIdentitySpotlight(), BorderLayout.NORTH);

        JPanel attrGrid = new JPanel(new GridLayout(2, 2, 8, 8));
        attrGrid.setOpaque(false);
        attrGrid.add(createAttributeTile("Phòng ban", detailDeptLabel));
        attrGrid.add(createAttributeTile("Chức vụ", detailPosLabel));
        attrGrid.add(createAttributeTile("Trạng thái", detailStatusLabel));
        attrGrid.add(createAttributeTile("Thẻ gắn kết", detailCardLabel));
        spotlightAndAttrs.add(attrGrid, BorderLayout.CENTER);
        infoSection.add(spotlightAndAttrs, BorderLayout.CENTER);

        rightPanel.add(infoSection, BorderLayout.NORTH);

        // 2. Middle: Divider + compact anchored EmployeePhotoWidget
        if (photoWidget != null) {
            JPanel photoSection = new JPanel(new BorderLayout(0, 8));
            photoSection.setOpaque(false);
            photoSection.add(UiTheme.createDivider(), BorderLayout.NORTH);
            JPanel photoAnchor = new JPanel(new BorderLayout());
            photoAnchor.setOpaque(false);
            photoAnchor.add(photoWidget, BorderLayout.NORTH);
            photoSection.add(photoAnchor, BorderLayout.CENTER);
            rightPanel.add(photoSection, BorderLayout.CENTER);
        }

        // 3. Bottom: Divider + Card & Chip Security Summary Strip
        JPanel cardSecuritySection = new JPanel(new BorderLayout(0, 8));
        cardSecuritySection.setOpaque(false);
        cardSecuritySection.add(UiTheme.createDivider(), BorderLayout.NORTH);

        JPanel secContent = new JPanel(new BorderLayout(0, 6));
        secContent.setOpaque(false);
        JPanel secHeader = new JPanel(new BorderLayout(8, 0));
        secHeader.setOpaque(false);
        JLabel secTitleLbl = new JLabel("Trạng thái thẻ & Bảo mật");
        secTitleLbl.setFont(secTitleLbl.getFont().deriveFont(Font.BOLD, 13f));
        secTitleLbl.setForeground(UiTheme.TEXT_PRIMARY);
        detailIssuedLabel.setFont(detailIssuedLabel.getFont().deriveFont(Font.PLAIN, 11.5f));
        detailIssuedLabel.setForeground(UiTheme.TEXT_SECONDARY);
        secHeader.add(secTitleLbl, BorderLayout.WEST);
        secHeader.add(detailIssuedLabel, BorderLayout.EAST);
        secContent.add(secHeader, BorderLayout.NORTH);

        JPanel secTiles = new JPanel(new GridLayout(1, 3, 8, 0));
        secTiles.setOpaque(false);
        secTiles.add(cardValidityTile);
        secTiles.add(pinStateTile);
        secTiles.add(cryptoStateTile);
        secContent.add(secTiles, BorderLayout.CENTER);
        cardSecuritySection.add(secContent, BorderLayout.CENTER);
        rightPanel.add(cardSecuritySection, BorderLayout.SOUTH);

        JPanel rightWrap = new JPanel(new BorderLayout());
        rightWrap.setOpaque(false);
        rightWrap.setMinimumSize(new Dimension(360, 0));
        rightWrap.add(rightPanel, BorderLayout.CENTER);

        JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, tableCard, rightWrap);
        split.setResizeWeight(0.62);
        split.setOpaque(false);
        split.setBorder(null);
        return split;
    }

    private JPanel buildIdentitySpotlight() {
        JPanel banner = new JPanel(new BorderLayout(0, 4)) {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                int w = getWidth();
                int h = getHeight();
                g2.setColor(UiTheme.ZEBRA_ROW);
                g2.fillRoundRect(0, 0, w - 1, h - 1, 10, 10);
                g2.setColor(UiTheme.PRIMARY);
                g2.fillRoundRect(0, 4, 4, Math.max(8, h - 8), 4, 4);
                g2.setColor(UiTheme.CARD_BORDER);
                g2.drawRoundRect(0, 0, w - 1, h - 1, 10, 10);
                g2.dispose();
            }
        };
        banner.setOpaque(false);
        banner.setBorder(BorderFactory.createEmptyBorder(9, 14, 9, 12));

        JPanel topLine = new JPanel(new BorderLayout(8, 0));
        topLine.setOpaque(false);
        detailNameLabel.setFont(detailNameLabel.getFont().deriveFont(Font.BOLD, 14.5f));
        detailNameLabel.setForeground(UiTheme.TEXT_PRIMARY);
        detailIdPill.setFont(new Font(Font.MONOSPACED, Font.BOLD, 11));
        topLine.add(detailNameLabel, BorderLayout.CENTER);
        topLine.add(detailIdPill, BorderLayout.EAST);

        detailHeadlineSubLabel.setFont(detailHeadlineSubLabel.getFont().deriveFont(Font.PLAIN, 12f));
        detailHeadlineSubLabel.setForeground(UiTheme.TEXT_SECONDARY);

        banner.add(topLine, BorderLayout.NORTH);
        banner.add(detailHeadlineSubLabel, BorderLayout.SOUTH);
        return banner;
    }

    private static JPanel createAttributeTile(String labelText, JLabel valueLabel) {
        JPanel tile = new JPanel(new BorderLayout(0, 2)) {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(UiTheme.ZEBRA_ROW);
                g2.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 8, 8);
                g2.setColor(UiTheme.CARD_BORDER);
                g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 8, 8);
                g2.dispose();
            }
        };
        tile.setOpaque(false);
        tile.setBorder(BorderFactory.createEmptyBorder(7, 10, 7, 10));

        JLabel title = new JLabel(labelText);
        title.setFont(title.getFont().deriveFont(Font.PLAIN, 11f));
        title.setForeground(UiTheme.TEXT_SECONDARY);

        valueLabel.setFont(valueLabel.getFont().deriveFont(Font.BOLD, 12.5f));
        valueLabel.setForeground(UiTheme.TEXT_PRIMARY);

        tile.add(title, BorderLayout.NORTH);
        tile.add(valueLabel, BorderLayout.CENTER);
        return tile;
    }

    private VirtualCard resolvePreferredCard(String employeeId) {
        if (cardProvider == null || employeeId == null) {
            return null;
        }
        VirtualCard best = null;
        int bestRank = -1;
        for (VirtualCard vc : cardProvider.findAll()) {
            if (!employeeId.equals(vc.getEmployeeId())) {
                continue;
            }
            int rank = vc.getStatus() == CardStatus.ACTIVE ? 3
                    : (vc.getStatus() == CardStatus.LOCKED ? 2 : 1);
            if (rank > bestRank) {
                best = vc;
                bestRank = rank;
            }
        }
        return best;
    }

    private enum Tone {
        NEUTRAL, ALLOW, WARN, DENY, INFO
    }

    private static final class SemanticPillLabel extends JLabel {
        private Tone tone = Tone.NEUTRAL;

        SemanticPillLabel(String text) {
            super(text, SwingConstants.CENTER);
            setOpaque(false);
            setFont(getFont().deriveFont(Font.BOLD, 11f));
            setBorder(BorderFactory.createEmptyBorder(3, 9, 3, 9));
        }

        void setState(String text, Tone tone) {
            this.tone = tone == null ? Tone.NEUTRAL : tone;
            setText(text == null ? "-" : text);
            setForeground(resolveFg(this.tone));
            repaint();
        }

        @Override
        public Color getForeground() {
            return resolveFg(tone);
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(resolveBg(tone));
            g2.fillRoundRect(0, 0, getWidth(), getHeight(), 999, 999);
            g2.dispose();
            super.paintComponent(g);
        }
    }

    private static final class SecurityTile extends JPanel {
        private final JLabel valueLabel = new JLabel("—");
        private Tone tone = Tone.NEUTRAL;

        SecurityTile(String title) {
            super(new BorderLayout(0, 2));
            setOpaque(false);
            setBorder(BorderFactory.createEmptyBorder(7, 9, 7, 9));

            JLabel titleLbl = new JLabel(title);
            titleLbl.setFont(titleLbl.getFont().deriveFont(Font.PLAIN, 10.5f));
            titleLbl.setForeground(UiTheme.TEXT_SECONDARY);

            valueLabel.setFont(valueLabel.getFont().deriveFont(Font.BOLD, 11.5f));
            valueLabel.setForeground(resolveFg(Tone.NEUTRAL));

            add(titleLbl, BorderLayout.NORTH);
            add(valueLabel, BorderLayout.CENTER);
        }

        void setState(String value, Tone tone) {
            this.tone = tone == null ? Tone.NEUTRAL : tone;
            valueLabel.setText(value == null ? "—" : value);
            valueLabel.setForeground(resolveFg(this.tone));
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            valueLabel.setForeground(resolveFg(tone));
            g2.setColor(resolveBg(tone));
            g2.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 9, 9);
            g2.setColor(UiTheme.CARD_BORDER);
            g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 9, 9);
            g2.dispose();
        }
    }

    private static Color resolveBg(Tone tone) {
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

    private static Color resolveFg(Tone tone) {
        if (tone == null) {
            return UiTheme.TEXT_SECONDARY;
        }
        return switch (tone) {
            case ALLOW -> UiTheme.COLOR_ALLOW_FG;
            case WARN -> UiTheme.COLOR_WARN_FG;
            case DENY -> UiTheme.COLOR_DENY_FG;
            case INFO -> UiTheme.COLOR_INFO_FG;
            case NEUTRAL -> UiTheme.TEXT_SECONDARY;
        };
    }

    private void updateSelectedDetails() {
        Employee emp = getSelectedEmployee();
        if (emp == null) {
            detailStatusPill.setState("-", Tone.NEUTRAL);
            detailIdPill.setState("-", Tone.NEUTRAL);
            detailNameLabel.setText("Chưa chọn nhân viên");
            detailHeadlineSubLabel.setText("Chọn một dòng trong danh sách để xem chi tiết");
            detailDeptLabel.setText("-");
            detailPosLabel.setText("-");
            detailStatusLabel.setText("-");
            detailCardLabel.setText("-");
            detailIssuedLabel.setText("Chưa cấp thẻ");
            cardValidityTile.setState("—", Tone.NEUTRAL);
            pinStateTile.setState("—", Tone.NEUTRAL);
            cryptoStateTile.setState("—", Tone.NEUTRAL);
            if (photoWidget != null) {
                photoWidget.setTargetCard(null, false);
            }
            return;
        }

        String statusText = emp.isActive() ? "Đang làm việc" : "Ngừng làm việc";
        detailStatusPill.setState(statusText, emp.isActive() ? Tone.ALLOW : Tone.DENY);
        detailIdPill.setState(emp.getEmployeeId(), Tone.INFO);
        detailNameLabel.setText(emp.getFullName());
        detailHeadlineSubLabel.setText(emp.getDepartment() + " · " + emp.getPosition());
        detailDeptLabel.setText(emp.getDepartment());
        detailPosLabel.setText(emp.getPosition());
        detailStatusLabel.setText(statusText);
        detailCardLabel.setText(describeLinkedCards(emp.getEmployeeId()));

        VirtualCard preferredCard = resolvePreferredCard(emp.getEmployeeId());
        if (preferredCard == null) {
            detailIssuedLabel.setText("Chưa cấp thẻ");
            cardValidityTile.setState("Chưa cấp", Tone.NEUTRAL);
            pinStateTile.setState("—", Tone.NEUTRAL);
            cryptoStateTile.setState("—", Tone.NEUTRAL);
        } else {
            detailIssuedLabel.setText(preferredCard.getIssuedAt() != null
                    ? "Cấp: " + preferredCard.getIssuedAt().format(UiTheme.DATE_FMT)
                    : preferredCard.getCardId());
            Tone cardTone = preferredCard.getStatus() == CardStatus.ACTIVE
                    ? Tone.ALLOW
                    : (preferredCard.getStatus() == CardStatus.LOCKED ? Tone.WARN : Tone.DENY);
            cardValidityTile.setState(preferredCard.getStatus().name(), cardTone);
            pinStateTile.setState(preferredCard.isPinVerified() ? "Đã xác thực" : "Chưa xác thực",
                    preferredCard.isPinVerified() ? Tone.ALLOW : Tone.WARN);
            cryptoStateTile.setState(preferredCard.isCryptoVerified() ? "AES/RSA OK" : "Chưa xác minh",
                    preferredCard.isCryptoVerified() ? Tone.ALLOW : Tone.WARN);
        }

        if (photoWidget != null) {
            String cardId = photoService.findCardIdForEmployee(emp.getEmployeeId()).orElse(null);
            photoWidget.setTargetCard(cardId, adminScope && cardId != null);
        }
    }

    private void openEmployeeDialog(Employee existing) {
        boolean isEdit = existing != null;
        JTextField idField = new JTextField(isEdit ? existing.getEmployeeId() : suggestNextEmployeeId());
        idField.setEditable(!isEdit);
        JTextField nameField = new JTextField(isEdit ? existing.getFullName() : "");

        List<String> deptOptions = resolveMasterList(departmentsSupplier, true, isEdit ? existing.getDepartment() : null);
        List<String> posOptions = resolveMasterList(positionsSupplier, false, isEdit ? existing.getPosition() : null);
        if (deptOptions.isEmpty() || posOptions.isEmpty()) {
            JOptionPane.showMessageDialog(this,
                    "Chưa có danh mục Phòng ban hoặc Chức vụ. Vui lòng tạo tại tab 'Phòng ban & Chức vụ' trước.",
                    "Thiếu danh mục", JOptionPane.WARNING_MESSAGE);
            return;
        }
        JComboBox<String> deptCombo = new JComboBox<>(deptOptions.toArray(String[]::new));
        JComboBox<String> posCombo = new JComboBox<>(posOptions.toArray(String[]::new));
        if (isEdit) {
            deptCombo.setSelectedItem(existing.getDepartment());
            posCombo.setSelectedItem(existing.getPosition());
        }
        JCheckBox activeCheck = new JCheckBox("Đang làm việc", !isEdit || existing.isActive());

        JPanel form = new JPanel(new GridLayout(0, 2, 8, 6));
        form.add(new JLabel("Mã nhân viên:"));
        form.add(idField);
        form.add(new JLabel("Họ và tên:"));
        form.add(nameField);
        form.add(new JLabel("Phòng ban:"));
        form.add(deptCombo);
        form.add(new JLabel("Chức vụ:"));
        form.add(posCombo);
        form.add(new JLabel("Trạng thái:"));
        form.add(activeCheck);

        int option = JOptionPane.showConfirmDialog(
                this,
                form,
                isEdit ? "Cập nhật hồ sơ nhân viên" : "Thêm nhân viên mới",
                JOptionPane.OK_CANCEL_OPTION,
                JOptionPane.PLAIN_MESSAGE);
        if (option != JOptionPane.OK_OPTION) {
            return;
        }

        try {
            String selectedDept = deptCombo.getSelectedItem() == null ? "" : deptCombo.getSelectedItem().toString();
            String selectedPos = posCombo.getSelectedItem() == null ? "" : posCombo.getSelectedItem().toString();
            Employee saved;
            boolean identityFieldsChanged = false;
            if (isEdit) {
                identityFieldsChanged = !existing.getFullName().equals(nameField.getText().trim())
                        || !existing.getDepartment().equals(selectedDept.trim())
                        || !existing.getPosition().equals(selectedPos.trim());
                saved = employeeService.update(
                        existing.getEmployeeId(),
                        nameField.getText(),
                        selectedDept,
                        selectedPos,
                        activeCheck.isSelected());
            } else {
                saved = employeeService.create(
                        idField.getText(),
                        nameField.getText(),
                        selectedDept,
                        selectedPos,
                        activeCheck.isSelected());
            }

            refreshData();
            selectEmployeeById(saved.getEmployeeId());
            onEmployeesChanged.run();

            if (isEdit && identityFieldsChanged && employeeService.hasAnyCard(saved.getEmployeeId())) {
                if (onEmployeeIdentityUpdated != null) {
                    onEmployeeIdentityUpdated.accept(saved.getEmployeeId());
                }
                UiTheme.setBanner(statusBanner, true,
                        "Đã cập nhật " + saved.getEmployeeId()
                                + " (có thể đồng bộ mã hóa lại dữ liệu lên thẻ).");
            } else {
                UiTheme.setBanner(statusBanner, true,
                        (isEdit ? "Đã cập nhật hồ sơ nhân viên: " : "Đã thêm nhân viên mới: ")
                                + saved.getEmployeeId() + " — " + saved.getFullName());
            }
        } catch (Exception ex) {
            UiTheme.setBanner(statusBanner, false, ex.getMessage());
            JOptionPane.showMessageDialog(this, ex.getMessage(), "Lỗi hồ sơ nhân viên", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void toggleSelectedEmployeeActive() {
        Employee selected = getSelectedEmployee();
        if (selected == null) {
            UiTheme.setBanner(statusBanner, false, "Vui lòng chọn nhân viên cần đổi trạng thái.");
            return;
        }
        boolean nextActive = !selected.isActive();
        String actionLabel = nextActive ? "kích hoạt lại" : "chuyển sang Ngừng làm việc";
        int confirm = JOptionPane.showConfirmDialog(
                this,
                "Bạn muốn " + actionLabel + " cho " + selected.getEmployeeId() + " (" + selected.getFullName() + ")?",
                "Xác nhận trạng thái nhân viên",
                JOptionPane.YES_NO_OPTION);
        if (confirm != JOptionPane.YES_OPTION) {
            return;
        }
        try {
            Employee updated = employeeService.setActive(selected.getEmployeeId(), nextActive);
            refreshData();
            selectEmployeeById(updated.getEmployeeId());
            onEmployeesChanged.run();
            UiTheme.setBanner(statusBanner, true,
                    "Đã chuyển " + updated.getEmployeeId() + " sang: "
                            + (updated.isActive() ? "Đang làm việc" : "Ngừng làm việc"));
        } catch (Exception ex) {
            UiTheme.setBanner(statusBanner, false, ex.getMessage());
        }
    }

    private void deleteSelectedEmployee() {
        Employee selected = getSelectedEmployee();
        if (selected == null) {
            UiTheme.setBanner(statusBanner, false, "Vui lòng chọn nhân viên cần xóa.");
            return;
        }
        int confirm = JOptionPane.showConfirmDialog(
                this,
                "Xóa nhân viên " + selected.getEmployeeId() + " (" + selected.getFullName() + ")?",
                "Xác nhận xóa nhân viên",
                JOptionPane.YES_NO_OPTION,
                JOptionPane.WARNING_MESSAGE);
        if (confirm != JOptionPane.YES_OPTION) {
            return;
        }
        try {
            employeeService.delete(selected.getEmployeeId());
            refreshData();
            onEmployeesChanged.run();
            UiTheme.setBanner(statusBanner, true, "Đã xóa nhân viên " + selected.getEmployeeId() + ".");
        } catch (Exception ex) {
            UiTheme.setBanner(statusBanner, false, ex.getMessage());
            JOptionPane.showMessageDialog(this, ex.getMessage(), "Không thể xóa nhân viên", JOptionPane.WARNING_MESSAGE);
        }
    }

    private Employee getSelectedEmployee() {
        int row = table.getSelectedRow();
        if (row < 0) {
            return null;
        }
        int modelRow = table.convertRowIndexToModel(row);
        if (modelRow >= 0 && modelRow < visibleEmployees.size()) {
            return visibleEmployees.get(modelRow);
        }
        return null;
    }

    private String getSelectedEmployeeId() {
        Employee emp = getSelectedEmployee();
        return emp == null ? null : emp.getEmployeeId();
    }

    private void selectEmployeeById(String employeeId) {
        if (employeeId == null) {
            return;
        }
        for (int i = 0; i < visibleEmployees.size(); i++) {
            if (employeeId.equals(visibleEmployees.get(i).getEmployeeId())) {
                int viewRow = table.convertRowIndexToView(i);
                if (viewRow >= 0) {
                    table.setRowSelectionInterval(viewRow, viewRow);
                }
                return;
            }
        }
    }

    private List<String> resolveMasterList(Supplier<List<String>> supplier, boolean isDepartment, String currentValue) {
        Set<String> items = new LinkedHashSet<>();
        if (supplier != null) {
            List<String> provided = supplier.get();
            if (provided != null) {
                for (String s : provided) {
                    if (s != null && !s.isBlank()) {
                        items.add(s.trim());
                    }
                }
            }
        } else {
            for (Employee emp : employeeService.listAll()) {
                String v = isDepartment ? emp.getDepartment() : emp.getPosition();
                if (v != null && !v.isBlank()) {
                    items.add(v.trim());
                }
            }
        }
        if (currentValue != null && !currentValue.isBlank()) {
            items.add(currentValue.trim());
        }
        return new ArrayList<>(items);
    }

    private Boolean resolveActiveFilter() {
        int idx = statusFilterCombo.getSelectedIndex();
        if (idx == 1) {
            return Boolean.TRUE;
        }
        if (idx == 2) {
            return Boolean.FALSE;
        }
        return null;
    }

    private String describeLinkedCards(String employeeId) {
        if (cardProvider == null || employeeId == null) {
            return "-";
        }
        StringBuilder sb = new StringBuilder();
        for (VirtualCard vc : cardProvider.findAll()) {
            if (employeeId.equals(vc.getEmployeeId())) {
                if (sb.length() > 0) {
                    sb.append(", ");
                }
                sb.append(vc.getCardId()).append(" [").append(vc.getStatus()).append(']');
            }
        }
        return sb.length() == 0 ? "Chưa cấp thẻ" : sb.toString();
    }

    private String suggestNextEmployeeId() {
        int maxNum = 0;
        for (Employee emp : employeeService.listAll()) {
            String id = emp.getEmployeeId();
            if (id.startsWith("EMP") && id.length() > 3) {
                String tail = id.substring(3).replaceAll("[^0-9]", "");
                if (!tail.isEmpty()) {
                    try {
                        maxNum = Math.max(maxNum, Integer.parseInt(tail));
                    } catch (NumberFormatException ignored) {
                        // Ignore non-numeric suffix.
                    }
                }
            }
        }
        return String.format("EMP%03d", maxNum + 1);
    }
}
