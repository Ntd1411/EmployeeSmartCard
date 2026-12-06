package com.nhom11.smartcard.host.ui;

import com.nhom11.smartcard.host.model.AccessRule;
import com.nhom11.smartcard.host.model.Area;
import com.nhom11.smartcard.host.model.Employee;
import com.nhom11.smartcard.host.model.TemporaryGrant;
import com.nhom11.smartcard.host.provider.EmployeeProvider;
import com.nhom11.smartcard.host.provider.ManageableAccessPolicyProvider;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.table.DefaultTableModel;

/** Host-side administrative panel; authorization is enforced by the configured provider. */
public final class AccessPolicyPanel extends JPanel {
    public enum Mode { BOTH, RULES_ONLY, GRANTS_ONLY }

    private final ManageableAccessPolicyProvider policies;
    private final EmployeeProvider employees;
    private final Runnable afterChange;
    private final DefaultTableModel ruleModel = UiTheme.readOnlyTableModel(
            "Mã", "Khu vực", "Phòng ban", "Chức vụ", "Kết hợp", "Bật");
    private final DefaultTableModel grantModel = UiTheme.readOnlyTableModel(
            "Mã", "Nhân viên", "Khu vực", "Loại", "Bắt đầu", "Kết thúc", "Thu hồi", "Lý do");
    private final JTable ruleTable = new JTable(ruleModel);
    private final JTable grantTable = new JTable(grantModel);
    private List<AccessRule> visibleRules;
    private List<TemporaryGrant> visibleGrants;

    public AccessPolicyPanel(ManageableAccessPolicyProvider policies, EmployeeProvider employees, Runnable afterChange) {
        this(policies, employees, afterChange, Mode.BOTH);
    }

    public AccessPolicyPanel(ManageableAccessPolicyProvider policies, EmployeeProvider employees,
            Runnable afterChange, Mode mode) {
        super(new BorderLayout(10, 10));
        setBackground(UiTheme.APP_BG);
        setBorder(javax.swing.BorderFactory.createEmptyBorder(10, 12, 10, 12));
        this.policies = policies;
        this.employees = employees;
        this.afterChange = afterChange;
        JLabel note = new JLabel("Chính sách truy cập lưu trên CSDL Host; các thay đổi áp dụng ngay cho lần quẹt thẻ tiếp theo.");
        note.setForeground(UiTheme.TEXT_SECONDARY);
        add(note, BorderLayout.NORTH);
        if (mode == Mode.RULES_ONLY) {
            add(rulesPanel(), BorderLayout.CENTER);
        } else if (mode == Mode.GRANTS_ONLY) {
            add(grantsPanel(), BorderLayout.CENTER);
        } else {
            JTabbedPane tabs = new JTabbedPane();
            tabs.addTab("Quy tắc cố định", rulesPanel());
            tabs.addTab("Ngoại lệ & Quyền tạm", grantsPanel());
            add(tabs, BorderLayout.CENTER);
        }
        refreshData();
    }
    private JPanel rulesPanel() {
        JPanel card = UiTheme.createCardPanel(new BorderLayout(0, 8));
        card.add(UiTheme.createSectionHeader("Quy tắc truy cập theo phòng ban / chức vụ", null), BorderLayout.NORTH);
        JPanel panel = new JPanel(new BorderLayout(0, 8));
        panel.setOpaque(false);
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        buttons.setOpaque(false);
        JButton add = new JButton("Tạo quy tắc");
        UiTheme.stylePrimaryButton(add);
        JButton edit = new JButton("Sửa quy tắc");
        UiTheme.styleSecondaryButton(edit);
        add.addActionListener(e -> editRule(null));
        edit.addActionListener(e -> {
            int row = ruleTable.getSelectedRow();
            if (row < 0) { message("Hãy chọn một quy tắc."); return; }
            editRule(visibleRules.get(ruleTable.convertRowIndexToModel(row)));
        });
        buttons.add(add); buttons.add(edit);
        panel.add(buttons, BorderLayout.NORTH);
        UiTheme.styleTable(ruleTable);
        JScrollPane sp = new JScrollPane(ruleTable);
        sp.setBorder(javax.swing.BorderFactory.createLineBorder(UiTheme.CARD_BORDER));
        panel.add(sp, BorderLayout.CENTER);
        card.add(panel, BorderLayout.CENTER);
        return card;
    }
    private JPanel grantsPanel() {
        JPanel card = UiTheme.createCardPanel(new BorderLayout(0, 8));
        card.add(UiTheme.createSectionHeader("Ngoại lệ & Quyền truy cập khu vực có thời hạn (Cấp / Cấm)", null), BorderLayout.NORTH);
        JPanel panel = new JPanel(new BorderLayout(0, 8));
        panel.setOpaque(false);
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        buttons.setOpaque(false);
        JButton add = new JButton("Thêm ngoại lệ");
        UiTheme.stylePrimaryButton(add);
        JButton edit = new JButton("Sửa ngoại lệ");
        UiTheme.styleSecondaryButton(edit);
        JButton revoke = new JButton("Thu hồi");
        UiTheme.styleDangerButton(revoke);
        add.addActionListener(e -> editGrant(null));
        edit.addActionListener(e -> {
            TemporaryGrant g = selectedGrant();
            if (g != null) editGrant(g);
        });
        revoke.addActionListener(e -> {
            TemporaryGrant g = selectedGrant();
            if (g == null) return;
            if (g.isRevoked()) { message("Ngoại lệ này đã bị thu hồi."); return; }
            if (JOptionPane.showConfirmDialog(this, "Thu hồi ngoại lệ " + g.getGrantId() + "?",
                    "Xác nhận", JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) return;
            try {
                policies.saveGrant(new TemporaryGrant(g.getGrantId(), g.getEmployeeId(), g.getAreaId(),
                        g.getStartTime(), g.getEndTime(), true, g.getReason(), g.getEffect()));
                changed();
            } catch (Exception ex) { showError(ex); }
        });
        buttons.add(add); buttons.add(edit); buttons.add(revoke);
        panel.add(buttons, BorderLayout.NORTH);
        UiTheme.styleTable(grantTable);
        JScrollPane sp = new JScrollPane(grantTable);
        sp.setBorder(javax.swing.BorderFactory.createLineBorder(UiTheme.CARD_BORDER));
        panel.add(sp, BorderLayout.CENTER);
        JLabel hint = new JLabel("Ưu tiên: Cấm tạm (DENY) > Cố định (ALLOW) > Cấp tạm (ALLOW) > Mặc định DENY. Giờ địa phương.");
        hint.setForeground(UiTheme.TEXT_SECONDARY);
        panel.add(hint, BorderLayout.SOUTH);
        card.add(panel, BorderLayout.CENTER);
        return card;
    }
    private TemporaryGrant selectedGrant() {
        int row = grantTable.getSelectedRow();
        if (row < 0) { message("Hãy chọn một quyền tạm thời."); return null; }
        return visibleGrants.get(grantTable.convertRowIndexToModel(row));
    }
    private void editRule(AccessRule old) {
        JComboBox<Area> area = new JComboBox<>(policies.findAllAreas().toArray(Area[]::new));
        JTextField department = new JTextField(old == null || old.getDepartment() == null ? "" : old.getDepartment());
        JTextField position = new JTextField(old == null || old.getPosition() == null ? "" : old.getPosition());
        JComboBox<AccessRule.MatchMode> mode = new JComboBox<>(AccessRule.MatchMode.values());
        JCheckBox enabled = new JCheckBox("Đang bật", old == null || old.isEnabled());
        if (old != null) {
            selectArea(area, old.getAreaId());
            mode.setSelectedItem(old.getMatchMode());
        }
        JPanel form = new JPanel(new GridLayout(0, 2, 4, 4));
        addField(form, "Khu vực", area);
        addField(form, "Phòng ban (có thể để trống)", department);
        addField(form, "Chức vụ (có thể để trống)", position);
        addField(form, "Khi điền cả hai: OR hoặc AND", mode);
        addField(form, "Trạng thái", enabled);
        if (JOptionPane.showConfirmDialog(this, form, old == null ? "Tạo quy tắc" : "Sửa quy tắc",
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE) != JOptionPane.OK_OPTION) return;
        try {
            Area a = (Area) area.getSelectedItem();
            if (a == null) throw new IllegalArgumentException("Chưa có khu vực.");
            AccessRule r = new AccessRule(old == null ? newId("RULE") : old.getRuleId(), a.getAreaId(),
                    department.getText(), position.getText(), (AccessRule.MatchMode) mode.getSelectedItem(), enabled.isSelected());
            policies.saveRule(r);
            changed();
        } catch (Exception ex) { showError(ex); }
    }
    private void editGrant(TemporaryGrant old) {
        if (old != null && old.isRevoked()) { message("Ngoại lệ đã thu hồi không thể sửa; hãy tạo mới."); return; }
        JComboBox<Employee> employee = new JComboBox<>(employees.findAll().toArray(Employee[]::new));
        JComboBox<Area> area = new JComboBox<>(policies.findAllAreas().toArray(Area[]::new));
        JComboBox<TemporaryGrant.Effect> effect = new JComboBox<>(TemporaryGrant.Effect.values());
        LocalDateTime now = LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS);
        JTextField start = new JTextField(old == null
                ? now.toString().replace('T', ' ')
                : old.getStartTime().toString().replace('T', ' '));
        JTextField end = new JTextField(old == null
                ? now.plusHours(2).toString().replace('T', ' ')
                : old.getEndTime().toString().replace('T', ' '));
        JTextField reason = new JTextField(old == null ? "" : old.getReason());
        if (old != null) {
            selectArea(area, old.getAreaId());
            effect.setSelectedItem(old.getEffect());
            for (int i = 0; i < employee.getItemCount(); i++) {
                if (employee.getItemAt(i).getEmployeeId().equals(old.getEmployeeId())) employee.setSelectedIndex(i);
            }
        }
        JPanel form = new JPanel(new GridLayout(0, 2, 4, 4));
        addField(form, "Nhân viên", employee);
        addField(form, "Khu vực", area);
        addField(form, "Loại (ALLOW = Cấp / DENY = Cấm)", effect);
        addField(form, "Bắt đầu (yyyy-MM-dd HH:mm[:ss])", start);
        addField(form, "Kết thúc (yyyy-MM-dd HH:mm[:ss])", end);
        addField(form, "Lý do", reason);
        if (JOptionPane.showConfirmDialog(this, form, old == null ? "Thêm ngoại lệ / quyền tạm" : "Sửa ngoại lệ / quyền tạm",
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE) != JOptionPane.OK_OPTION) return;
        try {
            Employee emp = (Employee) employee.getSelectedItem();
            Area a = (Area) area.getSelectedItem();
            TemporaryGrant.Effect chosenEffect = (TemporaryGrant.Effect) effect.getSelectedItem();
            if (emp == null || a == null || chosenEffect == null) {
                throw new IllegalArgumentException("Chưa có nhân viên, khu vực hoặc loại ngoại lệ.");
            }
            LocalDateTime from = LocalDateTime.parse(start.getText().trim().replace(' ', 'T'));
            LocalDateTime to = LocalDateTime.parse(end.getText().trim().replace(' ', 'T'));
            TemporaryGrant g = new TemporaryGrant(old == null ? newId("GRANT") : old.getGrantId(),
                    emp.getEmployeeId(), a.getAreaId(), from, to, false, reason.getText().trim(), chosenEffect);
            policies.saveGrant(g);
            changed();
        } catch (Exception ex) { showError(ex); }
    }
    private static String newId(String prefix) { return prefix + "-" + UUID.randomUUID(); }
    private static void selectArea(JComboBox<Area> box, String id) {
        for (int i = 0; i < box.getItemCount(); i++) if (box.getItemAt(i).getAreaId().equals(id)) box.setSelectedIndex(i);
    }
    private static void addField(JPanel p, String text, java.awt.Component field) {
        p.add(new JLabel(text)); p.add(field);
    }
    private void changed() { refreshData(); afterChange.run(); }
    private void message(String text) { JOptionPane.showMessageDialog(this, text); }
    private void showError(Exception e) {
        JOptionPane.showMessageDialog(this, "Không lưu được: " + e.getMessage(), "Lỗi", JOptionPane.ERROR_MESSAGE);
    }
    public void refreshData() {
        visibleRules = policies.listRules();
        visibleGrants = policies.listGrants();
        ruleModel.setRowCount(0);
        for (AccessRule r : visibleRules) ruleModel.addRow(new Object[] {
                r.getRuleId(), r.getAreaId(), r.getDepartment(), r.getPosition(), r.getMatchMode(), r.isEnabled()});
        grantModel.setRowCount(0);
        for (TemporaryGrant g : visibleGrants) grantModel.addRow(new Object[] {
                g.getGrantId(), g.getEmployeeId(), g.getAreaId(),
                g.getEffect() == TemporaryGrant.Effect.DENY ? "Cấm tạm (DENY)" : "Cấp tạm (ALLOW)",
                g.getStartTime(), g.getEndTime(), g.isRevoked(), g.getReason()});
    }
}
