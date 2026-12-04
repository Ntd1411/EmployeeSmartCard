package com.nhom11.smartcard.host.ui;

import com.nhom11.smartcard.host.model.Employee;
import com.nhom11.smartcard.host.model.VirtualCard;
import com.nhom11.smartcard.host.provider.EmployeeProvider;
import com.nhom11.smartcard.host.provider.VirtualCardProvider;
import com.nhom11.smartcard.host.service.AccountService;
import com.nhom11.smartcard.host.service.CardPhotoService;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridLayout;
import java.util.Arrays;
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
import javax.swing.table.DefaultTableModel;

/** Local account & profile panel. Authentication is not card-side security. */
public final class AccountPanel extends JPanel {
    private final AccountService accounts;
    private final EmployeeProvider employees;
    private final VirtualCardProvider cards;
    private final CardPhotoService photoService;
    private final Runnable onSessionChanged;

    private final JLabel sessionLabel = new JLabel();
    private final DefaultTableModel model = UiTheme.readOnlyTableModel("Tài khoản", "Vai trò", "Mã nhân viên gắn kết");
    private final JTable table = new JTable(model);
    private final JScrollPane tableScroll = new JScrollPane(table);

    private final JPanel userProfileCard = new JPanel(new GridLayout(0, 1, 4, 6));
    private final JLabel profileUserLabel = new JLabel();
    private final JLabel profileEmployeeLabel = new JLabel();
    private final JLabel profilePlaceholderLabel = new JLabel(
            "Hồ sơ nhân viên cá nhân (US05 — thêm/sửa thông tin chi tiết) sẽ được tích hợp tại tab này.");

    private final JPanel photoSection = new JPanel(new BorderLayout(6, 6));
    private final JPanel adminCardPickerRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
    private final JComboBox<CardPhotoOption> adminCardCombo = new JComboBox<>();
    private final EmployeePhotoWidget photoWidget;

    private final JButton setup = new JButton("Tạo quản trị viên đầu tiên");
    private final JButton login = new JButton("Đăng nhập");
    private final JButton changePass = new JButton("Đổi mật khẩu");
    private final JButton logout = new JButton("Đăng xuất");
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
        this.photoWidget = photoService != null ? new EmployeePhotoWidget(photoService, onGatewayActivity) : null;

        setLayout(new BorderLayout(8, 8));
        setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 4));
        sessionLabel.setFont(sessionLabel.getFont().deriveFont(Font.BOLD));
        actions.add(sessionLabel);
        actions.add(setup);
        actions.add(login);
        actions.add(changePass);
        actions.add(logout);
        actions.add(add);
        actions.add(edit);
        actions.add(delete);

        userProfileCard.setBorder(BorderFactory.createTitledBorder("Thông tin tài khoản & Hồ sơ nhân viên"));
        userProfileCard.add(profileUserLabel);
        userProfileCard.add(profileEmployeeLabel);
        userProfileCard.add(profilePlaceholderLabel);

        UiTheme.styleTable(table);
        tableScroll.setBorder(BorderFactory.createTitledBorder("Danh sách tài khoản hệ thống (chỉ Quản trị viên)"));

        if (photoWidget != null) {
            adminCardPickerRow.add(new JLabel("Chọn thẻ để xem / nạp ảnh:"));
            adminCardCombo.addActionListener(e -> {
                if (accounts.isAdmin()) {
                    CardPhotoOption opt = (CardPhotoOption) adminCardCombo.getSelectedItem();
                    photoWidget.setTargetCard(opt == null ? null : opt.cardId, true);
                }
            });
            adminCardPickerRow.add(adminCardCombo);
            photoSection.add(adminCardPickerRow, BorderLayout.NORTH);
            photoSection.add(photoWidget, BorderLayout.CENTER);
        }

        JPanel center = new JPanel(new BorderLayout(8, 8));
        center.add(userProfileCard, BorderLayout.NORTH);
        center.add(tableScroll, BorderLayout.CENTER);
        if (photoWidget != null) {
            center.add(photoSection, BorderLayout.SOUTH);
        }

        add(actions, BorderLayout.NORTH);
        add(center, BorderLayout.CENTER);

        setup.addActionListener(e -> credentials(true));
        login.addActionListener(e -> credentials(false));
        changePass.addActionListener(e -> changeOwnPasswordDialog());
        logout.addActionListener(e -> {
            accounts.logout();
            refresh();
            onSessionChanged.run();
        });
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
        changePass.setVisible(user != null);
        logout.setVisible(user != null);
        add.setVisible(admin);
        edit.setVisible(admin);
        delete.setVisible(admin);

        userProfileCard.setVisible(user != null && !admin);
        if (user != null && !admin) {
            profileUserLabel.setText("Tài khoản: " + user + "  |  Vai trò: USER");
            String empId = accounts.currentEmployeeId();
            profileEmployeeLabel.setText("Nhân viên gắn kết: " + formatEmployee(empId));
            profilePlaceholderLabel.setText(formatEmployeeDetails(empId));
        }

        tableScroll.setVisible(admin);
        model.setRowCount(0);
        if (admin) {
            for (String entry : accounts.listUsers()) {
                String[] p = entry.split("\\t", -1);
                String empId = accounts.employeeIdOf(p[0]);
                model.addRow(new Object[] { p[0], p[1], empId == null ? "-" : formatEmployee(empId) });
            }
        }
        refreshPhotoSection(user, admin);
        revalidate();
        repaint();
    }

    private void refreshPhotoSection(String user, boolean admin) {
        if (photoWidget == null) {
            return;
        }
        photoSection.setVisible(user != null);
        if (user == null) {
            photoWidget.setTargetCard(null, false);
            return;
        }
        adminCardPickerRow.setVisible(admin);
        if (admin) {
            String prevCard = adminCardCombo.getSelectedItem() instanceof CardPhotoOption
                    ? ((CardPhotoOption) adminCardCombo.getSelectedItem()).cardId
                    : null;
            adminCardCombo.removeAllItems();
            if (cards != null) {
                for (VirtualCard vc : cards.findAll()) {
                    String empName = employees == null ? vc.getEmployeeId()
                            : employees.findById(vc.getEmployeeId()).map(Employee::getFullName).orElse(vc.getEmployeeId());
                    adminCardCombo.addItem(new CardPhotoOption(
                            vc.getCardId(),
                            vc.getCardId() + " — " + empName + " [" + vc.getStatus() + "]"));
                }
            }
            if (prevCard != null) {
                for (int i = 0; i < adminCardCombo.getItemCount(); i++) {
                    if (prevCard.equals(adminCardCombo.getItemAt(i).cardId)) {
                        adminCardCombo.setSelectedIndex(i);
                        break;
                    }
                }
            }
            CardPhotoOption selected = (CardPhotoOption) adminCardCombo.getSelectedItem();
            photoWidget.setTargetCard(selected == null ? null : selected.cardId, true);
        } else {
            String empId = accounts.currentEmployeeId();
            String ownCardId = photoService.findCardIdForEmployee(empId).orElse(null);
            photoWidget.setTargetCard(ownCardId, false);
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

    private String formatEmployeeDetails(String empId) {
        if (empId == null || empId.isBlank() || employees == null) {
            return "Hồ sơ nhân viên (US05): Chưa có thông tin hồ sơ chi tiết.";
        }
        return employees.findById(empId)
                .map(e -> "Hồ sơ nhân viên (US05): Chức vụ: " + e.getPosition()
                        + "  |  Trạng thái: " + (e.isActive() ? "Đang làm việc" : "Ngừng làm việc"))
                .orElse("Hồ sơ nhân viên (US05): Không tìm thấy hồ sơ cho mã " + empId + ".");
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
        JComboBox<EmployeeLinkOption> empCombo = new JComboBox<>();
        empCombo.addItem(new EmployeeLinkOption(null, "-- Không gắn nhân viên --"));
        if (employees != null) {
            for (Employee e : employees.findAll()) {
                empCombo.addItem(new EmployeeLinkOption(
                        e.getEmployeeId(),
                        e.getEmployeeId() + " — " + e.getFullName()));
            }
        }
        if (isEdit) {
            role.setSelectedItem(AccountService.Role.valueOf((String) model.getValueAt(table.convertRowIndexToModel(row), 1)));
            String currentEmp = accounts.employeeIdOf(existingName);
            if (currentEmp != null) {
                for (int i = 0; i < empCombo.getItemCount(); i++) {
                    if (currentEmp.equals(empCombo.getItemAt(i).employeeId)) {
                        empCombo.setSelectedIndex(i);
                        break;
                    }
                }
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
}
