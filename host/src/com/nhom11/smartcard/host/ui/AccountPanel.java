package com.nhom11.smartcard.host.ui;

import com.nhom11.smartcard.host.model.Employee;
import com.nhom11.smartcard.host.model.VirtualCard;
import com.nhom11.smartcard.host.provider.EmployeeProvider;
import com.nhom11.smartcard.host.provider.VirtualCardProvider;
import com.nhom11.smartcard.host.service.AccountService;
import com.nhom11.smartcard.host.service.CardPhotoService;
import java.awt.BorderLayout;
import java.awt.Color;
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
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.SortOrder;
import javax.swing.table.DefaultTableModel;

/** Local account & profile panel. Authentication is not card-side security. */
public final class AccountPanel extends JPanel {
    private final AccountService accounts;
    private final EmployeeProvider employees;
    private final VirtualCardProvider cards;
    private final CardPhotoService photoService;
    private final Runnable onSessionChanged;

    private final JPanel actions = UiTheme.createCardPanel(UiTheme.createWrapLayout(FlowLayout.LEFT, 8, 6));
    private final JLabel sessionLabel = new JLabel();
    private final DefaultTableModel model = UiTheme.readOnlyTableModel("Tài khoản", "Vai trò", "Mã nhân viên gắn kết");
    private final JTable table = new JTable(model);
    private final JScrollPane tableScroll;
    private final JPanel tableCard = UiTheme.createCardPanel(new BorderLayout(0, 8));

    private final JPanel userProfileCard = UiTheme.createCardPanel(new BorderLayout(18, 10));
    private final ProfileAvatarBadge profileAvatar = new ProfileAvatarBadge();
    private final JLabel profileDisplayName = new JLabel("-");
    private final ProfileRolePill profileRolePill = new ProfileRolePill();
    private final JLabel profileUserValue = new JLabel("-");
    private final JLabel profileEmployeeValue = new JLabel("-");
    private final JLabel profileDeptPosValue = new JLabel("-");
    private final JLabel profileStatusValue = new JLabel("-");
    private final SmartCardVisualPanel ownCardVisual = new SmartCardVisualPanel();
    private final JPanel ownCardWrap = new JPanel(new BorderLayout(0, 4));

    private final JPanel passwordCard = UiTheme.createCardPanel(new BorderLayout(0, 10));
    private final JPanel center = new JPanel(new BorderLayout(10, 10));
    private final JPanel userPasswordWrap = new JPanel(new BorderLayout());
    private final JPasswordField currentPassField = new JPasswordField(18);
    private final JPasswordField newPassField = new JPasswordField(18);
    private final JPasswordField confirmPassField = new JPasswordField(18);
    private final JLabel passwordStatusLabel = new JLabel(" ");

    private final JButton setup = new JButton("Tạo quản trị viên đầu tiên");
    private final JButton login = new JButton("Đăng nhập");
    private final JButton add = new JButton("Tạo tài khoản");
    private final JButton edit = new JButton("Sửa tài khoản");
    private final JButton delete = new JButton("Xóa tài khoản");

    public AccountPanel(AccountService accounts, Runnable onSessionChanged) {
        this(accounts, null, null, null, () -> { }, onSessionChanged);
    }

    public AccountPanel(AccountService accounts, EmployeeProvider employees, Runnable onSessionChanged) {
        this(accounts, employees, null, null, () -> { }, onSessionChanged);
    }

    public AccountPanel(
            AccountService accounts,
            EmployeeProvider employees,
            VirtualCardProvider cards,
            CardPhotoService photoService,
            Runnable onGatewayActivity,
            Runnable onSessionChanged) {
        this.accounts = accounts;
        this.employees = employees;
        this.cards = cards;
        this.photoService = photoService;
        this.onSessionChanged = onSessionChanged;

        setLayout(new BorderLayout(12, 12));
        setBackground(UiTheme.APP_BG);
        setBorder(BorderFactory.createEmptyBorder(12, 14, 12, 14));

        sessionLabel.setFont(sessionLabel.getFont().deriveFont(Font.BOLD, 13f));
        sessionLabel.setBorder(BorderFactory.createEmptyBorder(2, 2, 2, 8));
        UiTheme.stylePrimaryButton(setup);
        UiTheme.stylePrimaryButton(login);
        UiTheme.stylePrimaryButton(add);
        UiTheme.styleSecondaryButton(edit);
        UiTheme.styleDangerButton(delete);
        // CRUD + increasing danger order left -> right (Logout lives in Sidebar)
        actions.add(sessionLabel);
        actions.add(setup);
        actions.add(login);
        actions.add(add);
        actions.add(edit);
        actions.add(delete);

        JPanel leftProfile = new JPanel(new BorderLayout(0, 12));
        leftProfile.setOpaque(false);

        JPanel heroRow = new JPanel(new BorderLayout(14, 0)) {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                int w = getWidth();
                int h = getHeight();
                g2.setColor(UiTheme.ZEBRA_ROW);
                g2.fillRoundRect(0, 0, w - 1, h - 1, 12, 12);
                g2.setColor(UiTheme.PRIMARY);
                g2.fillRoundRect(0, 5, 4, Math.max(10, h - 10), 4, 4);
                g2.setColor(UiTheme.CARD_BORDER);
                g2.drawRoundRect(0, 0, w - 1, h - 1, 12, 12);
                g2.dispose();
            }
        };
        heroRow.setOpaque(false);
        heroRow.setBorder(BorderFactory.createEmptyBorder(10, 14, 10, 12));
        heroRow.add(profileAvatar, BorderLayout.WEST);

        JPanel heroText = new JPanel(new GridLayout(2, 1, 0, 4));
        heroText.setOpaque(false);
        profileDisplayName.setFont(profileDisplayName.getFont().deriveFont(Font.BOLD, 17f));
        profileDisplayName.setForeground(UiTheme.TEXT_PRIMARY);
        JPanel pillWrap = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        pillWrap.setOpaque(false);
        pillWrap.add(profileRolePill);
        heroText.add(profileDisplayName);
        heroText.add(pillWrap);
        heroRow.add(heroText, BorderLayout.CENTER);

        JPanel detailsGrid = new JPanel(new GridLayout(2, 2, 10, 10));
        detailsGrid.setOpaque(false);
        detailsGrid.add(createProfileAttrTile("Tên tài khoản", profileUserValue));
        detailsGrid.add(createProfileAttrTile("Nhân viên gắn kết", profileEmployeeValue));
        detailsGrid.add(createProfileAttrTile("Phòng ban & Chức vụ", profileDeptPosValue));
        detailsGrid.add(createProfileAttrTile("Trạng thái hồ sơ", profileStatusValue));

        leftProfile.add(heroRow, BorderLayout.NORTH);
        leftProfile.add(detailsGrid, BorderLayout.CENTER);

        ownCardWrap.setOpaque(false);
        ownCardWrap.add(UiTheme.createCardPreviewHeader("Thẻ nhân viên của tôi", ownCardVisual), BorderLayout.NORTH);
        ownCardWrap.add(ownCardVisual, BorderLayout.CENTER);

        userProfileCard.add(leftProfile, BorderLayout.CENTER);
        userProfileCard.add(ownCardWrap, BorderLayout.EAST);

        UiTheme.styleTable(table);
        UiTheme.enableTableSorting(table, 0, SortOrder.ASCENDING);
        tableScroll = UiTheme.createTableScrollPane(table, 8, "Chưa có tài khoản nào");
        tableCard.add(UiTheme.createTableSectionHeader(
                "Danh sách tài khoản hệ thống",
                "Quản lý phân quyền ADMIN / USER và mã nhân viên gắn kết",
                table), BorderLayout.NORTH);
        tableCard.add(tableScroll, BorderLayout.CENTER);

        buildPasswordCard();

        center.setOpaque(false);
        userPasswordWrap.setOpaque(false);
        center.add(userProfileCard, BorderLayout.NORTH);
        center.add(tableCard, BorderLayout.CENTER);
        center.add(passwordCard, BorderLayout.SOUTH);

        add(actions, BorderLayout.NORTH);
        add(UiTheme.wrapScrollablePage(center), BorderLayout.CENTER);

        setup.addActionListener(e -> credentials(true));
        login.addActionListener(e -> credentials(false));
        add.addActionListener(e -> editAccount(false));
        edit.addActionListener(e -> editAccount(true));
        delete.addActionListener(e -> {
            int row = table.getSelectedRow();
            if (row < 0) return;
            int modelRow = table.convertRowIndexToModel(row);
            String name = (String) model.getValueAt(modelRow, 0);
            AccountService.Role targetRole = AccountService.Role.valueOf((String) model.getValueAt(modelRow, 1));
            if (JOptionPane.showConfirmDialog(this, "Xóa tài khoản " + name + "?", "Xác nhận",
                    JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) return;
            char[] adminConfirm = null;
            try {
                if (targetRole == AccountService.Role.ADMIN) {
                    adminConfirm = promptAdminPassword("Xác nhận mật khẩu quản trị viên hiện tại để xóa tài khoản ADMIN '" + name + "':");
                    if (adminConfirm == null) return;
                }
                accounts.delete(name, adminConfirm);
                refresh();
                onSessionChanged.run();
            } catch (Exception ex) {
                showError(ex);
            } finally {
                if (adminConfirm != null) Arrays.fill(adminConfirm, '\0');
            }
        });
        refresh();
    }

    public void refresh() {
        String user = accounts.currentUser();
        boolean admin = accounts.isAdmin();
        sessionLabel.setText(user == null ? "Chưa đăng nhập"
                : "Phiên hiện tại: " + user + (admin ? " (ADMIN)" : " (USER)"));
        setup.setVisible(accounts.needsSetup());
        login.setVisible(user == null && !accounts.needsSetup());
        add.setVisible(admin);
        edit.setVisible(admin);
        delete.setVisible(admin);
        passwordCard.setVisible(user != null);

        userProfileCard.setVisible(user != null && !admin);
        if (user != null && !admin) {
            String empId = accounts.currentEmployeeId();
            Employee linkedEmp = (employees != null && empId != null && !empId.isBlank())
                    ? employees.findById(empId).orElse(null)
                    : null;
            String displayName = linkedEmp != null ? linkedEmp.getFullName() : user;
            profileDisplayName.setText(displayName);
            profileAvatar.update(displayName);
            profileRolePill.update(linkedEmp != null ? linkedEmp.getEmployeeId() : "USER");
            profileUserValue.setText(user);
            profileEmployeeValue.setText(formatEmployee(empId));
            profileDeptPosValue.setText(linkedEmp != null
                    ? linkedEmp.getDepartment() + " · " + linkedEmp.getPosition()
                    : "Chưa có thông tin phòng ban / chức vụ");
            profileStatusValue.setText(linkedEmp != null
                    ? (linkedEmp.isActive() ? "Đang làm việc" : "Ngừng làm việc")
                    : "Chưa đồng bộ hồ sơ");
            profileStatusValue.setForeground(linkedEmp != null && linkedEmp.isActive()
                    ? UiTheme.COLOR_ALLOW_FG
                    : UiTheme.TEXT_SECONDARY);

            VirtualCard ownCard = findCardForEmployee(empId);
            ownCardWrap.setVisible(cards != null);
            ownCardVisual.setCard(linkedEmp, ownCard, photoService);
        }

        tableCard.setVisible(admin);
        center.remove(tableCard);
        center.remove(passwordCard);
        center.remove(userPasswordWrap);
        userPasswordWrap.removeAll();
        if (admin) {
            center.add(tableCard, BorderLayout.CENTER);
            center.add(passwordCard, BorderLayout.SOUTH);
        } else {
            userPasswordWrap.add(passwordCard, BorderLayout.NORTH);
            center.add(userPasswordWrap, BorderLayout.CENTER);
        }
        model.setRowCount(0);
        if (admin) {
            for (String entry : accounts.listUsers()) {
                String[] p = entry.split("\\t", -1);
                String empId = accounts.employeeIdOf(p[0]);
                model.addRow(new Object[] { p[0], p[1], empId == null ? "-" : formatEmployee(empId) });
            }
        }
        sessionLabel.invalidate();
        actions.revalidate();
        actions.repaint();
        revalidate();
        repaint();
    }

    private void buildPasswordCard() {
        passwordCard.add(UiTheme.createSectionHeader(
                "Đổi mật khẩu cá nhân",
                "Nhập mật khẩu hiện tại và mật khẩu mới (8–128 ký tự) để cập nhật trực tiếp"), BorderLayout.NORTH);

        UiTheme.styleField(currentPassField, 220);
        UiTheme.styleField(newPassField, 220);
        UiTheme.styleField(confirmPassField, 220);
        currentPassField.putClientProperty("FlatLaf.style", "showRevealButton: true");
        newPassField.putClientProperty("FlatLaf.style", "showRevealButton: true");
        confirmPassField.putClientProperty("FlatLaf.style", "showRevealButton: true");

        JPanel form = new JPanel(new GridBagLayout());
        form.setOpaque(false);
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(5, 4, 5, 10);
        gbc.anchor = GridBagConstraints.WEST;

        gbc.gridx = 0; gbc.gridy = 0; gbc.weightx = 0.0; gbc.fill = GridBagConstraints.NONE;
        form.add(new JLabel("Mật khẩu hiện tại:"), gbc);
        gbc.gridx = 1; gbc.weightx = 1.0; gbc.fill = GridBagConstraints.HORIZONTAL;
        form.add(currentPassField, gbc);

        gbc.gridx = 0; gbc.gridy = 1; gbc.weightx = 0.0; gbc.fill = GridBagConstraints.NONE;
        form.add(new JLabel("Mật khẩu mới (8–128 ký tự):"), gbc);
        gbc.gridx = 1; gbc.weightx = 1.0; gbc.fill = GridBagConstraints.HORIZONTAL;
        form.add(newPassField, gbc);

        gbc.gridx = 0; gbc.gridy = 2; gbc.weightx = 0.0; gbc.fill = GridBagConstraints.NONE;
        form.add(new JLabel("Xác nhận mật khẩu mới:"), gbc);
        gbc.gridx = 1; gbc.weightx = 1.0; gbc.fill = GridBagConstraints.HORIZONTAL;
        form.add(confirmPassField, gbc);

        JButton savePassBtn = new JButton("Cập nhật mật khẩu");
        UiTheme.stylePrimaryButton(savePassBtn);
        savePassBtn.addActionListener(e -> submitOwnPasswordChange());

        JPanel footer = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
        footer.setOpaque(false);
        footer.add(savePassBtn);
        passwordStatusLabel.setFont(passwordStatusLabel.getFont().deriveFont(Font.BOLD, 12f));
        footer.add(passwordStatusLabel);

        gbc.gridx = 1; gbc.gridy = 3; gbc.weightx = 1.0; gbc.fill = GridBagConstraints.HORIZONTAL;
        form.add(footer, gbc);

        passwordCard.add(form, BorderLayout.CENTER);
    }

    private void submitOwnPasswordChange() {
        if (accounts.currentUser() == null) {
            showError(new SecurityException("Cần đăng nhập để đổi mật khẩu."));
            return;
        }
        char[] current = currentPassField.getPassword();
        char[] next = newPassField.getPassword();
        char[] confirm = confirmPassField.getPassword();
        try {
            if (!Arrays.equals(next, confirm)) {
                throw new IllegalArgumentException("Mật khẩu xác nhận không khớp.");
            }
            accounts.changeOwnPassword(current, next);
            passwordStatusLabel.setForeground(UiTheme.COLOR_ALLOW_FG);
            passwordStatusLabel.setText("Đã đổi mật khẩu thành công.");
        } catch (Exception ex) {
            passwordStatusLabel.setForeground(UiTheme.COLOR_DENY_FG);
            passwordStatusLabel.setText(ex.getMessage());
        } finally {
            Arrays.fill(current, '\0');
            Arrays.fill(next, '\0');
            Arrays.fill(confirm, '\0');
            currentPassField.setText("");
            newPassField.setText("");
            confirmPassField.setText("");
        }
    }

    private String formatEmployee(String empId) {
        if (empId == null || empId.isBlank()) {
            return "Chưa gắn mã nhân viên (liên hệ quản trị viên)";
        }
        if (employees != null) {
            return employees.findById(empId)
                    .map(e -> e.getEmployeeId() + " — " + e.getFullName() + " (" + e.getDepartment() + ")")
                    .orElse(empId);
        }
        return empId;
    }

    private VirtualCard findCardForEmployee(String empId) {
        if (cards == null || empId == null || empId.isBlank()) {
            return null;
        }
        for (VirtualCard vc : cards.findAll()) {
            if (empId.equals(vc.getEmployeeId())) {
                return vc;
            }
        }
        return null;
    }

    private static JPanel createProfileAttrTile(String labelText, JLabel valueLabel) {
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
        tile.setBorder(BorderFactory.createEmptyBorder(8, 11, 8, 11));

        JLabel key = new JLabel(labelText);
        key.setFont(key.getFont().deriveFont(Font.PLAIN, 11f));
        key.setForeground(UiTheme.TEXT_SECONDARY);

        valueLabel.setFont(valueLabel.getFont().deriveFont(Font.BOLD, 12.5f));
        valueLabel.setForeground(UiTheme.TEXT_PRIMARY);

        tile.add(key, BorderLayout.NORTH);
        tile.add(valueLabel, BorderLayout.CENTER);
        return tile;
    }

    private String formatEmployeeDetails(String empId) {
        if (empId == null || empId.isBlank() || employees == null) {
            return "Chưa có thông tin hồ sơ chi tiết.";
        }
        return employees.findById(empId)
                .map(e -> "Chức vụ: " + e.getPosition()
                        + "  |  Trạng thái: " + (e.isActive() ? "Đang làm việc" : "Ngừng làm việc"))
                .orElse("Không tìm thấy hồ sơ cho mã " + empId + ".");
    }

    private void credentials(boolean isSetup) {
        if (isSetup && !accounts.needsSetup()) {
            showError(new IllegalStateException("Tài khoản đã được thiết lập."));
            return;
        }
        JTextField name = new JTextField();
        JPasswordField pass = new JPasswordField();
        JPanel p = new JPanel(new GridLayout(0, 2, 6, 6));
        p.add(new JLabel("Tài khoản:"));
        p.add(name);
        p.add(new JLabel("Mật khẩu:"));
        p.add(pass);
        if (JOptionPane.showConfirmDialog(this, p, isSetup ? "Tạo quản trị viên đầu tiên" : "Đăng nhập",
                JOptionPane.OK_CANCEL_OPTION) != JOptionPane.OK_OPTION) return;
        char[] password = pass.getPassword();
        try {
            if (isSetup) {
                accounts.setup(name.getText(), password);
                JOptionPane.showMessageDialog(this, "Đã tạo quản trị viên. Hãy đăng nhập.");
            } else if (!accounts.login(name.getText(), password)) {
                JOptionPane.showMessageDialog(this, "Sai tài khoản hoặc mật khẩu.");
            }
            refresh();
            onSessionChanged.run();
        } catch (Exception ex) {
            showError(ex);
        } finally {
            Arrays.fill(password, '\0');
            pass.setText("");
        }
    }

    private void changeOwnPasswordDialog() {
        if (accounts.currentUser() == null) {
            showError(new SecurityException("Cần đăng nhập để đổi mật khẩu."));
            return;
        }
        JPasswordField currentField = new JPasswordField();
        JPasswordField nextField = new JPasswordField();
        JPasswordField confirmField = new JPasswordField();
        JPanel p = new JPanel(new GridLayout(0, 2, 6, 6));
        p.add(new JLabel("Mật khẩu hiện tại:"));
        p.add(currentField);
        p.add(new JLabel("Mật khẩu mới (8–128 ký tự):"));
        p.add(nextField);
        p.add(new JLabel("Xác nhận mật khẩu mới:"));
        p.add(confirmField);
        if (JOptionPane.showConfirmDialog(this, p, "Đổi mật khẩu cá nhân",
                JOptionPane.OK_CANCEL_OPTION) != JOptionPane.OK_OPTION) return;
        char[] current = currentField.getPassword();
        char[] next = nextField.getPassword();
        char[] confirm = confirmField.getPassword();
        try {
            if (!Arrays.equals(next, confirm)) {
                throw new IllegalArgumentException("Mật khẩu xác nhận không khớp.");
            }
            accounts.changeOwnPassword(current, next);
            JOptionPane.showMessageDialog(this, "Đã đổi mật khẩu thành công.");
        } catch (Exception ex) {
            showError(ex);
        } finally {
            Arrays.fill(current, '\0');
            Arrays.fill(next, '\0');
            Arrays.fill(confirm, '\0');
            currentField.setText("");
            nextField.setText("");
            confirmField.setText("");
        }
    }

    private void editAccount(boolean isEdit) {
        try {
            accounts.requireAdmin();
        } catch (Exception ex) {
            showError(ex);
            return;
        }
        int row = table.getSelectedRow();
        if (isEdit && row < 0) {
            showError(new IllegalArgumentException("Chọn tài khoản cần sửa."));
            return;
        }
        String existingName = isEdit ? (String) model.getValueAt(table.convertRowIndexToModel(row), 0) : "";
        JTextField name = new JTextField(existingName);
        name.setEditable(!isEdit);
        JPasswordField pass = new JPasswordField();
        JComboBox<AccountService.Role> role = new JComboBox<>(AccountService.Role.values());
        if (!isEdit) {
            role.setSelectedItem(AccountService.Role.USER);
        }
        SearchableSelector<EmployeeLinkOption> empCombo = new SearchableSelector<>(
                opt -> opt.employeeId == null ? "" : opt.employeeId,
                EmployeeLinkOption::toString,
                260);
        empCombo.setSearchable(true);
        List<EmployeeLinkOption> empOptions = new ArrayList<>();
        empOptions.add(new EmployeeLinkOption(null, "-- Không gắn nhân viên --"));
        if (employees != null) {
            for (Employee e : employees.findAll()) {
                empOptions.add(new EmployeeLinkOption(
                        e.getEmployeeId(),
                        e.getEmployeeId() + " — " + e.getFullName()));
            }
        }
        empCombo.setItems(empOptions);
        if (isEdit) {
            role.setSelectedItem(AccountService.Role.valueOf((String) model.getValueAt(table.convertRowIndexToModel(row), 1)));
            String currentEmp = accounts.employeeIdOf(existingName);
            if (currentEmp != null) {
                empCombo.selectByPredicate(opt -> currentEmp.equals(opt.employeeId));
            }
        }
        JPanel p = new JPanel(new GridLayout(0, 2, 6, 6));
        p.add(new JLabel("Tài khoản:"));
        p.add(name);
        if (!isEdit) {
            p.add(new JLabel("Mật khẩu khởi tạo:"));
            p.add(pass);
        }
        p.add(new JLabel("Vai trò:"));
        p.add(role);
        p.add(new JLabel("Gắn nhân viên (dùng cho USER):"));
        p.add(empCombo);
        if (JOptionPane.showConfirmDialog(this, p, isEdit ? "Sửa thông tin tài khoản" : "Tạo tài khoản",
                JOptionPane.OK_CANCEL_OPTION) != JOptionPane.OK_OPTION) return;
        char[] password = pass.getPassword();
        AccountService.Role targetRole = (AccountService.Role) role.getSelectedItem();
        AccountService.Role previousRole = isEdit
                ? AccountService.Role.valueOf((String) model.getValueAt(table.convertRowIndexToModel(row), 1))
                : null;
        EmployeeLinkOption selectedEmp = (EmployeeLinkOption) empCombo.getSelectedItem();
        String empId = selectedEmp == null ? null : selectedEmp.employeeId;
        char[] adminConfirm = null;
        try {
            boolean needsStepUp = (!isEdit && targetRole == AccountService.Role.ADMIN)
                    || (isEdit && previousRole != targetRole
                            && (previousRole == AccountService.Role.ADMIN || targetRole == AccountService.Role.ADMIN));
            if (needsStepUp) {
                String promptText = !isEdit
                        ? "Nhập mật khẩu quản trị viên hiện tại để tạo tài khoản ADMIN mới:"
                        : "Nhập mật khẩu quản trị viên hiện tại để thay đổi quyền ADMIN cho '" + name.getText().trim() + "':";
                adminConfirm = promptAdminPassword(promptText);
                if (adminConfirm == null) return;
            }
            if (isEdit) {
                accounts.update(name.getText(), null, targetRole, empId, adminConfirm);
            } else {
                accounts.create(name.getText(), password, targetRole, empId, adminConfirm);
            }
            refresh();
            onSessionChanged.run();
        } catch (Exception ex) {
            showError(ex);
        } finally {
            Arrays.fill(password, '\0');
            pass.setText("");
            if (adminConfirm != null) Arrays.fill(adminConfirm, '\0');
        }
    }

    private char[] promptAdminPassword(String message) {
        JPasswordField confirmField = new JPasswordField();
        JPanel panel = new JPanel(new GridLayout(0, 1, 4, 6));
        panel.add(new JLabel(message));
        panel.add(confirmField);
        if (JOptionPane.showConfirmDialog(this, panel, "Xác thực quản trị viên",
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.WARNING_MESSAGE) != JOptionPane.OK_OPTION) {
            return null;
        }
        char[] result = confirmField.getPassword();
        confirmField.setText("");
        return result;
    }

    private void showError(Exception ex) {
        JOptionPane.showMessageDialog(this, ex.getMessage(), "Tài khoản", JOptionPane.ERROR_MESSAGE);
    }

    private static final class EmployeeLinkOption {
        final String employeeId;
        final String label;

        EmployeeLinkOption(String employeeId, String label) {
            this.employeeId = employeeId;
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    private static final class CardPhotoOption {
        final String cardId;
        final String label;

        CardPhotoOption(String cardId, String label) {
            this.cardId = cardId;
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    private static final class ProfileAvatarBadge extends JPanel {
        private String initials = "NV";

        ProfileAvatarBadge() {
            setOpaque(false);
            setPreferredSize(new Dimension(52, 52));
        }

        void update(String name) {
            String clean = name == null ? "" : name.trim();
            if (clean.isEmpty()) {
                initials = "NV";
            } else {
                String[] parts = clean.split("\\s+");
                if (parts.length == 1) {
                    initials = parts[0].substring(0, Math.min(2, parts[0].length())).toUpperCase(Locale.ROOT);
                } else {
                    initials = (parts[0].substring(0, 1) + parts[parts.length - 1].substring(0, 1))
                            .toUpperCase(Locale.ROOT);
                }
            }
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

            g2.setPaint(new GradientPaint(0, 0, new Color(13, 148, 136), 50, 50, new Color(37, 99, 235)));
            g2.fillOval(1, 1, 48, 48);
            g2.setColor(new Color(147, 197, 253, 140));
            g2.drawOval(1, 1, 48, 48);

            g2.setColor(Color.WHITE);
            Font f = (getFont() != null ? getFont() : UiTheme.resolveCrispFont(16)).deriveFont(Font.BOLD, 17f);
            g2.setFont(f);
            FontMetrics fm = g2.getFontMetrics();
            g2.drawString(initials, 25 - fm.stringWidth(initials) / 2, 25 + (fm.getAscent() - fm.getDescent()) / 2);
            g2.dispose();
        }
    }

    private static final class ProfileRolePill extends JPanel {
        private String text = "Nhân viên";

        ProfileRolePill() {
            setOpaque(false);
            updateSize();
        }

        void update(String code) {
            String suffix = (code != null && !code.isBlank()) ? " · " + code : "";
            this.text = "Nhân viên" + suffix;
            updateSize();
            revalidate();
            repaint();
        }

        private void updateSize() {
            Font f = UiTheme.resolveCrispFont(11).deriveFont(Font.BOLD);
            FontMetrics fm = getFontMetrics(f);
            setPreferredSize(new Dimension(Math.max(88, fm.stringWidth(text) + 18), 22));
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

            int w = getWidth();
            int h = getHeight();
            g2.setColor(UiTheme.COLOR_INFO_BG);
            g2.fillRoundRect(0, 0, w - 1, h - 1, h - 1, h - 1);
            g2.setColor(new Color(147, 197, 253));
            g2.drawRoundRect(0, 0, w - 1, h - 1, h - 1, h - 1);

            g2.setColor(UiTheme.COLOR_INFO_FG);
            g2.setFont((getFont() != null ? getFont() : UiTheme.resolveCrispFont(11)).deriveFont(Font.BOLD, 11f));
            FontMetrics fm = g2.getFontMetrics();
            g2.drawString(text, 9, (h + fm.getAscent() - fm.getDescent()) / 2);
            g2.dispose();
        }
    }
}
