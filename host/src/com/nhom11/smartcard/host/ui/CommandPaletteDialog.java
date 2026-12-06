package com.nhom11.smartcard.host.ui;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import javax.swing.BorderFactory;
import javax.swing.DefaultListModel;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.KeyStroke;
import javax.swing.ListCellRenderer;
import javax.swing.ListSelectionModel;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

/**
 * Ctrl+K Command Palette dialog for quick navigation, employee/card lookup, and system actions.
 */
final class CommandPaletteDialog extends JDialog {

    static final class PaletteItem {
        final String category;
        final String title;
        final String subtitle;
        final Color badgeColor;
        final Runnable action;

        PaletteItem(String category, String title, String subtitle, Color badgeColor, Runnable action) {
            this.category = category;
            this.title = title;
            this.subtitle = subtitle == null ? "" : subtitle;
            this.badgeColor = badgeColor == null ? UiTheme.PRIMARY : badgeColor;
            this.action = action;
        }
    }

    private final List<PaletteItem> allItems;
    private final DefaultListModel<PaletteItem> listModel = new DefaultListModel<>();
    private final JList<PaletteItem> resultList = new JList<>(listModel);
    private final JTextField searchField = new JTextField();

    private CommandPaletteDialog(JFrame owner, List<PaletteItem> items) {
        super(owner, "Tìm nhanh (Ctrl+K)", true);
        this.allItems = new ArrayList<>(items);

        setUndecorated(true);
        setSize(580, 410);
        setLocationRelativeTo(owner);

        JPanel shell = new JPanel(new BorderLayout(0, 10)) {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(UiTheme.CARD_BG);
                g2.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 16, 16);
                g2.setColor(UiTheme.CARD_BORDER);
                g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 16, 16);
                g2.dispose();
            }
        };
        shell.setOpaque(false);
        shell.setBorder(BorderFactory.createEmptyBorder(14, 14, 12, 14));

        JPanel searchHeader = new JPanel(new BorderLayout(8, 6));
        searchHeader.setOpaque(false);

        JLabel hintTop = new JLabel("TÌM NHANH LỆNH, MÀN HÌNH, NHÂN VIÊN & THẺ (ESC ĐỂ ĐÓNG)");
        hintTop.setFont(UiTheme.resolveCrispFont(10).deriveFont(Font.BOLD, 10.5f));
        hintTop.setForeground(UiTheme.TEXT_SECONDARY);

        searchField.setPreferredSize(new Dimension(540, 38));
        searchField.setFont(UiTheme.resolveCrispFont(14));
        searchField.putClientProperty("JTextField.placeholderText",
                "Gõ tên màn hình, mã nhân viên, mã thẻ hoặc thao tác...");
        searchHeader.add(hintTop, BorderLayout.NORTH);
        searchHeader.add(searchField, BorderLayout.CENTER);

        resultList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        resultList.setFixedCellHeight(48);
        resultList.setBackground(UiTheme.CARD_BG);
        resultList.setCellRenderer(new PaletteCellRenderer());
        resultList.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));

        JScrollPane scroll = new JScrollPane(resultList);
        scroll.setBorder(BorderFactory.createLineBorder(UiTheme.CARD_BORDER));
        scroll.getViewport().setBackground(UiTheme.CARD_BG);

        JLabel footerHint = new JLabel("Up/Down để chọn · Enter để mở · Esc để thoát");
        footerHint.setFont(UiTheme.resolveCrispFont(11).deriveFont(Font.PLAIN, 11f));
        footerHint.setForeground(UiTheme.TEXT_SECONDARY);

        shell.add(searchHeader, BorderLayout.NORTH);
        shell.add(scroll, BorderLayout.CENTER);
        shell.add(footerHint, BorderLayout.SOUTH);

        setContentPane(shell);

        getRootPane().registerKeyboardAction(
                e -> dispose(),
                KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0),
                JComponent.WHEN_IN_FOCUSED_WINDOW);

        searchField.getDocument().addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent e) {
                refilter();
            }

            @Override
            public void removeUpdate(DocumentEvent e) {
                refilter();
            }

            @Override
            public void changedUpdate(DocumentEvent e) {
                refilter();
            }
        });

        searchField.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                int count = listModel.getSize();
                if (e.getKeyCode() == KeyEvent.VK_DOWN && count > 0) {
                    int next = Math.min(count - 1, resultList.getSelectedIndex() + 1);
                    resultList.setSelectedIndex(next);
                    resultList.ensureIndexIsVisible(next);
                    e.consume();
                } else if (e.getKeyCode() == KeyEvent.VK_UP && count > 0) {
                    int prev = Math.max(0, resultList.getSelectedIndex() - 1);
                    resultList.setSelectedIndex(prev);
                    resultList.ensureIndexIsVisible(prev);
                    e.consume();
                } else if (e.getKeyCode() == KeyEvent.VK_ENTER) {
                    executeSelected();
                }
            }
        });

        resultList.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() >= 1 && resultList.getSelectedIndex() >= 0) {
                    executeSelected();
                }
            }
        });

        refilter();
    }

    static void open(JFrame owner, List<PaletteItem> items) {
        if (owner == null || !owner.isShowing() || items == null) {
            return;
        }
        CommandPaletteDialog dialog = new CommandPaletteDialog(owner, items);
        dialog.searchField.requestFocusInWindow();
        dialog.setVisible(true);
    }

    private void refilter() {
        String query = searchField.getText() == null
                ? ""
                : searchField.getText().trim().toLowerCase(Locale.ROOT);
        listModel.clear();
        for (PaletteItem item : allItems) {
            String haystack = (item.category + " " + item.title + " " + item.subtitle).toLowerCase(Locale.ROOT);
            if (query.isEmpty() || haystack.contains(query)) {
                listModel.addElement(item);
            }
        }
        if (!listModel.isEmpty()) {
            resultList.setSelectedIndex(0);
        }
    }

    private void executeSelected() {
        PaletteItem item = resultList.getSelectedValue();
        if (item == null) {
            return;
        }
        dispose();
        if (item.action != null) {
            item.action.run();
        }
    }

    private static final class PaletteCellRenderer extends JPanel implements ListCellRenderer<PaletteItem> {

        private final JLabel badge = new JLabel();
        private final JLabel titleLbl = new JLabel();
        private final JLabel subLbl = new JLabel();

        PaletteCellRenderer() {
            setLayout(new BorderLayout(10, 0));
            setBorder(BorderFactory.createEmptyBorder(6, 10, 6, 10));

            badge.setFont(UiTheme.resolveCrispFont(10).deriveFont(Font.BOLD, 10.5f));
            badge.setOpaque(true);
            badge.setBorder(BorderFactory.createEmptyBorder(3, 8, 3, 8));

            JPanel badgeWrap = new JPanel(new BorderLayout());
            badgeWrap.setOpaque(false);
            badgeWrap.add(badge, BorderLayout.NORTH);

            JPanel textStack = new JPanel(new BorderLayout(0, 2));
            textStack.setOpaque(false);
            titleLbl.setFont(UiTheme.resolveCrispFont(13).deriveFont(Font.BOLD, 13f));
            subLbl.setFont(UiTheme.resolveCrispFont(11).deriveFont(Font.PLAIN, 11.5f));
            textStack.add(titleLbl, BorderLayout.NORTH);
            textStack.add(subLbl, BorderLayout.SOUTH);

            add(textStack, BorderLayout.CENTER);
            add(badgeWrap, BorderLayout.EAST);
        }

        @Override
        public Component getListCellRendererComponent(
                JList<? extends PaletteItem> list,
                PaletteItem value,
                int index,
                boolean isSelected,
                boolean cellHasFocus) {
            titleLbl.setText(value.title);
            subLbl.setText(value.subtitle);
            badge.setText(value.category);

            if (isSelected) {
                setBackground(UiTheme.isDarkMode() ? new Color(30, 58, 138) : new Color(239, 246, 255));
            } else {
                setBackground(index % 2 == 0 ? UiTheme.CARD_BG : UiTheme.ZEBRA_ROW);
            }
            titleLbl.setForeground(UiTheme.TEXT_PRIMARY);
            subLbl.setForeground(UiTheme.TEXT_SECONDARY);
            badge.setBackground(new Color(value.badgeColor.getRed(), value.badgeColor.getGreen(),
                    value.badgeColor.getBlue(), UiTheme.isDarkMode() ? 70 : 30));
            badge.setForeground(UiTheme.isDarkMode() ? new Color(226, 232, 240) : value.badgeColor);
            return this;
        }
    }
}
