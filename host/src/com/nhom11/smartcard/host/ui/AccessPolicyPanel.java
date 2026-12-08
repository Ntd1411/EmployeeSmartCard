package com.nhom11.smartcard.host.ui;

import com.nhom11.smartcard.host.model.AccessRule;
import com.nhom11.smartcard.host.model.Area;
import com.nhom11.smartcard.host.model.Employee;
import com.nhom11.smartcard.host.model.TemporaryGrant;
import com.nhom11.smartcard.host.provider.EmployeeProvider;
import com.nhom11.smartcard.host.provider.ManageableAccessPolicyProvider;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import javax.swing.BorderFactory;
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
import javax.swing.ListSelectionModel;
import javax.swing.SortOrder;
import javax.swing.table.DefaultTableModel;

/** Host-side administrative panel for US01 (Permanent Rules) and US02 (Temporary Exceptions). */
public final class AccessPolicyPanel extends JPanel {
    public enum Mode { BOTH, RULES_ONLY, GRANTS_ONLY }

    private static final String ANY_OPTION = "(Không giới hạn)";

    private final ManageableAccessPolicyProvider policies;
    private final EmployeeProvider employees;
    private final Runnable afterChange;
    private final Supplier<List<String>> departmentsSupplier;
    private final Supplier<List<String>> positionsSupplier;

    private final JLabel statusBanner = new JLabel(
            "Chính sách truy cập lưu trên CSDL Host; các thay đổi áp dụng ngay cho lần quẹt thẻ tiếp theo.");
    private final DefaultTableModel ruleModel = UiTheme.readOnlyTableModel(
            "Mã", "Khu vực", "Phòng ban", "Chức vụ", "Kết hợp", "Bật");
    private final DefaultTableModel grantModel = UiTheme.readOnlyTableModel(
            "Mã", "Nhân viên", "Khu vực", "Loại", "Bắt đầu", "Kết thúc", "Thu hồi", "Lý do");
    private final JTable ruleTable = new JTable(ruleModel);
    private final JTable grantTable = new JTable(grantModel);
    private final JLabel ruleTotalVal = new JLabel("0");
    private final JLabel ruleEnabledVal = new JLabel("0");
    private final JLabel ruleDisabledVal = new JLabel("0");
    private final JLabel ruleAreasVal = new JLabel("0");
    private final JLabel grantTotalVal = new JLabel("0");
    private final JLabel grantAllowVal = new JLabel("0");
    private final JLabel grantDenyVal = new JLabel("0");
    private final JLabel grantRevokedVal = new JLabel("0");
    private List<AccessRule> visibleRules = List.of();
    private List<TemporaryGrant> visibleGrants = List.of();

    public AccessPolicyPanel(ManageableAccessPolicyProvider policies, EmployeeProvider employees, Runnable afterChange) {
        this(policies, employees, afterChange, Mode.BOTH, null, null);
    }

    public AccessPolicyPanel(ManageableAccessPolicyProvider policies, EmployeeProvider employees,
            Runnable afterChange, Mode mode) {
        this(policies, employees, afterChange, mode, null, null);
    }

    public AccessPolicyPanel(
            ManageableAccessPolicyProvider policies,
            EmployeeProvider employees,
            Runnable afterChange,
            Mode mode,
            Supplier<List<String>> departmentsSupplier,
            Supplier<List<String>> positionsSupplier) {
        super(new BorderLayout(10, 10));
        setBackground(UiTheme.APP_BG);
        setBorder(BorderFactory.createEmptyBorder(10, 12, 10, 12));
        this.policies = policies;
        this.employees = employees;
        this.afterChange = afterChange != null ? afterChange : () -> { };
        this.departmentsSupplier = departmentsSupplier;
        this.positionsSupplier = positionsSupplier;

        UiTheme.setNeutralBanner(statusBanner, statusBanner.getText());
        add(statusBanner, BorderLayout.NORTH);

        if (mode == Mode.RULES_ONLY) {
            add(UiTheme.wrapScrollablePage(rulesPanel()), BorderLayout.CENTER);
        } else if (mode == Mode.GRANTS_ONLY) {
            add(UiTheme.wrapScrollablePage(grantsPanel()), BorderLayout.CENTER);
        } else {
            JTabbedPane tabs = new JTabbedPane();
            tabs.addTab("Quy tắc cố định", UiTheme.wrapScrollablePage(rulesPanel()));
            tabs.addTab("Ngoại lệ & Quyền tạm", UiTheme.wrapScrollablePage(grantsPanel()));
            add(tabs, BorderLayout.CENTER);
        }
        refreshData();
    }

    private JPanel rulesPanel() {
        JPanel page = new JPanel(new BorderLayout(0, 10));
        page.setOpaque(false);

        JPanel kpiStrip = new JPanel(new GridLayout(1, 4, 10, 0));
        kpiStrip.setOpaque(false);
        kpiStrip.add(UiTheme.createCompactKpiCard("TỔNG QUY TẮC", ruleTotalVal, "Quy tắc cố định đã cấu hình", UiTheme.PRIMARY));
        kpiStrip.add(UiTheme.createCompactKpiCard("ĐANG BẬT", ruleEnabledVal, "Áp dụng khi kiểm soát cửa", UiTheme.SUCCESS));
        kpiStrip.add(UiTheme.createCompactKpiCard("ĐANG TẮT", ruleDisabledVal, "Tạm ngưng hiệu lực", UiTheme.WARNING));
        kpiStrip.add(UiTheme.createCompactKpiCard("KHU VỰC ÁP DỤNG", ruleAreasVal, "Khu vực có quy tắc riêng", new Color(99, 102, 241)));
        page.add(kpiStrip, BorderLayout.NORTH);

        JPanel card = UiTheme.createCardPanel(new BorderLayout(0, 8));
        card.add(UiTheme.createTableSectionHeader("Quy tắc truy cập theo phòng ban / chức vụ", null, ruleTable), BorderLayout.NORTH);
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
        buttons.add(add);
        buttons.add(edit);
        panel.add(buttons, BorderLayout.NORTH);

        UiTheme.styleTable(ruleTable);
        ruleTable.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        UiTheme.enableTableSorting(ruleTable, 1, SortOrder.ASCENDING);
        JScrollPane sp = UiTheme.createTableScrollPane(ruleTable, 10, "Chưa có quy tắc truy cập nào");
        panel.add(sp, BorderLayout.CENTER);
        card.add(panel, BorderLayout.CENTER);
        page.add(card, BorderLayout.CENTER);
        return page;
    }

    private JPanel grantsPanel() {
        JPanel page = new JPanel(new BorderLayout(0, 10));
        page.setOpaque(false);

        JPanel kpiStrip = new JPanel(new GridLayout(1, 4, 10, 0));
        kpiStrip.setOpaque(false);
        kpiStrip.add(UiTheme.createCompactKpiCard("TỔNG NGOẠI LỆ", grantTotalVal, "Tổng quyền tạm đã ghi nhận", UiTheme.PRIMARY));
        kpiStrip.add(UiTheme.createCompactKpiCard("CẤP TẠM (ALLOW)", grantAllowVal, "Đang có hiệu lực mở rộng", UiTheme.SUCCESS));
        kpiStrip.add(UiTheme.createCompactKpiCard("CẤM TẠM (DENY)", grantDenyVal, "Đang chặn ưu tiên cao nhất", UiTheme.DANGER));
        kpiStrip.add(UiTheme.createCompactKpiCard("ĐÃ THU HỒI", grantRevokedVal, "Ngoại lệ đã vô hiệu hóa", UiTheme.WARNING));
        page.add(kpiStrip, BorderLayout.NORTH);

        JPanel card = UiTheme.createCardPanel(new BorderLayout(0, 8));
        card.add(UiTheme.createTableSectionHeader(
                "Ngoại lệ & Quyền truy cập khu vực có thời hạn (Cấp / Cấm)", null, grantTable), BorderLayout.NORTH);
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
                UiTheme.setBanner(statusBanner, true, "Đã thu hồi ngoại lệ " + g.getGrantId() + ".");
                changed();
            } catch (Exception ex) { showError(ex); }
        });
        buttons.add(add);
        buttons.add(edit);
        buttons.add(revoke);
        panel.add(buttons, BorderLayout.NORTH);

        UiTheme.styleTable(grantTable);
        grantTable.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        UiTheme.enableTableSorting(grantTable, 4, SortOrder.DESCENDING, "Lý do");
        JScrollPane sp = UiTheme.createTableScrollPane(grantTable, 10, "Chưa có ngoại lệ hoặc quyền tạm nào");
        panel.add(sp, BorderLayout.CENTER);
        JLabel hint = new JLabel("Ưu tiên: Cấm tạm (DENY) > Cố định (ALLOW) > Cấp tạm (ALLOW) > Mặc định DENY. Giờ địa phương.");
        hint.setForeground(UiTheme.TEXT_SECONDARY);
        panel.add(hint, BorderLayout.SOUTH);
        card.add(panel, BorderLayout.CENTER);
        page.add(card, BorderLayout.CENTER);
        return page;
    }

    private TemporaryGrant selectedGrant() {
        int row = grantTable.getSelectedRow();
        if (row < 0) { message("Hãy chọn một ngoại lệ / quyền tạm."); return null; }
        return visibleGrants.get(grantTable.convertRowIndexToModel(row));
    }

    private void editRule(AccessRule old) {
        JComboBox<Area> area = new JComboBox<>(policies.findAllAreas().toArray(Area[]::new));
        JComboBox<String> department = buildMasterCombo(departmentsSupplier, true, old == null ? null : old.getDepartment());
        JComboBox<String> position = buildMasterCombo(positionsSupplier, false, old == null ? null : old.getPosition());
        JComboBox<AccessRule.MatchMode> mode = new JComboBox<>(AccessRule.MatchMode.values());
        JCheckBox enabled = new JCheckBox("Đang bật", old == null || old.isEnabled());
        if (old != null) {
            selectArea(area, old.getAreaId());
            mode.setSelectedItem(old.getMatchMode());
        }
        JPanel form = new JPanel(new GridLayout(0, 2, 6, 6));
        addField(form, "Khu vực", area);
        addField(form, "Phòng ban", department);
        addField(form, "Chức vụ", position);
        addField(form, "Khi chọn cả hai: OR hoặc AND", mode);
        addField(form, "Trạng thái", enabled);
        if (JOptionPane.showConfirmDialog(this, form, old == null ? "Tạo quy tắc" : "Sửa quy tắc",
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE) != JOptionPane.OK_OPTION) return;
        try {
            Area a = (Area) area.getSelectedItem();
            if (a == null) throw new IllegalArgumentException("Chưa có khu vực.");
            String deptVal = parseComboOptional(department);
            String posVal = parseComboOptional(position);
            AccessRule candidate = new AccessRule(
                    old == null ? newId("RULE") : old.getRuleId(),
                    a.getAreaId(),
                    deptVal,
                    posVal,
                    (AccessRule.MatchMode) mode.getSelectedItem(),
                    enabled.isSelected());

            Optional<AccessRule> dupOpt = findDuplicateRule(policies.listRules(), candidate);
            if (dupOpt.isPresent()) {
                AccessRule dup = dupOpt.get();
                if (dup.isEnabled()) {
                    JOptionPane.showMessageDialog(this,
                            "Quy tắc '" + dup.getRuleId() + "' với cùng tiêu chí đã tồn tại và đang bật.\n"
                                    + "Không thể tạo quy tắc trùng lặp.",
                            "Trùng quy tắc cố định",
                            JOptionPane.WARNING_MESSAGE);
                    return;
                }
                int confirm = JOptionPane.showConfirmDialog(this,
                        "Quy tắc '" + dup.getRuleId() + "' đã tồn tại và đang ở trạng thái tắt.\n"
                                + "Xác nhận bật lại quy tắc này?",
                        "Quy tắc đã tồn tại (đang tắt)",
                        JOptionPane.YES_NO_OPTION,
                        JOptionPane.QUESTION_MESSAGE);
                if (confirm == JOptionPane.YES_OPTION) {
                    AccessRule reactivated = new AccessRule(
                            dup.getRuleId(), dup.getAreaId(), dup.getDepartment(), dup.getPosition(),
                            dup.getMatchMode(), true);
                    policies.saveRule(reactivated);
                    UiTheme.setBanner(statusBanner, true, "Đã bật lại quy tắc cố định " + dup.getRuleId() + ".");
                    changed();
                }
                return;
            }

            policies.saveRule(candidate);
            UiTheme.setBanner(statusBanner, true,
                    (old == null ? "Đã tạo quy tắc cố định " : "Đã cập nhật quy tắc ") + candidate.getRuleId() + ".");
            changed();
        } catch (Exception ex) { showError(ex); }
    }

    private void editGrant(TemporaryGrant old) {
        if (old != null && old.isRevoked()) { message("Ngoại lệ đã thu hồi không thể sửa; hãy tạo mới."); return; }
        List<Employee> empList = employees.findAll();
        SearchableSelector<Employee> employeeSelector = new SearchableSelector<>(
                Employee::getEmployeeId,
                emp -> emp.getEmployeeId() + " — " + emp.getFullName() + " (" + emp.getDepartment() + ")",
                300);
        employeeSelector.setSearchable(true);
        employeeSelector.setItems(empList);

        JComboBox<Area> area = new JComboBox<>(policies.findAllAreas().toArray(Area[]::new));
        JComboBox<TemporaryGrant.Effect> effect = new JComboBox<>(TemporaryGrant.Effect.values());
        LocalDateTime now = LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS);
        DateTimePickerField start = new DateTimePickerField(DateTimePickerField.Mode.DATE_TIME, 18);
        DateTimePickerField end = new DateTimePickerField(DateTimePickerField.Mode.DATE_TIME, 18);
        start.setText(old == null ? now.format(UiTheme.DATE_TIME_FMT) : old.getStartTime().format(UiTheme.DATE_TIME_FMT));
        end.setText(old == null ? now.plusHours(2).format(UiTheme.DATE_TIME_FMT) : old.getEndTime().format(UiTheme.DATE_TIME_FMT));
        JTextField reason = new JTextField(old == null ? "" : old.getReason());
        if (old != null) {
            selectArea(area, old.getAreaId());
            effect.setSelectedItem(old.getEffect());
            employeeSelector.selectByPredicate(emp -> emp.getEmployeeId().equals(old.getEmployeeId()));
        }
        JPanel form = new JPanel(new GridLayout(0, 2, 6, 6));
        addField(form, "Nhân viên", employeeSelector);
        addField(form, "Khu vực", area);
        addField(form, "Loại (ALLOW = Cấp / DENY = Cấm)", effect);
        addField(form, "Bắt đầu (yyyy-MM-dd HH:mm:ss)", start);
        addField(form, "Kết thúc (yyyy-MM-dd HH:mm:ss)", end);
        addField(form, "Lý do", reason);
        if (JOptionPane.showConfirmDialog(this, form, old == null ? "Thêm ngoại lệ / quyền tạm" : "Sửa ngoại lệ / quyền tạm",
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE) != JOptionPane.OK_OPTION) return;
        try {
            Employee emp = employeeSelector.getSelectedItem();
            Area a = (Area) area.getSelectedItem();
            TemporaryGrant.Effect chosenEffect = (TemporaryGrant.Effect) effect.getSelectedItem();
            if (emp == null || a == null || chosenEffect == null) {
                throw new IllegalArgumentException("Chưa có nhân viên, khu vực hoặc loại ngoại lệ.");
            }
            LocalDateTime from = UiTheme.parseDateTime(start.getText());
            LocalDateTime to = UiTheme.parseDateTime(end.getText());
            TemporaryGrant candidate = new TemporaryGrant(old == null ? newId("GRANT") : old.getGrantId(),
                    emp.getEmployeeId(), a.getAreaId(), from, to, false, reason.getText().trim(), chosenEffect);

            GrantConflict conflict = analyzeGrantConflict(
                    policies.listGrants(), policies.listRules(), emp, candidate, LocalDateTime.now());
            if (conflict.type() == GrantConflict.Type.SAME_EFFECT_ACTIVE_OVERLAP) {
                TemporaryGrant dup = conflict.conflictingGrant();
                JOptionPane.showMessageDialog(this,
                        "Đã tồn tại ngoại lệ cùng loại '" + dup.getGrantId() + "' (" + dup.getEffect()
                                + ") trong khung giờ giao nhau:\n"
                                + dup.getStartTime().format(UiTheme.DATE_TIME_FMT) + " → "
                                + dup.getEndTime().format(UiTheme.DATE_TIME_FMT)
                                + "\nHãy sửa trực tiếp bản ghi hiện có thay vì tạo trùng.",
                        "Trùng khung giờ ngoại lệ",
                        JOptionPane.WARNING_MESSAGE);
                return;
            }
            if (conflict.type() == GrantConflict.Type.OPPOSITE_EFFECT_OVERLAP) {
                TemporaryGrant other = conflict.conflictingGrant();
                int confirm = JOptionPane.showConfirmDialog(this,
                        "Nhân viên đang có ngoại lệ ngược loại '" + other.getGrantId() + "' (" + other.getEffect()
                                + ") giao khung giờ (" + other.getStartTime().format(UiTheme.DATE_TIME_FMT)
                                + " → " + other.getEndTime().format(UiTheme.DATE_TIME_FMT) + ").\n"
                                + "Lưu ý: Cấm tạm (DENY) luôn ưu tiên cao hơn Cấp tạm (ALLOW).\nXác nhận vẫn lưu?",
                        "Xung đột ngoại lệ ALLOW / DENY",
                        JOptionPane.YES_NO_OPTION,
                        JOptionPane.WARNING_MESSAGE);
                if (confirm != JOptionPane.YES_OPTION) {
                    return;
                }
            } else if (conflict.type() == GrantConflict.Type.REVOKED_OVERLAP) {
                TemporaryGrant rev = conflict.conflictingGrant();
                int confirm = JOptionPane.showConfirmDialog(this,
                        "Trước đây từng có ngoại lệ '" + rev.getGrantId() + "' đã thu hồi trong khung giờ này.\n"
                                + "Xác nhận tạo ngoại lệ mới?",
                        "Xác nhận tạo lại ngoại lệ",
                        JOptionPane.YES_NO_OPTION,
                        JOptionPane.QUESTION_MESSAGE);
                if (confirm != JOptionPane.YES_OPTION) {
                    return;
                }
            } else if (conflict.type() == GrantConflict.Type.REDUNDANT_WITH_PERMANENT_RULE) {
                AccessRule perm = conflict.matchingPermanentRule();
                int confirm = JOptionPane.showConfirmDialog(this,
                        "Nhân viên này đã có quy tắc cố định '" + perm.getRuleId()
                                + "' đang bật cho khu vực này.\nVẫn muốn tạo quyền cấp tạm?",
                        "Đã có quy tắc cố định",
                        JOptionPane.YES_NO_OPTION,
                        JOptionPane.QUESTION_MESSAGE);
                if (confirm != JOptionPane.YES_OPTION) {
                    return;
                }
            }

            policies.saveGrant(candidate);
            UiTheme.setBanner(statusBanner, true,
                    (old == null ? "Đã thêm ngoại lệ " : "Đã cập nhật ngoại lệ ") + candidate.getGrantId() + ".");
            changed();
        } catch (Exception ex) { showError(ex); }
    }

    /** Finds an existing US01 rule with identical criteria (area, department, position, matchMode), ignoring self. */
    public static Optional<AccessRule> findDuplicateRule(List<AccessRule> existing, AccessRule candidate) {
        for (AccessRule r : existing) {
            if (r.getRuleId().equals(candidate.getRuleId())) {
                continue;
            }
            if (r.getAreaId().equals(candidate.getAreaId())
                    && r.getMatchMode() == candidate.getMatchMode()
                    && sameOptionalText(r.getDepartment(), candidate.getDepartment())
                    && sameOptionalText(r.getPosition(), candidate.getPosition())) {
                return Optional.of(r);
            }
        }
        return Optional.empty();
    }

    /** Evaluates all 5 US02 overlap/redundancy cases for a candidate TemporaryGrant. */
    public static GrantConflict analyzeGrantConflict(
            List<TemporaryGrant> existingGrants,
            List<AccessRule> permanentRules,
            Employee employee,
            TemporaryGrant candidate,
            LocalDateTime referenceNow) {
        TemporaryGrant oppositeOverlap = null;
        TemporaryGrant revokedOverlap = null;

        for (TemporaryGrant g : existingGrants) {
            if (g.getGrantId().equals(candidate.getGrantId())) {
                continue;
            }
            if (!g.getEmployeeId().equals(candidate.getEmployeeId())
                    || !g.getAreaId().equals(candidate.getAreaId())) {
                continue;
            }
            if (!intervalsOverlap(g.getStartTime(), g.getEndTime(), candidate.getStartTime(), candidate.getEndTime())) {
                continue;
            }
            if (g.isRevoked()) {
                if (revokedOverlap == null) {
                    revokedOverlap = g;
                }
                continue;
            }
            boolean alreadyExpired = referenceNow != null && g.getEndTime().isBefore(referenceNow);
            if (g.getEffect() == candidate.getEffect() && !alreadyExpired) {
                return new GrantConflict(GrantConflict.Type.SAME_EFFECT_ACTIVE_OVERLAP, g, null);
            }
            if (g.getEffect() != candidate.getEffect() && oppositeOverlap == null) {
                oppositeOverlap = g;
            }
        }

        if (oppositeOverlap != null) {
            return new GrantConflict(GrantConflict.Type.OPPOSITE_EFFECT_OVERLAP, oppositeOverlap, null);
        }
        if (revokedOverlap != null) {
            return new GrantConflict(GrantConflict.Type.REVOKED_OVERLAP, revokedOverlap, null);
        }
        if (candidate.getEffect() == TemporaryGrant.Effect.ALLOW && employee != null && permanentRules != null) {
            for (AccessRule rule : permanentRules) {
                if (rule.getAreaId().equals(candidate.getAreaId()) && rule.matches(employee)) {
                    return new GrantConflict(GrantConflict.Type.REDUNDANT_WITH_PERMANENT_RULE, null, rule);
                }
            }
        }
        return new GrantConflict(GrantConflict.Type.NONE, null, null);
    }

    private static boolean intervalsOverlap(LocalDateTime s1, LocalDateTime e1, LocalDateTime s2, LocalDateTime e2) {
        return !s1.isAfter(e2) && !s2.isAfter(e1);
    }

    private static boolean sameOptionalText(String a, String b) {
        String na = a == null ? "" : a.trim();
        String nb = b == null ? "" : b.trim();
        return na.equalsIgnoreCase(nb);
    }

    public record GrantConflict(Type type, TemporaryGrant conflictingGrant, AccessRule matchingPermanentRule) {
        public enum Type {
            NONE,
            SAME_EFFECT_ACTIVE_OVERLAP,
            OPPOSITE_EFFECT_OVERLAP,
            REVOKED_OVERLAP,
            REDUNDANT_WITH_PERMANENT_RULE
        }
    }

    private JComboBox<String> buildMasterCombo(
            Supplier<List<String>> supplier, boolean isDepartment, String currentValue) {
        Set<String> options = new LinkedHashSet<>();
        options.add(ANY_OPTION);
        if (supplier != null) {
            List<String> provided = supplier.get();
            if (provided != null) {
                for (String s : provided) {
                    if (s != null && !s.isBlank()) {
                        options.add(s.trim());
                    }
                }
            }
        } else {
            for (Employee emp : employees.findAll()) {
                String v = isDepartment ? emp.getDepartment() : emp.getPosition();
                if (v != null && !v.isBlank()) {
                    options.add(v.trim());
                }
            }
        }
        if (currentValue != null && !currentValue.isBlank()) {
            options.add(currentValue.trim());
        }
        JComboBox<String> combo = new JComboBox<>(options.toArray(String[]::new));
        combo.setSelectedItem(currentValue == null || currentValue.isBlank() ? ANY_OPTION : currentValue.trim());
        return combo;
    }

    private static String parseComboOptional(JComboBox<String> combo) {
        Object sel = combo.getSelectedItem();
        if (sel == null) {
            return null;
        }
        String text = sel.toString().trim();
        return text.isEmpty() || ANY_OPTION.equals(text) ? null : text;
    }

    private static String newId(String prefix) { return prefix + "-" + UUID.randomUUID(); }

    private static void selectArea(JComboBox<Area> box, String id) {
        for (int i = 0; i < box.getItemCount(); i++) {
            if (box.getItemAt(i).getAreaId().equals(id)) box.setSelectedIndex(i);
        }
    }

    private static void addField(JPanel p, String text, java.awt.Component field) {
        p.add(new JLabel(text));
        p.add(field);
    }

    private void changed() { refreshData(); afterChange.run(); }
    private void message(String text) { JOptionPane.showMessageDialog(this, text); }
    private void showError(Exception e) {
        UiTheme.setBanner(statusBanner, false, e.getMessage());
        JOptionPane.showMessageDialog(this, "Không lưu được: " + e.getMessage(), "Lỗi", JOptionPane.ERROR_MESSAGE);
    }

    public void refreshData() {
        visibleRules = policies.listRules();
        visibleGrants = policies.listGrants();
        int enabledCount = 0;
        Set<String> ruleAreas = new HashSet<>();
        ruleModel.setRowCount(0);
        for (AccessRule r : visibleRules) {
            if (r.isEnabled()) {
                enabledCount++;
            }
            if (r.getAreaId() != null) {
                ruleAreas.add(r.getAreaId());
            }
            ruleModel.addRow(new Object[] {
                    r.getRuleId(), r.getAreaId(),
                    r.getDepartment() == null ? "-" : r.getDepartment(),
                    r.getPosition() == null ? "-" : r.getPosition(),
                    r.getMatchMode(), r.isEnabled() ? "Đang bật" : "Đang tắt" });
        }
        ruleTotalVal.setText(String.valueOf(visibleRules.size()));
        ruleEnabledVal.setText(String.valueOf(enabledCount));
        ruleDisabledVal.setText(String.valueOf(visibleRules.size() - enabledCount));
        ruleAreasVal.setText(String.valueOf(ruleAreas.size()));

        int allowActiveCount = 0;
        int denyActiveCount = 0;
        int revokedCount = 0;
        grantModel.setRowCount(0);
        for (TemporaryGrant g : visibleGrants) {
            if (g.isRevoked()) {
                revokedCount++;
            } else if (g.getEffect() == TemporaryGrant.Effect.DENY) {
                denyActiveCount++;
            } else {
                allowActiveCount++;
            }
            grantModel.addRow(new Object[] {
                    g.getGrantId(), g.getEmployeeId(), g.getAreaId(),
                    g.getEffect() == TemporaryGrant.Effect.DENY ? "Cấm tạm (DENY)" : "Cấp tạm (ALLOW)",
                    g.getStartTime().format(UiTheme.DATE_TIME_FMT),
                    g.getEndTime().format(UiTheme.DATE_TIME_FMT),
                    g.isRevoked() ? "Đã thu hồi" : "Hiệu lực",
                    g.getReason() });
        }
        grantTotalVal.setText(String.valueOf(visibleGrants.size()));
        grantAllowVal.setText(String.valueOf(allowActiveCount));
        grantDenyVal.setText(String.valueOf(denyActiveCount));
        grantRevokedVal.setText(String.valueOf(revokedCount));
    }
}
