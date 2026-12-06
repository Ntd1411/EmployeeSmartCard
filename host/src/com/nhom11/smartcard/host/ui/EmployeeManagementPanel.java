package com.nhom11.smartcard.host.ui;

import com.nhom11.smartcard.host.model.Employee;
import com.nhom11.smartcard.host.model.VirtualCard;
import com.nhom11.smartcard.host.provider.VirtualCardProvider;
import com.nhom11.smartcard.host.service.CardPhotoService;
import com.nhom11.smartcard.host.service.EmployeeManagementService;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Insets;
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
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.SortOrder;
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

    private final JLabel detailIdLabel = new JLabel("-");
    private final JLabel detailNameLabel = new JLabel("-");
    private final JLabel detailDeptLabel = new JLabel("-");
    private final JLabel detailPosLabel = new JLabel("-");
    private final JLabel detailStatusLabel = new JLabel("-");
    private final JLabel detailCardLabel = new JLabel("-");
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
        tableCard.add(UiTheme.createSectionHeader("Danh sách nhân viên", null), BorderLayout.NORTH);
        JScrollPane tableScroll = UiTheme.createTableScrollPane(table, 10);
        tableCard.add(tableScroll, BorderLayout.CENTER);

        JPanel rightPanel = UiTheme.createCardPanel(new BorderLayout(0, 12));
        rightPanel.setPreferredSize(new Dimension(370, 0));

        JPanel infoSection = new JPanel(new BorderLayout(0, 8));
        infoSection.setOpaque(false);
        infoSection.add(UiTheme.createSectionHeader("Chi tiết hồ sơ nhân viên", null), BorderLayout.NORTH);
        JPanel infoGrid = new JPanel(new GridBagLayout());
        infoGrid.setOpaque(false);
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(4, 6, 4, 6);
        gbc.anchor = GridBagConstraints.WEST;
        gbc.fill = GridBagConstraints.HORIZONTAL;

        addDetailRow(infoGrid, gbc, 0, "Mã nhân viên:", detailIdLabel);
        addDetailRow(infoGrid, gbc, 1, "Họ và tên:", detailNameLabel);
        addDetailRow(infoGrid, gbc, 2, "Phòng ban:", detailDeptLabel);
        addDetailRow(infoGrid, gbc, 3, "Chức vụ:", detailPosLabel);
        addDetailRow(infoGrid, gbc, 4, "Trạng thái:", detailStatusLabel);
        addDetailRow(infoGrid, gbc, 5, "Thẻ gắn kết:", detailCardLabel);
        infoSection.add(infoGrid, BorderLayout.CENTER);

        rightPanel.add(infoSection, BorderLayout.NORTH);
        if (photoWidget != null) {
            rightPanel.add(photoWidget, BorderLayout.CENTER);
        }

        JPanel rightWrap = new JPanel(new BorderLayout());
        rightWrap.setOpaque(false);
        rightWrap.add(rightPanel, BorderLayout.NORTH);

        JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, tableCard, rightWrap);
        split.setResizeWeight(0.64);
        split.setOpaque(false);
        split.setBorder(null);
        return split;
    }

    private static void addDetailRow(JPanel panel, GridBagConstraints gbc, int row, String label, JLabel value) {
        gbc.gridx = 0;
        gbc.gridy = row;
        gbc.weightx = 0.0;
        panel.add(new JLabel(label), gbc);

        gbc.gridx = 1;
        gbc.weightx = 1.0;
        value.setFont(value.getFont().deriveFont(Font.BOLD));
        panel.add(value, gbc);
    }

    private void updateSelectedDetails() {
        Employee emp = getSelectedEmployee();
        if (emp == null) {
            detailIdLabel.setText("-");
            detailNameLabel.setText("-");
            detailDeptLabel.setText("-");
            detailPosLabel.setText("-");
            detailStatusLabel.setText("-");
            detailCardLabel.setText("-");
            if (photoWidget != null) {
                photoWidget.setTargetCard(null, false);
            }
            return;
        }

        detailIdLabel.setText(emp.getEmployeeId());
        detailNameLabel.setText(emp.getFullName());
        detailDeptLabel.setText(emp.getDepartment());
        detailPosLabel.setText(emp.getPosition());
        detailStatusLabel.setText(emp.isActive() ? "Đang làm việc" : "Ngừng làm việc");
        detailCardLabel.setText(describeLinkedCards(emp.getEmployeeId()));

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
