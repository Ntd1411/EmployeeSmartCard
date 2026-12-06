package com.nhom11.smartcard.host.ui;

import com.nhom11.smartcard.host.db.SqliteOrganizationRepository;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.util.List;
import java.util.Objects;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.ListSelectionModel;
import javax.swing.SortOrder;
import javax.swing.table.DefaultTableModel;

/**
 * Administrative panel for centralized management of Departments and Positions.
 * Feeds the standardized dropdowns in Employee Management (US05) and Access Rules (US01).
 */
public final class OrganizationPanel extends JPanel {

    private final SqliteOrganizationRepository orgRepo;
    private final Runnable onOrganizationChanged;

    private final JLabel statusBanner = new JLabel(
            "Quản lý tập trung danh mục Phòng ban & Chức vụ dùng chung cho Hồ sơ nhân viên và Quy tắc cố định.");

    private final DefaultTableModel deptModel = UiTheme.readOnlyTableModel("Tên phòng ban", "Số nhân viên");
    private final JTable deptTable = new JTable(deptModel);

    private final DefaultTableModel posModel = UiTheme.readOnlyTableModel("Tên chức vụ", "Số nhân viên");
    private final JTable posTable = new JTable(posModel);

    public OrganizationPanel(SqliteOrganizationRepository orgRepo, Runnable onOrganizationChanged) {
        super(new BorderLayout(10, 10));
        this.orgRepo = Objects.requireNonNull(orgRepo, "orgRepo");
        this.onOrganizationChanged = onOrganizationChanged != null ? onOrganizationChanged : () -> { };

        setBackground(UiTheme.APP_BG);
        setBorder(BorderFactory.createEmptyBorder(10, 12, 10, 12));

        UiTheme.setNeutralBanner(statusBanner, statusBanner.getText());
        add(statusBanner, BorderLayout.NORTH);

        JPanel content = new JPanel(new GridLayout(1, 2, 12, 12));
        content.setOpaque(false);
        content.add(buildDepartmentCard());
        content.add(buildPositionCard());

        add(UiTheme.wrapScrollablePage(content), BorderLayout.CENTER);
        refreshData();
    }

    private JPanel buildDepartmentCard() {
        JPanel card = UiTheme.createCardPanel(new BorderLayout(0, 8));
        card.add(UiTheme.createSectionHeader("Danh mục Phòng ban", "Đổi tên sẽ tự cập nhật cho nhân viên và quy tắc liên quan"),
                BorderLayout.NORTH);

        JPanel body = new JPanel(new BorderLayout(0, 8));
        body.setOpaque(false);

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        actions.setOpaque(false);
        JButton addBtn = new JButton("Thêm phòng ban");
        JButton renameBtn = new JButton("Đổi tên");
        JButton deleteBtn = new JButton("Xóa");
        UiTheme.stylePrimaryButton(addBtn);
        UiTheme.styleSecondaryButton(renameBtn);
        UiTheme.styleDangerButton(deleteBtn);

        addBtn.addActionListener(e -> handleAdd(true));
        renameBtn.addActionListener(e -> handleRename(true));
        deleteBtn.addActionListener(e -> handleDelete(true));

        actions.add(addBtn);
        actions.add(renameBtn);
        actions.add(deleteBtn);
        body.add(actions, BorderLayout.NORTH);

        UiTheme.styleTable(deptTable);
        deptTable.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        UiTheme.enableTableSorting(deptTable, 0, SortOrder.ASCENDING);
        JScrollPane sp = UiTheme.createTableScrollPane(deptTable, 10);
        body.add(sp, BorderLayout.CENTER);

        card.add(body, BorderLayout.CENTER);
        return card;
    }

    private JPanel buildPositionCard() {
        JPanel card = UiTheme.createCardPanel(new BorderLayout(0, 8));
        card.add(UiTheme.createSectionHeader("Danh mục Chức vụ", "Đổi tên sẽ tự cập nhật cho nhân viên và quy tắc liên quan"),
                BorderLayout.NORTH);

        JPanel body = new JPanel(new BorderLayout(0, 8));
        body.setOpaque(false);

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        actions.setOpaque(false);
        JButton addBtn = new JButton("Thêm chức vụ");
        JButton renameBtn = new JButton("Đổi tên");
        JButton deleteBtn = new JButton("Xóa");
        UiTheme.stylePrimaryButton(addBtn);
        UiTheme.styleSecondaryButton(renameBtn);
        UiTheme.styleDangerButton(deleteBtn);

        addBtn.addActionListener(e -> handleAdd(false));
        renameBtn.addActionListener(e -> handleRename(false));
        deleteBtn.addActionListener(e -> handleDelete(false));

        actions.add(addBtn);
        actions.add(renameBtn);
        actions.add(deleteBtn);
        body.add(actions, BorderLayout.NORTH);

        UiTheme.styleTable(posTable);
        posTable.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        UiTheme.enableTableSorting(posTable, 0, SortOrder.ASCENDING);
        JScrollPane sp = UiTheme.createTableScrollPane(posTable, 10);
        body.add(sp, BorderLayout.CENTER);

        card.add(body, BorderLayout.CENTER);
        return card;
    }

    private void handleAdd(boolean isDepartment) {
        String label = isDepartment ? "phòng ban" : "chức vụ";
        String input = JOptionPane.showInputDialog(this, "Nhập tên " + label + " mới:", "Thêm " + label,
                JOptionPane.PLAIN_MESSAGE);
        if (input == null) {
            return;
        }
        try {
            if (isDepartment) {
                orgRepo.addDepartment(input);
            } else {
                orgRepo.addPosition(input);
            }
            UiTheme.setBanner(statusBanner, true, "Đã thêm " + label + ": " + input.trim());
            refreshData();
            onOrganizationChanged.run();
        } catch (Exception ex) {
            UiTheme.setBanner(statusBanner, false, ex.getMessage());
            JOptionPane.showMessageDialog(this, ex.getMessage(), "Không thể thêm", JOptionPane.WARNING_MESSAGE);
        }
    }

    private void handleRename(boolean isDepartment) {
        String label = isDepartment ? "phòng ban" : "chức vụ";
        String selected = selectedName(isDepartment ? deptTable : posTable, isDepartment ? deptModel : posModel);
        if (selected == null) {
            JOptionPane.showMessageDialog(this, "Hãy chọn một " + label + " trong bảng.");
            return;
        }
        Object input = JOptionPane.showInputDialog(this,
                "Nhập tên mới cho " + label + " '" + selected + "':",
                "Đổi tên " + label,
                JOptionPane.PLAIN_MESSAGE, null, null, selected);
        if (input == null) {
            return;
        }
        try {
            String newName = input.toString().trim();
            if (isDepartment) {
                orgRepo.renameDepartment(selected, newName);
            } else {
                orgRepo.renamePosition(selected, newName);
            }
            UiTheme.setBanner(statusBanner, true, "Đã đổi tên " + label + " '" + selected + "' → '" + newName + "'.");
            refreshData();
            onOrganizationChanged.run();
        } catch (Exception ex) {
            UiTheme.setBanner(statusBanner, false, ex.getMessage());
            JOptionPane.showMessageDialog(this, ex.getMessage(), "Không thể đổi tên", JOptionPane.WARNING_MESSAGE);
        }
    }

    private void handleDelete(boolean isDepartment) {
        String label = isDepartment ? "phòng ban" : "chức vụ";
        String selected = selectedName(isDepartment ? deptTable : posTable, isDepartment ? deptModel : posModel);
        if (selected == null) {
            JOptionPane.showMessageDialog(this, "Hãy chọn một " + label + " để xóa.");
            return;
        }
        if (JOptionPane.showConfirmDialog(this,
                "Xác nhận xóa " + label + " '" + selected + "'?",
                "Xác nhận xóa", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE) != JOptionPane.YES_OPTION) {
            return;
        }
        try {
            if (isDepartment) {
                orgRepo.deleteDepartment(selected);
            } else {
                orgRepo.deletePosition(selected);
            }
            UiTheme.setBanner(statusBanner, true, "Đã xóa " + label + ": " + selected);
            refreshData();
            onOrganizationChanged.run();
        } catch (Exception ex) {
            UiTheme.setBanner(statusBanner, false, ex.getMessage());
            JOptionPane.showMessageDialog(this, ex.getMessage(), "Không thể xóa", JOptionPane.ERROR_MESSAGE);
        }
    }

    private static String selectedName(JTable table, DefaultTableModel model) {
        int viewRow = table.getSelectedRow();
        if (viewRow < 0) {
            return null;
        }
        int modelRow = table.convertRowIndexToModel(viewRow);
        Object val = model.getValueAt(modelRow, 0);
        return val == null ? null : val.toString();
    }

    public void refreshData() {
        deptModel.setRowCount(0);
        List<String> depts = orgRepo.listDepartments();
        for (String d : depts) {
            deptModel.addRow(new Object[] { d, orgRepo.countEmployeesByDepartment(d) });
        }
        posModel.setRowCount(0);
        List<String> positions = orgRepo.listPositions();
        for (String p : positions) {
            posModel.addRow(new Object[] { p, orgRepo.countEmployeesByPosition(p) });
        }
    }
}
