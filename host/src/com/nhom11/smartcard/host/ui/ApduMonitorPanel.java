package com.nhom11.smartcard.host.ui;

import com.nhom11.smartcard.host.provider.ApduSimulatorCardGateway;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Toolkit;
import java.awt.datatransfer.StringSelection;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.SortOrder;
import javax.swing.SwingConstants;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;

/**
 * Live APDU traffic monitor displaying C-APDU, R-APDU, and status words with color-coded SW badges.
 */
public final class ApduMonitorPanel extends JPanel {

    private static final int MAX_ROWS = 200;

    private final DefaultTableModel model = UiTheme.readOnlyTableModel(
            "Thời gian", "Thẻ / AID", "Command APDU", "Response", "SW", "ms");
    private final JTable table = new JTable(model);
    private final JLabel countLabel = new JLabel("0 lệnh");
    private final Runnable onClear;
    private String lastSystemKey = "";

    public ApduMonitorPanel(Runnable onClear) {
        this.onClear = onClear;
        setLayout(new BorderLayout(0, 8));
        setOpaque(false);

        JPanel card = UiTheme.createCardPanel(new BorderLayout(0, 8));

        JPanel top = new JPanel(new BorderLayout(8, 0));
        top.setOpaque(false);
        top.add(UiTheme.createSectionHeader(
                "Live APDU Monitor",
                "Theo dõi trực tiếp các gói lệnh C-APDU / R-APDU giao tiếp với chip Java Card (PIN đã được che)"),
                BorderLayout.WEST);

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        actions.setOpaque(false);
        countLabel.setForeground(UiTheme.TEXT_SECONDARY);
        countLabel.setFont(countLabel.getFont().deriveFont(Font.BOLD, 12f));

        JButton copyBtn = new JButton("Sao chép log");
        UiTheme.styleSecondaryButton(copyBtn);
        copyBtn.addActionListener(e -> copyAllToClipboard());

        JButton clearBtn = new JButton("Xóa log");
        UiTheme.styleSecondaryButton(clearBtn);
        clearBtn.addActionListener(e -> clear());

        actions.add(countLabel);
        actions.add(copyBtn);
        actions.add(clearBtn);
        top.add(actions, BorderLayout.EAST);

        UiTheme.styleTable(table);
        UiTheme.enableTableSorting(table, 0, SortOrder.DESCENDING, "Command APDU", "Response");
        Font mono = new Font(Font.MONOSPACED, Font.PLAIN, 12);
        table.setFont(mono);
        table.getColumnModel().getColumn(0).setPreferredWidth(92);
        table.getColumnModel().getColumn(1).setPreferredWidth(155);
        table.getColumnModel().getColumn(2).setPreferredWidth(290);
        table.getColumnModel().getColumn(3).setPreferredWidth(230);
        table.getColumnModel().getColumn(4).setPreferredWidth(72);
        table.getColumnModel().getColumn(5).setPreferredWidth(52);

        table.getColumnModel().getColumn(4).setCellRenderer(new SwBadgeRenderer());

        JScrollPane scroll = UiTheme.createTableScrollPane(table, 10);

        card.add(top, BorderLayout.NORTH);
        card.add(scroll, BorderLayout.CENTER);
        add(card, BorderLayout.CENTER);
    }

    /** Appends a system/connection status event (e.g. JCSL probe/fallback) into the unified monitor. */
    public void appendSystemEvent(String source, String message, String statusBadge) {
        if (message == null || message.isBlank()) {
            return;
        }
        String key = source + "|" + message + "|" + statusBadge;
        if (key.equals(lastSystemKey)) {
            return;
        }
        lastSystemKey = key;
        while (model.getRowCount() >= MAX_ROWS) {
            model.removeRow(0);
        }
        String ts = java.time.LocalTime.now().format(java.time.format.DateTimeFormatter.ofPattern("HH:mm:ss"));
        model.addRow(new Object[] {
                ts,
                source == null ? "HOST" : source,
                message,
                "-",
                statusBadge == null ? "INFO" : statusBadge,
                "-"
        });
        countLabel.setText(model.getRowCount() + " dòng");
        int last = model.getRowCount() - 1;
        if (last >= 0) {
            int viewRow = table.convertRowIndexToView(last);
            if (viewRow >= 0) {
                table.scrollRectToVisible(table.getCellRect(viewRow, 0, true));
            }
        }
    }

    /** Appends a single APDU exchange entry and scrolls to the newest row. */
    public void appendEntry(ApduSimulatorCardGateway.ApduLogEntry entry) {
        if (entry == null) {
            return;
        }
        while (model.getRowCount() >= MAX_ROWS) {
            model.removeRow(0);
        }
        model.addRow(new Object[] {
                entry.getTimestamp(),
                entry.getCardLabel(),
                entry.getCommandHex(),
                entry.getResponseHex(),
                String.format("0x%04X", entry.getStatusWord() & 0xFFFF),
                entry.getElapsedMs() + " ms"
        });
        countLabel.setText(model.getRowCount() + " lệnh");
        int last = model.getRowCount() - 1;
        if (last >= 0) {
            int viewRow = table.convertRowIndexToView(last);
            if (viewRow >= 0) {
                table.scrollRectToVisible(table.getCellRect(viewRow, 0, true));
            }
        }
    }

    /** Clears displayed APDU rows. */
    public void clear() {
        model.setRowCount(0);
        lastSystemKey = "";
        countLabel.setText("0 dòng");
        if (onClear != null) {
            onClear.run();
        }
    }

    private void copyAllToClipboard() {
        StringBuilder sb = new StringBuilder();
        for (int r = 0; r < table.getRowCount(); r++) {
            sb.append(table.getValueAt(r, 0)).append('\t')
                    .append(table.getValueAt(r, 1)).append('\t')
                    .append(table.getValueAt(r, 2)).append('\t')
                    .append(table.getValueAt(r, 3)).append('\t')
                    .append(table.getValueAt(r, 4)).append('\t')
                    .append(table.getValueAt(r, 5)).append('\n');
        }
        Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new StringSelection(sb.toString()), null);
    }

    private static final class SwBadgeRenderer extends DefaultTableCellRenderer {
        SwBadgeRenderer() {
            setHorizontalAlignment(SwingConstants.CENTER);
        }

        @Override
        public Component getTableCellRendererComponent(
                JTable table, Object value, boolean isSelected, boolean hasFocus, int row, int column) {
            JLabel lbl = (JLabel) super.getTableCellRendererComponent(table, value, isSelected, hasFocus, row, column);
            String sw = value == null ? "" : value.toString();
            lbl.setFont(new Font(Font.MONOSPACED, Font.BOLD, 12));
            if (!isSelected) {
                if ("0x9000".equalsIgnoreCase(sw) || "ONLINE".equalsIgnoreCase(sw)) {
                    lbl.setBackground(UiTheme.COLOR_ALLOW_BG);
                    lbl.setForeground(UiTheme.COLOR_ALLOW_FG);
                } else if ("VIRTUAL".equalsIgnoreCase(sw) || "INFO".equalsIgnoreCase(sw)) {
                    lbl.setBackground(UiTheme.COLOR_INFO_BG);
                    lbl.setForeground(UiTheme.COLOR_INFO_FG);
                } else if ("OFFLINE".equalsIgnoreCase(sw)) {
                    lbl.setBackground(UiTheme.COLOR_WARN_BG);
                    lbl.setForeground(UiTheme.COLOR_WARN_FG);
                } else {
                    lbl.setBackground(UiTheme.COLOR_DENY_BG);
                    lbl.setForeground(UiTheme.COLOR_DENY_FG);
                }
            }
            lbl.setOpaque(true);
            return lbl;
        }
    }
}
