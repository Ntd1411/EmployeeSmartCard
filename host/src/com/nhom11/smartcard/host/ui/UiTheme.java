package com.nhom11.smartcard.host.ui;

import com.formdev.flatlaf.FlatDarkLaf;
import com.formdev.flatlaf.FlatLightLaf;
import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GraphicsEnvironment;
import java.awt.Insets;
import java.awt.LayoutManager;
import java.awt.RenderingHints;
import java.awt.event.HierarchyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseMotionAdapter;
import java.text.Collator;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.swing.BorderFactory;
import javax.swing.Icon;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JViewport;
import javax.swing.RowSorter;
import javax.swing.ScrollPaneConstants;
import javax.swing.Scrollable;
import javax.swing.SortOrder;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.UIManager;
import javax.swing.WindowConstants;
import javax.swing.plaf.basic.BasicLabelUI;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import javax.swing.table.JTableHeader;
import javax.swing.table.TableModel;
import javax.swing.table.TableRowSorter;

/**
 * Shared formatting, Enterprise Navy & Slate palette, and visual helpers across all Swing panels.
 */
final class UiTheme {

    static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd");
    static final DateTimeFormatter DATE_TIME_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private static final Color LIGHT_ALLOW_BG = new Color(220, 245, 228);
    private static final Color LIGHT_ALLOW_FG = new Color(20, 110, 45);
    private static final Color LIGHT_DENY_BG = new Color(252, 225, 225);
    private static final Color LIGHT_DENY_FG = new Color(165, 28, 28);
    private static final Color LIGHT_NEUTRAL_BG = new Color(240, 244, 248);
    private static final Color LIGHT_NEUTRAL_FG = new Color(45, 55, 72);
    private static final Color LIGHT_WARN_BG = new Color(254, 243, 199);
    private static final Color LIGHT_WARN_FG = new Color(146, 64, 14);
    private static final Color LIGHT_INFO_BG = new Color(219, 234, 254);
    private static final Color LIGHT_INFO_FG = new Color(29, 78, 216);

    private static final Color DARK_ALLOW_BG = new Color(20, 83, 45);
    private static final Color DARK_ALLOW_FG = new Color(134, 239, 172);
    private static final Color DARK_DENY_BG = new Color(127, 29, 29);
    private static final Color DARK_DENY_FG = new Color(252, 165, 165);
    private static final Color DARK_NEUTRAL_BG = new Color(38, 51, 72);
    private static final Color DARK_NEUTRAL_FG = new Color(226, 232, 240);
    private static final Color DARK_WARN_BG = new Color(120, 53, 15);
    private static final Color DARK_WARN_FG = new Color(253, 224, 71);
    private static final Color DARK_INFO_BG = new Color(30, 58, 138);
    private static final Color DARK_INFO_FG = new Color(147, 197, 253);

    private static final Color LIGHT_APP_BG = new Color(241, 245, 249);
    private static final Color LIGHT_CARD_BG = Color.WHITE;
    private static final Color LIGHT_CARD_BORDER = new Color(226, 232, 240);
    private static final Color LIGHT_TEXT_PRIMARY = new Color(15, 23, 42);
    private static final Color LIGHT_TEXT_SECONDARY = new Color(100, 116, 139);
    private static final Color LIGHT_ZEBRA_ROW = new Color(248, 250, 252);
    private static final Color LIGHT_TABLE_SELECT_BG = new Color(239, 246, 255);
    private static final Color LIGHT_TABLE_HEADER_BG = new Color(248, 250, 252);
    private static final Color LIGHT_TABLE_HEADER_FG = new Color(51, 65, 85);

    private static final Color DARK_APP_BG = new Color(15, 23, 42);
    private static final Color DARK_CARD_BG = new Color(30, 41, 59);
    private static final Color DARK_CARD_BORDER = new Color(51, 65, 85);
    private static final Color DARK_TEXT_PRIMARY = new Color(241, 245, 249);
    private static final Color DARK_TEXT_SECONDARY = new Color(148, 163, 184);
    private static final Color DARK_ZEBRA_ROW = new Color(38, 51, 72);
    private static final Color DARK_TABLE_SELECT_BG = new Color(30, 58, 138);
    private static final Color DARK_TABLE_HEADER_BG = new Color(23, 33, 50);
    private static final Color DARK_TABLE_HEADER_FG = new Color(203, 213, 225);

    private static boolean darkMode = false;

    static Color COLOR_ALLOW_BG = LIGHT_ALLOW_BG;
    static Color COLOR_ALLOW_FG = LIGHT_ALLOW_FG;
    static Color COLOR_DENY_BG = LIGHT_DENY_BG;
    static Color COLOR_DENY_FG = LIGHT_DENY_FG;
    static Color COLOR_NEUTRAL_BG = LIGHT_NEUTRAL_BG;
    static Color COLOR_NEUTRAL_FG = LIGHT_NEUTRAL_FG;
    static Color COLOR_WARN_BG = LIGHT_WARN_BG;
    static Color COLOR_WARN_FG = LIGHT_WARN_FG;
    static Color COLOR_INFO_BG = LIGHT_INFO_BG;
    static Color COLOR_INFO_FG = LIGHT_INFO_FG;

    static final Color SIDEBAR_BG = new Color(15, 23, 42);
    static final Color SIDEBAR_HOVER = new Color(30, 41, 59);
    static final Color SIDEBAR_ACTIVE = new Color(30, 58, 138);
    static final Color SIDEBAR_ACCENT = new Color(59, 130, 246);
    static final Color SIDEBAR_TEXT = new Color(203, 213, 225);

    static Color APP_BG = LIGHT_APP_BG;
    static Color CARD_BG = LIGHT_CARD_BG;
    static Color CARD_BORDER = LIGHT_CARD_BORDER;
    static Color TEXT_PRIMARY = LIGHT_TEXT_PRIMARY;
    static Color TEXT_SECONDARY = LIGHT_TEXT_SECONDARY;

    static final Color PRIMARY = new Color(37, 99, 235);
    static final Color SUCCESS = new Color(22, 163, 74);
    static final Color WARNING = new Color(217, 119, 6);
    static final Color DANGER = new Color(220, 38, 38);

    static Color ZEBRA_ROW = LIGHT_ZEBRA_ROW;
    private static Color TABLE_SELECT_BG = LIGHT_TABLE_SELECT_BG;
    private static Color TABLE_HEADER_BG = LIGHT_TABLE_HEADER_BG;
    private static Color TABLE_HEADER_FG = LIGHT_TABLE_HEADER_FG;

    private UiTheme() {
    }

    static boolean isDarkMode() {
        return darkMode;
    }

    static void applyDarkMode(boolean dark, java.awt.Window window) {
        Color oldAppBg = APP_BG;
        Color oldCardBg = CARD_BG;
        Color oldTextPrimary = TEXT_PRIMARY;
        Color oldTextSecondary = TEXT_SECONDARY;
        Color oldZebra = ZEBRA_ROW;

        darkMode = dark;
        if (dark) {
            COLOR_ALLOW_BG = DARK_ALLOW_BG;
            COLOR_ALLOW_FG = DARK_ALLOW_FG;
            COLOR_DENY_BG = DARK_DENY_BG;
            COLOR_DENY_FG = DARK_DENY_FG;
            COLOR_NEUTRAL_BG = DARK_NEUTRAL_BG;
            COLOR_NEUTRAL_FG = DARK_NEUTRAL_FG;
            COLOR_WARN_BG = DARK_WARN_BG;
            COLOR_WARN_FG = DARK_WARN_FG;
            COLOR_INFO_BG = DARK_INFO_BG;
            COLOR_INFO_FG = DARK_INFO_FG;

            APP_BG = DARK_APP_BG;
            CARD_BG = DARK_CARD_BG;
            CARD_BORDER = DARK_CARD_BORDER;
            TEXT_PRIMARY = DARK_TEXT_PRIMARY;
            TEXT_SECONDARY = DARK_TEXT_SECONDARY;
            ZEBRA_ROW = DARK_ZEBRA_ROW;
            TABLE_SELECT_BG = DARK_TABLE_SELECT_BG;
            TABLE_HEADER_BG = DARK_TABLE_HEADER_BG;
            TABLE_HEADER_FG = DARK_TABLE_HEADER_FG;
        } else {
            COLOR_ALLOW_BG = LIGHT_ALLOW_BG;
            COLOR_ALLOW_FG = LIGHT_ALLOW_FG;
            COLOR_DENY_BG = LIGHT_DENY_BG;
            COLOR_DENY_FG = LIGHT_DENY_FG;
            COLOR_NEUTRAL_BG = LIGHT_NEUTRAL_BG;
            COLOR_NEUTRAL_FG = LIGHT_NEUTRAL_FG;
            COLOR_WARN_BG = LIGHT_WARN_BG;
            COLOR_WARN_FG = LIGHT_WARN_FG;
            COLOR_INFO_BG = LIGHT_INFO_BG;
            COLOR_INFO_FG = LIGHT_INFO_FG;

            APP_BG = LIGHT_APP_BG;
            CARD_BG = LIGHT_CARD_BG;
            CARD_BORDER = LIGHT_CARD_BORDER;
            TEXT_PRIMARY = LIGHT_TEXT_PRIMARY;
            TEXT_SECONDARY = LIGHT_TEXT_SECONDARY;
            ZEBRA_ROW = LIGHT_ZEBRA_ROW;
            TABLE_SELECT_BG = LIGHT_TABLE_SELECT_BG;
            TABLE_HEADER_BG = LIGHT_TABLE_HEADER_BG;
            TABLE_HEADER_FG = LIGHT_TABLE_HEADER_FG;
        }

        try {
            if (dark) {
                FlatDarkLaf.setup();
            } else {
                FlatLightLaf.setup();
            }
        } catch (Throwable ignored) {
        }
        installModernDefaults();
        if (window != null) {
            SwingUtilities.updateComponentTreeUI(window);
            refreshComponentTreeForTheme(window, oldAppBg, oldCardBg, oldTextPrimary, oldTextSecondary, oldZebra);
            window.invalidate();
            window.validate();
            window.repaint();
        }
    }

    private static void refreshComponentTreeForTheme(
            Component comp,
            Color oldAppBg,
            Color oldCardBg,
            Color oldTextPrimary,
            Color oldTextSecondary,
            Color oldZebra) {
        if (comp == null) {
            return;
        }
        if (comp instanceof JComponent jc && Boolean.TRUE.equals(jc.getClientProperty("uiKeepDarkSurface"))) {
            return;
        }
        Color bg = comp.getBackground();
        if (bg != null) {
            if (bg.equals(oldAppBg)) {
                comp.setBackground(APP_BG);
            } else if (bg.equals(oldCardBg) && !(comp instanceof JButton)) {
                comp.setBackground(CARD_BG);
            } else if (bg.equals(oldZebra)) {
                comp.setBackground(ZEBRA_ROW);
            }
        }
        Color fg = comp.getForeground();
        if (fg != null) {
            if (fg.equals(oldTextPrimary)) {
                comp.setForeground(TEXT_PRIMARY);
            } else if (fg.equals(oldTextSecondary)) {
                comp.setForeground(TEXT_SECONDARY);
            }
        }
        if (comp instanceof JButton btn) {
            Object variant = btn.getClientProperty("uiButtonVariant");
            if ("secondary".equals(variant)) {
                styleSecondaryButton(btn);
            } else if ("flip".equals(variant)) {
                applyFlipButtonStyle(btn);
            } else if ("iconTool".equals(variant)) {
                styleIconToolButton(btn);
            }
        } else if (comp instanceof JLabel lbl) {
            Object semantic = lbl.getClientProperty("bannerSemantic");
            if ("allow".equals(semantic)) {
                setBanner(lbl, true, lbl.getText());
            } else if ("deny".equals(semantic)) {
                setBanner(lbl, false, lbl.getText());
            } else if ("neutral".equals(semantic)) {
                setNeutralBanner(lbl, lbl.getText());
            }
        } else if (comp instanceof JTable table) {
            styleTable(table);
        } else if (comp instanceof JViewport vp) {
            if (Boolean.TRUE.equals(vp.getClientProperty("uiPageViewport"))) {
                vp.setBackground(APP_BG);
            } else {
                vp.setBackground(CARD_BG);
            }
        }
        if (comp instanceof Container container) {
            for (Component child : container.getComponents()) {
                refreshComponentTreeForTheme(child, oldAppBg, oldCardBg, oldTextPrimary, oldTextSecondary, oldZebra);
            }
        }
    }

    static void installModernDefaults() {
        UIManager.put("Button.arc", 10);
        UIManager.put("Component.arc", 10);
        UIManager.put("Component.focusWidth", 1);
        UIManager.put("Component.innerFocusWidth", 0);
        UIManager.put("TextComponent.arc", 10);
        UIManager.put("CheckBox.arc", 5);
        UIManager.put("TabbedPane.showTabSeparators", true);
        UIManager.put("TabbedPane.tabArc", 8);
        UIManager.put("TabbedPane.tabHeight", 36);
        UIManager.put("TabbedPane.tabSelectionArc", 8);
        UIManager.put("TabbedPane.selectedBackground", CARD_BG);
        UIManager.put("TabbedPane.selectedForeground", PRIMARY);
        UIManager.put("TabbedPane.underlineColor", PRIMARY);
        UIManager.put("TabbedPane.focusColor", darkMode ? new Color(30, 58, 138) : new Color(239, 246, 255));
        UIManager.put("SplitPane.dividerSize", 6);
        UIManager.put("Table.background", CARD_BG);
        UIManager.put("Table.foreground", TEXT_PRIMARY);
        UIManager.put("Table.showHorizontalLines", true);
        UIManager.put("Table.showVerticalLines", false);
        UIManager.put("Table.intercellSpacing", new Dimension(0, 1));
        UIManager.put("TableHeader.separatorColor", CARD_BORDER);
        UIManager.put("TableHeader.bottomSeparatorColor", CARD_BORDER);
        UIManager.put("ScrollBar.thumbArc", 999);
        UIManager.put("ScrollBar.width", 10);
        UIManager.put("Panel.background", APP_BG);

        Font baseFont = resolveCrispFont(13);
        UIManager.put("defaultFont", baseFont);
    }

    static Font resolveCrispFont(int size) {
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        String[] preferred = os.contains("win")
                ? new String[] { "Segoe UI", "Tahoma", "SansSerif" }
                : new String[] { "Noto Sans", "Inter", "DejaVu Sans", "SansSerif" };
        String[] available = GraphicsEnvironment.getLocalGraphicsEnvironment().getAvailableFontFamilyNames();
        for (String target : preferred) {
            for (String f : available) {
                if (target.equalsIgnoreCase(f)) {
                    return new Font(f, Font.PLAIN, size);
                }
            }
        }
        return new Font(Font.SANS_SERIF, Font.PLAIN, size);
    }

    static LocalDate parseDate(String text) {
        try {
            return LocalDate.parse(text.trim(), DATE_FMT);
        } catch (DateTimeParseException ex) {
            throw new IllegalArgumentException("Định dạng ngày phải là yyyy-MM-dd (ví dụ 2026-11-22).");
        }
    }

    static LocalDateTime parseDateTime(String text) {
        String trimmed = text == null ? "" : text.trim();
        try {
            return LocalDateTime.parse(trimmed, DATE_TIME_FMT);
        } catch (DateTimeParseException ignored) {
            try {
                return LocalDateTime.parse(trimmed);
            } catch (DateTimeParseException ex) {
                throw new IllegalArgumentException(
                        "Định dạng ngày giờ phải là yyyy-MM-dd HH:mm:ss (ví dụ 2026-11-22 08:30:00).");
            }
        }
    }

    static DefaultTableModel readOnlyTableModel(String... columns) {
        return new DefaultTableModel(columns, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
    }

    static void stylePrimaryButton(JButton btn) {
        applyButtonStyle(btn,
                "background: #2563EB; foreground: #FFFFFF; hoverBackground: #1D4ED8; pressedBackground: #1E40AF; borderWidth: 0; font: bold; margin: 6,14,6,14",
                PRIMARY, Color.WHITE);
    }

    static void styleSuccessButton(JButton btn) {
        applyButtonStyle(btn,
                "background: #16A34A; foreground: #FFFFFF; hoverBackground: #15803D; pressedBackground: #166534; borderWidth: 0; font: bold; margin: 6,14,6,14",
                SUCCESS, Color.WHITE);
    }

    static void styleDangerButton(JButton btn) {
        applyButtonStyle(btn,
                "background: #DC2626; foreground: #FFFFFF; hoverBackground: #B91C1C; pressedBackground: #991B1B; borderWidth: 0; font: bold; margin: 6,14,6,14",
                DANGER, Color.WHITE);
    }

    static void styleWarningButton(JButton btn) {
        applyButtonStyle(btn,
                "background: #D97706; foreground: #FFFFFF; hoverBackground: #B45309; pressedBackground: #92400E; borderWidth: 0; font: bold; margin: 6,14,6,14",
                WARNING, Color.WHITE);
    }

    static void styleSecondaryButton(JButton btn) {
        btn.putClientProperty("uiButtonVariant", "secondary");
        if (darkMode) {
            applyButtonStyle(btn,
                    "background: #1E293B; foreground: #F1F5F9; borderColor: #475569; hoverBackground: #334155; pressedBackground: #475569; margin: 6,12,6,12",
                    CARD_BG, TEXT_PRIMARY);
        } else {
            applyButtonStyle(btn,
                    "background: #FFFFFF; foreground: #0F172A; borderColor: #CBD5E1; hoverBackground: #F1F5F9; pressedBackground: #E2E8F0; margin: 6,12,6,12",
                    CARD_BG, TEXT_PRIMARY);
        }
    }

    private static void applyFlipButtonStyle(JButton flipBtn) {
        flipBtn.putClientProperty("uiButtonVariant", "flip");
        if (darkMode) {
            flipBtn.putClientProperty("FlatLaf.style",
                    "background: #1E293B; foreground: #93C5FD; borderColor: #3B82F6; hoverBackground: #1E3A8A; margin: 5,12,5,12; font: bold -1");
        } else {
            flipBtn.putClientProperty("FlatLaf.style",
                    "background: #FFFFFF; foreground: #2563EB; borderColor: #BFDBFE; hoverBackground: #EFF6FF; margin: 5,12,5,12; font: bold -1");
        }
    }

    private static void applyButtonStyle(JButton btn, String flatStyle, Color bg, Color fg) {
        btn.putClientProperty("FlatLaf.style", flatStyle);
        btn.setBackground(bg);
        btn.setForeground(fg);
        btn.setFocusPainted(false);
        btn.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
    }

    static JPanel createCardPanel(LayoutManager layout) {
        JPanel card = new JPanel(layout) {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                int w = getWidth();
                int h = getHeight();
                if (w > 2 && h > 3) {
                    g2.setColor(darkMode ? new Color(0, 0, 0, 42) : new Color(15, 23, 42, 12));
                    g2.fillRoundRect(1, 2, w - 2, h - 2, 14, 14);
                }
                g2.setColor(CARD_BG);
                g2.fillRoundRect(0, 0, w - 1, h - 2, 14, 14);
                g2.setColor(CARD_BORDER);
                g2.drawRoundRect(0, 0, w - 1, h - 2, 14, 14);
                g2.dispose();
            }
        };
        card.setOpaque(false);
        card.setBorder(BorderFactory.createEmptyBorder(14, 16, 14, 16));
        return card;
    }

    static JComponent createDivider() {
        JComponent divider = new JComponent() {
            @Override
            protected void paintComponent(Graphics g) {
                g.setColor(CARD_BORDER);
                g.fillRect(0, 0, getWidth(), 1);
            }
        };
        divider.setOpaque(false);
        divider.setPreferredSize(new Dimension(1, 1));
        divider.setMinimumSize(new Dimension(1, 1));
        divider.setMaximumSize(new Dimension(Integer.MAX_VALUE, 1));
        return divider;
    }

    static JPanel createSectionHeader(String title, String subtitle) {
        JPanel header = new JPanel(new BorderLayout(0, 2));
        header.setOpaque(false);
        JLabel titleLbl = new JLabel(title);
        titleLbl.setFont(titleLbl.getFont().deriveFont(Font.BOLD, 15f));
        titleLbl.setForeground(TEXT_PRIMARY);
        header.add(titleLbl, BorderLayout.NORTH);
        if (subtitle != null && !subtitle.isBlank()) {
            JLabel subLbl = new JLabel(subtitle);
            subLbl.setFont(subLbl.getFont().deriveFont(Font.PLAIN, 12f));
            subLbl.setForeground(TEXT_SECONDARY);
            header.add(subLbl, BorderLayout.SOUTH);
        }
        header.setBorder(BorderFactory.createEmptyBorder(0, 0, 8, 0));
        return header;
    }

    static JPanel createTableSectionHeader(String title, String subtitle, JTable table) {
        JPanel header = new JPanel(new BorderLayout(10, 0));
        header.setOpaque(false);
        header.setBorder(BorderFactory.createEmptyBorder(0, 0, 8, 0));

        JPanel textPart = new JPanel(new BorderLayout(0, 2));
        textPart.setOpaque(false);
        JLabel titleLbl = new JLabel(title);
        titleLbl.setFont(titleLbl.getFont().deriveFont(Font.BOLD, 15f));
        titleLbl.setForeground(TEXT_PRIMARY);
        textPart.add(titleLbl, BorderLayout.NORTH);
        if (subtitle != null && !subtitle.isBlank()) {
            JLabel subLbl = new JLabel(subtitle);
            subLbl.setFont(subLbl.getFont().deriveFont(Font.PLAIN, 12f));
            subLbl.setForeground(TEXT_SECONDARY);
            textPart.add(subLbl, BorderLayout.SOUTH);
        }
        header.add(textPart, BorderLayout.CENTER);

        final int[] countRef = { table != null ? table.getModel().getRowCount() : 0 };
        JLabel countPill = new JLabel() {
            @Override
            public Color getForeground() {
                return countRef[0] > 0 ? COLOR_INFO_FG : TEXT_SECONDARY;
            }

            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(countRef[0] > 0 ? COLOR_INFO_BG : ZEBRA_ROW);
                g2.fillRoundRect(0, 0, getWidth(), getHeight(), 999, 999);
                g2.dispose();
                super.paintComponent(g);
            }
        };
        countPill.setOpaque(false);
        countPill.setFont(countPill.getFont().deriveFont(Font.BOLD, 11f));
        countPill.setBorder(BorderFactory.createEmptyBorder(3, 10, 3, 10));

        Runnable syncCount = () -> {
            int n = table != null ? table.getModel().getRowCount() : 0;
            countRef[0] = n;
            countPill.setText(n + " bản ghi");
            countPill.setForeground(n > 0 ? COLOR_INFO_FG : TEXT_SECONDARY);
            countPill.repaint();
        };
        syncCount.run();
        if (table != null) {
            table.getModel().addTableModelListener(e -> syncCount.run());
        }

        JPanel pillWrap = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 0));
        pillWrap.setOpaque(false);
        pillWrap.add(countPill);
        header.add(pillWrap, BorderLayout.EAST);
        return header;
    }

    static JPanel createCardPreviewHeader(String title, SmartCardVisualPanel cardVisual) {
        JLabel titleLbl = new JLabel(title);
        titleLbl.setFont(titleLbl.getFont().deriveFont(Font.BOLD, 15f));
        titleLbl.setForeground(TEXT_PRIMARY);
        return createCardPreviewHeader(titleLbl, cardVisual);
    }

    static JPanel createCardPreviewHeader(JLabel titleLabel, SmartCardVisualPanel cardVisual) {
        JPanel header = new JPanel(new BorderLayout(8, 0));
        header.setOpaque(false);
        header.setBorder(BorderFactory.createEmptyBorder(0, 0, 6, 0));
        header.add(titleLabel, BorderLayout.WEST);

        JButton flipBtn = new JButton("Xem mặt sau", createFlipIcon(PRIMARY));
        styleSecondaryButton(flipBtn);
        flipBtn.setIconTextGap(6);
        applyFlipButtonStyle(flipBtn);
        flipBtn.addActionListener(e -> cardVisual.toggleSide());
        cardVisual.setOnFlipChanged(() -> flipBtn.setText(
                cardVisual.isShowingBack() ? "Xem mặt trước" : "Xem mặt sau"));

        header.add(flipBtn, BorderLayout.EAST);
        return header;
    }

    static Icon createFlipIcon(Color color) {
        return new Icon() {
            @Override
            public int getIconWidth() {
                return 12;
            }

            @Override
            public int getIconHeight() {
                return 12;
            }

            @Override
            public void paintIcon(Component c, Graphics g, int x, int y) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(color);
                g2.setStroke(new BasicStroke(1.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g2.drawArc(x + 1, y + 1, 9, 9, 30, 265);
                g2.drawLine(x + 9, y + 1, x + 10, y + 4);
                g2.drawLine(x + 10, y + 4, x + 7, y + 4);
                g2.dispose();
            }
        };
    }

    static JPanel createKpiCard(String title, JLabel valueLabel, String subtitle, Color accentColor) {
        return buildKpiCard(title, valueLabel, subtitle, accentColor, false);
    }

    static JPanel createCompactKpiCard(String title, JLabel valueLabel, String subtitle, Color accentColor) {
        return buildKpiCard(title, valueLabel, subtitle, accentColor, true);
    }

    private static JPanel buildKpiCard(
            String title, JLabel valueLabel, String subtitle, Color accentColor, boolean compact) {
        final float[] hover = { 0f };
        final boolean[] hovering = { false };
        JPanel card = new JPanel(new BorderLayout(10, compact ? 2 : 4)) {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                int w = getWidth();
                int h = getHeight();
                float p = hover[0];

                if (p > 0.01f) {
                    g2.setColor(new Color(15, 23, 42, Math.round(18f * p)));
                    g2.fillRoundRect(1, 3, w - 2, h - 3, 14, 14);
                }

                g2.setColor(CARD_BG);
                g2.fillRoundRect(0, 0, w - 1, h - 1, 14, 14);

                Color borderColor = blendColor(CARD_BORDER,
                        new Color(accentColor.getRed(), accentColor.getGreen(), accentColor.getBlue()), p * 0.55f);
                g2.setColor(borderColor);
                g2.setStroke(new BasicStroke(1f + 0.4f * p));
                g2.drawRoundRect(0, 0, w - 1, h - 1, 14, 14);

                int barW = p > 0.4f ? 5 : 4;
                g2.setColor(accentColor);
                g2.fillRoundRect(0, compact ? 8 : 10, barW, Math.max(12, h - (compact ? 16 : 20)), 4, 4);
                g2.dispose();
            }
        };
        card.setOpaque(false);
        card.setBorder(compact
                ? BorderFactory.createEmptyBorder(8, 14, 8, 12)
                : BorderFactory.createEmptyBorder(12, 16, 12, 14));

        Timer hoverTimer = new Timer(16, null);
        hoverTimer.setRepeats(true);
        hoverTimer.addActionListener(e -> {
            if (!card.isShowing()) {
                hover[0] = hovering[0] ? 1f : 0f;
                hoverTimer.stop();
                return;
            }
            float target = hovering[0] ? 1f : 0f;
            float diff = target - hover[0];
            if (Math.abs(diff) <= 0.05f) {
                hover[0] = target;
                hoverTimer.stop();
            } else {
                hover[0] += diff * 0.25f;
            }
            card.repaint();
        });

        card.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseEntered(MouseEvent e) {
                hovering[0] = true;
                if (card.isShowing() && !hoverTimer.isRunning()) {
                    hoverTimer.start();
                }
            }

            @Override
            public void mouseExited(MouseEvent e) {
                hovering[0] = false;
                if (card.isShowing() && !hoverTimer.isRunning()) {
                    hoverTimer.start();
                }
            }
        });

        card.addHierarchyListener(e -> {
            if ((e.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) != 0 && !card.isShowing()) {
                hoverTimer.stop();
            }
        });

        JLabel titleLbl = new JLabel(title);
        titleLbl.setFont(titleLbl.getFont().deriveFont(Font.BOLD, compact ? 11f : 12f));
        titleLbl.setForeground(TEXT_SECONDARY);

        valueLabel.setFont(valueLabel.getFont().deriveFont(Font.BOLD, compact ? 20f : 24f));
        valueLabel.setForeground(TEXT_PRIMARY);
        valueLabel.setHorizontalAlignment(SwingConstants.LEFT);

        card.add(titleLbl, BorderLayout.NORTH);
        card.add(valueLabel, BorderLayout.CENTER);
        if (subtitle != null && !subtitle.isBlank()) {
            JLabel subLbl = new JLabel(subtitle);
            subLbl.setFont(subLbl.getFont().deriveFont(Font.PLAIN, compact ? 11f : 11.5f));
            subLbl.setForeground(TEXT_SECONDARY);
            card.add(subLbl, BorderLayout.SOUTH);
        }
        return card;
    }

    static Color blendColor(Color a, Color b, float t) {
        float k = Math.max(0f, Math.min(1f, t));
        return new Color(
                Math.round(a.getRed() + (b.getRed() - a.getRed()) * k),
                Math.round(a.getGreen() + (b.getGreen() - a.getGreen()) * k),
                Math.round(a.getBlue() + (b.getBlue() - a.getBlue()) * k));
    }

    static void styleTable(JTable table) {
        table.setRowHeight(34);
        table.setFillsViewportHeight(true);
        table.setBackground(CARD_BG);
        table.setForeground(TEXT_PRIMARY);
        table.setShowHorizontalLines(true);
        table.setShowVerticalLines(false);
        table.setGridColor(CARD_BORDER);
        table.setSelectionBackground(TABLE_SELECT_BG);
        table.setSelectionForeground(TEXT_PRIMARY);
        table.setIntercellSpacing(new Dimension(0, 1));
        if (table.getParent() instanceof JViewport vp) {
            vp.setBackground(CARD_BG);
        }

        JTableHeader header = table.getTableHeader();
        header.setPreferredSize(new Dimension(header.getPreferredSize().width, 36));
        header.setBackground(TABLE_HEADER_BG);
        header.setForeground(TABLE_HEADER_FG);
        header.setFont(header.getFont().deriveFont(Font.BOLD, 12.5f));
        header.setReorderingAllowed(false);

        if (!Boolean.TRUE.equals(table.getClientProperty("uiHoverInstalled"))) {
            table.putClientProperty("uiHoverInstalled", Boolean.TRUE);
            table.putClientProperty("uiHoverRow", -1);
            table.addMouseMotionListener(new MouseMotionAdapter() {
                @Override
                public void mouseMoved(MouseEvent e) {
                    int r = table.rowAtPoint(e.getPoint());
                    Object prev = table.getClientProperty("uiHoverRow");
                    int prevRow = prev instanceof Integer i ? i : -1;
                    if (r != prevRow) {
                        table.putClientProperty("uiHoverRow", r);
                        table.repaint();
                    }
                }
            });
            table.addMouseListener(new MouseAdapter() {
                @Override
                public void mouseExited(MouseEvent e) {
                    Object prev = table.getClientProperty("uiHoverRow");
                    if (prev instanceof Integer i && i != -1) {
                        table.putClientProperty("uiHoverRow", -1);
                        table.repaint();
                    }
                }
            });
        }

        DefaultTableCellRenderer badgeAndZebraRenderer = new DefaultTableCellRenderer() {
            private Color badgeBg;
            private Color badgeFg;

            @Override
            public Component getTableCellRendererComponent(
                    JTable tbl,
                    Object value,
                    boolean isSelected,
                    boolean hasFocus,
                    int row,
                    int column) {
                JLabel label = (JLabel) super.getTableCellRendererComponent(
                        tbl, value, isSelected, hasFocus, row, column);
                String text = value == null ? "" : value.toString().trim();
                badgeBg = null;
                badgeFg = null;

                BadgeTone tone = classifyBadge(text);
                if (tone == BadgeTone.ALLOW) {
                    badgeBg = COLOR_ALLOW_BG;
                    badgeFg = COLOR_ALLOW_FG;
                } else if (tone == BadgeTone.DENY) {
                    badgeBg = COLOR_DENY_BG;
                    badgeFg = COLOR_DENY_FG;
                } else if (tone == BadgeTone.WARN) {
                    badgeBg = COLOR_WARN_BG;
                    badgeFg = COLOR_WARN_FG;
                } else if (tone == BadgeTone.INFO) {
                    badgeBg = COLOR_INFO_BG;
                    badgeFg = COLOR_INFO_FG;
                }

                Object hr = tbl.getClientProperty("uiHoverRow");
                int hoverRow = hr instanceof Integer i ? i : -1;
                if (isSelected) {
                    label.setBackground(TABLE_SELECT_BG);
                } else {
                    Color baseBg = row % 2 == 0 ? CARD_BG : ZEBRA_ROW;
                    label.setBackground(hoverRow == row ? blendColor(baseBg, TABLE_SELECT_BG, 0.45f) : baseBg);
                }

                if (badgeBg != null) {
                    label.setForeground(badgeFg);
                    label.setFont(label.getFont().deriveFont(Font.BOLD, 11.5f));
                    label.setHorizontalAlignment(SwingConstants.CENTER);
                    label.setBorder(BorderFactory.createEmptyBorder(0, 6, 0, 6));
                } else {
                    label.setForeground(TEXT_PRIMARY);
                    label.setFont(label.getFont().deriveFont(Font.PLAIN));
                    label.setHorizontalAlignment(SwingConstants.LEFT);
                    label.setBorder(BorderFactory.createEmptyBorder(0, 10, 0, 10));
                }
                label.setOpaque(true);
                return label;
            }

            @Override
            protected void paintComponent(Graphics g) {
                if (badgeBg != null) {
                    Graphics2D g2 = (Graphics2D) g.create();
                    g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                    g2.setColor(getBackground());
                    g2.fillRect(0, 0, getWidth(), getHeight());
                    int padX = 4;
                    int padY = 5;
                    int pillW = Math.max(20, getWidth() - padX * 2);
                    int pillH = Math.max(16, getHeight() - padY * 2);
                    g2.setColor(badgeBg);
                    g2.fillRoundRect(padX, padY, pillW, pillH, 12, 12);
                    g2.dispose();
                    setOpaque(false);
                    super.paintComponent(g);
                    setOpaque(true);
                } else {
                    super.paintComponent(g);
                }
            }
        };
        table.setDefaultRenderer(Object.class, badgeAndZebraRenderer);
    }

    /** Assigns preferred pixel widths per column index so text-heavy columns never truncate needlessly. */
    static void applyColumnWidths(JTable table, int... widths) {
        if (table == null || widths == null) {
            return;
        }
        int count = Math.min(widths.length, table.getColumnModel().getColumnCount());
        for (int i = 0; i < count; i++) {
            if (widths[i] > 0) {
                table.getColumnModel().getColumn(i).setPreferredWidth(widths[i]);
            }
        }
    }

    private enum BadgeTone {
        NONE, ALLOW, DENY, WARN, INFO
    }

    private static BadgeTone classifyBadge(String text) {
        if (text.isEmpty() || text.length() > 48) {
            return BadgeTone.NONE;
        }
        String lower = text.toLowerCase(Locale.ROOT);
        if (lower.equals("active") || lower.equals("allow") || lower.equals("check_in")
                || lower.equals("ok") || lower.equals("success") || lower.equals("complete")
                || lower.equals("hợp lệ") || lower.equals("đang hoạt động")
                || lower.equals("đủ ca") || lower.equals("đã xác thực")
                || lower.equals("cho phép") || lower.equals("thành công")
                || lower.equals("đang làm việc")
                || lower.startsWith("đã xác thực") || lower.startsWith("đủ ca")
                || lower.startsWith("hợp lệ") || lower.startsWith("cho phép")
                || lower.startsWith("đang làm việc")
                || lower.contains("cấp tạm")) {
            return BadgeTone.ALLOW;
        }
        if (lower.equals("revoked") || lower.equals("deny") || lower.equals("fail")
                || lower.equals("đã thu hồi") || lower.equals("thất bại")
                || lower.equals("từ chối") || lower.equals("không hợp lệ")
                || lower.equals("ngừng hoạt động") || lower.equals("ngừng làm việc")
                || lower.equals("khóa pin")
                || lower.startsWith("khóa pin") || lower.startsWith("bị khóa")
                || lower.startsWith("từ chối") || lower.startsWith("không hợp lệ")
                || lower.contains("thu hồi")
                || lower.contains("cấm tạm")) {
            return BadgeTone.DENY;
        }
        if (lower.equals("locked") || lower.equals("check_out")
                || lower.equals("thiếu cặp") || lower.equals("tạm khóa")
                || lower.equals("chưa xác thực") || lower.equals("cảnh báo")
                || lower.equals("chưa kiểm tra")
                || lower.startsWith("thiếu ") || lower.startsWith("chưa xác thực")
                || lower.startsWith("tạm khóa") || lower.contains("missing_")
                || lower.contains("orphan")) {
            return BadgeTone.WARN;
        }
        if (lower.equals("admin") || lower.equals("user")
                || lower.startsWith("area-") || lower.startsWith("zone-")) {
            return BadgeTone.INFO;
        }
        return BadgeTone.NONE;
    }

    static void setBanner(JLabel banner, boolean ok, String text) {
        if (!(banner.getUI() instanceof RoundedBannerUI)) {
            banner.setUI(new RoundedBannerUI());
        }
        banner.setOpaque(false);
        banner.setText(text);
        if (ok) {
            banner.putClientProperty("bannerSemantic", "allow");
            banner.putClientProperty("bannerBg", COLOR_ALLOW_BG);
            banner.putClientProperty("bannerBorder", darkMode ? new Color(34, 197, 94) : new Color(134, 239, 172));
            banner.putClientProperty("bannerAccent", SUCCESS);
            banner.setForeground(COLOR_ALLOW_FG);
            banner.setIcon(new BannerStatusIcon(BannerStatusIcon.Kind.OK, SUCCESS));
        } else {
            banner.putClientProperty("bannerSemantic", "deny");
            banner.putClientProperty("bannerBg", COLOR_DENY_BG);
            banner.putClientProperty("bannerBorder", darkMode ? new Color(239, 68, 68) : new Color(252, 165, 165));
            banner.putClientProperty("bannerAccent", DANGER);
            banner.setForeground(COLOR_DENY_FG);
            banner.setIcon(new BannerStatusIcon(BannerStatusIcon.Kind.FAIL, DANGER));
        }
        banner.setIconTextGap(10);
        banner.setBorder(BorderFactory.createEmptyBorder(9, 14, 9, 14));
        banner.repaint();
    }

    static void setNeutralBanner(JLabel banner, String text) {
        if (!(banner.getUI() instanceof RoundedBannerUI)) {
            banner.setUI(new RoundedBannerUI());
        }
        banner.setOpaque(false);
        banner.setText(text);
        banner.putClientProperty("bannerSemantic", "neutral");
        banner.putClientProperty("bannerBg", COLOR_NEUTRAL_BG);
        banner.putClientProperty("bannerBorder", CARD_BORDER);
        banner.putClientProperty("bannerAccent", PRIMARY);
        banner.setForeground(COLOR_NEUTRAL_FG);
        banner.setIcon(new BannerStatusIcon(BannerStatusIcon.Kind.INFO, PRIMARY));
        banner.setIconTextGap(10);
        banner.setBorder(BorderFactory.createEmptyBorder(9, 14, 9, 14));
        banner.repaint();
    }

    private static final class RoundedBannerUI extends BasicLabelUI {
        @Override
        public void paint(Graphics g, JComponent c) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int w = c.getWidth();
            int h = c.getHeight();
            Color bg = (Color) c.getClientProperty("bannerBg");
            Color border = (Color) c.getClientProperty("bannerBorder");
            Color accent = (Color) c.getClientProperty("bannerAccent");
            if (bg == null) bg = COLOR_NEUTRAL_BG;
            if (border == null) border = CARD_BORDER;
            if (accent == null) accent = PRIMARY;

            g2.setColor(bg);
            g2.fillRoundRect(0, 0, w - 1, h - 1, 12, 12);

            g2.setColor(accent);
            g2.fillRoundRect(0, 4, 4, Math.max(8, h - 8), 4, 4);

            g2.setColor(border);
            g2.drawRoundRect(0, 0, w - 1, h - 1, 12, 12);
            g2.dispose();
            super.paint(g, c);
        }
    }

    private static final class BannerStatusIcon implements Icon {
        enum Kind { OK, FAIL, INFO }

        private final Kind kind;
        private final Color color;

        BannerStatusIcon(Kind kind, Color color) {
            this.kind = kind;
            this.color = color;
        }

        @Override
        public int getIconWidth() {
            return 16;
        }

        @Override
        public int getIconHeight() {
            return 16;
        }

        @Override
        public void paintIcon(Component c, Graphics g, int x, int y) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(color);
            g2.fillOval(x, y, 16, 16);
            g2.setColor(Color.WHITE);
            g2.setStroke(new BasicStroke(1.8f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            if (kind == Kind.OK) {
                g2.drawLine(x + 4, y + 8, x + 7, y + 11);
                g2.drawLine(x + 7, y + 11, x + 12, y + 5);
            } else if (kind == Kind.FAIL) {
                g2.drawLine(x + 5, y + 5, x + 11, y + 11);
                g2.drawLine(x + 11, y + 5, x + 5, y + 11);
            } else {
                g2.fillOval(x + 7, y + 4, 2, 2);
                g2.drawLine(x + 8, y + 8, x + 8, y + 12);
            }
            g2.dispose();
        }
    }

    static Insets defaultPadding() {
        return new Insets(14, 16, 14, 16);
    }

    static FlowLayout createWrapLayout(int align, int hgap, int vgap) {
        return new WrapLayout(align, hgap, vgap);
    }

    static <T extends JComponent> T styleField(T comp, int width) {
        Dimension pref = comp.getPreferredSize();
        int targetW = width > 0 ? width : Math.max(120, pref.width);
        comp.setPreferredSize(new Dimension(targetW, 34));
        return comp;
    }

    /**
     * FlowLayout subclass that computes multi-row preferred height so wrapped toolbars never clip vertically.
     */
    private static final class WrapLayout extends FlowLayout {

        WrapLayout(int align, int hgap, int vgap) {
            super(align, hgap, vgap);
        }

        @Override
        public void layoutContainer(Container target) {
            int oldH = target.getHeight();
            super.layoutContainer(target);
            if (target.getWidth() > 0) {
                Dimension pref = preferredLayoutSize(target);
                if (Math.abs(pref.height - oldH) > 2) {
                    SwingUtilities.invokeLater(() -> {
                        target.invalidate();
                        Container p = target.getParent();
                        while (p != null) {
                            p.invalidate();
                            if (p instanceof javax.swing.JFrame || p.getParent() == null) {
                                p.validate();
                                break;
                            }
                            p = p.getParent();
                        }
                    });
                }
            }
        }

        @Override
        public Dimension preferredLayoutSize(Container target) {
            return layoutSize(target, true);
        }

        @Override
        public Dimension minimumLayoutSize(Container target) {
            Dimension minimum = layoutSize(target, false);
            minimum.width -= (getHgap() + 1);
            return minimum;
        }

        private Dimension layoutSize(Container target, boolean preferred) {
            synchronized (target.getTreeLock()) {
                int targetWidth = target.getSize().width;
                Container container = target;
                while (container.getSize().width == 0 && container.getParent() != null) {
                    container = container.getParent();
                }
                if (targetWidth == 0) {
                    targetWidth = container.getSize().width;
                }
                if (targetWidth <= 0) {
                    return preferred ? super.preferredLayoutSize(target) : super.minimumLayoutSize(target);
                }

                int hgap = getHgap();
                int vgap = getVgap();
                Insets insets = target.getInsets();
                int horizontalInsetsAndGap = insets.left + insets.right + (hgap * 2);
                int maxWidth = targetWidth - horizontalInsetsAndGap;

                Dimension dim = new Dimension(0, 0);
                int rowWidth = 0;
                int rowHeight = 0;

                int nmembers = target.getComponentCount();
                for (int i = 0; i < nmembers; i++) {
                    Component m = target.getComponent(i);
                    if (m.isVisible()) {
                        Dimension d = preferred ? m.getPreferredSize() : m.getMinimumSize();
                        if (rowWidth + d.width > maxWidth && rowWidth > 0) {
                            addRow(dim, rowWidth, rowHeight);
                            rowWidth = 0;
                            rowHeight = 0;
                        }
                        if (rowWidth != 0) {
                            rowWidth += hgap;
                        }
                        rowWidth += d.width;
                        rowHeight = Math.max(rowHeight, d.height);
                    }
                }
                addRow(dim, rowWidth, rowHeight);

                dim.width += horizontalInsetsAndGap;
                dim.height += insets.top + insets.bottom + vgap * 2;

                Container scrollPane = SwingUtilities.getAncestorOfClass(JScrollPane.class, target);
                if (scrollPane != null && target.isValid()) {
                    dim.width -= (hgap + 1);
                }
                return dim;
            }
        }

        private void addRow(Dimension dim, int rowWidth, int rowHeight) {
            dim.width = Math.max(dim.width, rowWidth);
            if (dim.height > 0) {
                dim.height += getVgap();
            }
            dim.height += rowHeight;
        }
    }

    private static final Pattern LEADING_NUMBER = Pattern.compile(
            "^\\s*(-?\\d+(?:[.,]\\d+)?)\\s*(?:giờ|phút|ngày|lượt|ca|%|/.*)?\\s*$",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    private static final Pattern ISO_DATE_PREFIX = Pattern.compile("^\\d{4}-\\d{2}-\\d{2}.*$");
    private static final Collator VI_COLLATOR = createVietnameseCollator();

    private static Collator createVietnameseCollator() {
        Collator c = Collator.getInstance(Locale.forLanguageTag("vi-VN"));
        c.setStrength(Collator.SECONDARY);
        return c;
    }

    static final Comparator<Object> SMART_COMPARATOR = (o1, o2) -> {
        if (o1 == o2) {
            return 0;
        }
        String s1 = o1 == null ? "" : o1.toString().trim();
        String s2 = o2 == null ? "" : o2.toString().trim();
        boolean e1 = s1.isEmpty() || "-".equals(s1);
        boolean e2 = s2.isEmpty() || "-".equals(s2);
        if (e1 && e2) {
            return 0;
        }
        if (e1) {
            return 1;
        }
        if (e2) {
            return -1;
        }
        if (o1 instanceof Number n1 && o2 instanceof Number n2) {
            return Double.compare(n1.doubleValue(), n2.doubleValue());
        }
        if (o1 instanceof Boolean b1 && o2 instanceof Boolean b2) {
            return Boolean.compare(b1, b2);
        }
        Matcher m1 = LEADING_NUMBER.matcher(s1);
        Matcher m2 = LEADING_NUMBER.matcher(s2);
        if (m1.matches() && m2.matches()) {
            try {
                double d1 = Double.parseDouble(m1.group(1).replace(',', '.'));
                double d2 = Double.parseDouble(m2.group(1).replace(',', '.'));
                int cmp = Double.compare(d1, d2);
                if (cmp != 0) {
                    return cmp;
                }
            } catch (NumberFormatException ignored) {
                // fall through to string comparison
            }
        }
        if (ISO_DATE_PREFIX.matcher(s1).matches() && ISO_DATE_PREFIX.matcher(s2).matches()) {
            return s1.compareTo(s2);
        }
        return VI_COLLATOR.compare(s1, s2);
    };

    /**
     * Enables column-header sorting on a JTable with smart numeric/date/Vietnamese comparators,
     * excluding descriptive columns (notes/reasons/details) and applying a default sort order.
     */
    static void enableTableSorting(
            JTable table,
            int defaultSortColumn,
            SortOrder defaultOrder,
            String... nonSortableHeaders) {
        TableModel model = table.getModel();
        TableRowSorter<TableModel> sorter = new TableRowSorter<>(model);
        for (int col = 0; col < model.getColumnCount(); col++) {
            String header = model.getColumnName(col);
            boolean excluded = false;
            if (nonSortableHeaders != null) {
                for (String ex : nonSortableHeaders) {
                    if (ex != null && ex.equalsIgnoreCase(header)) {
                        excluded = true;
                        break;
                    }
                }
            }
            if (excluded) {
                sorter.setSortable(col, false);
            } else {
                sorter.setComparator(col, SMART_COMPARATOR);
            }
        }
        if (defaultSortColumn >= 0 && defaultSortColumn < model.getColumnCount() && defaultOrder != null) {
            sorter.setSortKeys(List.of(new RowSorter.SortKey(defaultSortColumn, defaultOrder)));
        }
        table.setRowSorter(sorter);
    }

    /**
     * Configures a table scroll pane so at least {@code visibleRows} rows are comfortably visible
     * while keeping internal vertical scrolling intact and painting an adaptive empty state when empty.
     */
    static JScrollPane createTableScrollPane(JTable table, int visibleRows) {
        return createTableScrollPane(table, visibleRows, "Chưa có dữ liệu hiển thị");
    }

    static JScrollPane createTableScrollPane(JTable table, int visibleRows, String emptyMessage) {
        int rowHeight = Math.max(24, table.getRowHeight());
        int headerHeight = 38;
        int viewportH = visibleRows * rowHeight;
        table.setPreferredScrollableViewportSize(new Dimension(
                Math.max(400, table.getPreferredScrollableViewportSize().width),
                viewportH));
        JScrollPane sp = new JScrollPane();
        EmptyStateViewport vp = new EmptyStateViewport(table, emptyMessage);
        vp.setBackground(CARD_BG);
        sp.setViewport(vp);
        sp.setViewportView(table);
        sp.setBorder(BorderFactory.createLineBorder(CARD_BORDER));
        sp.getVerticalScrollBar().setUnitIncrement(16);
        int paneH = viewportH + headerHeight;
        sp.setPreferredSize(new Dimension(sp.getPreferredSize().width, paneH));
        sp.setMinimumSize(new Dimension(200, Math.min(paneH, 6 * rowHeight + headerHeight)));
        return sp;
    }

    private static final class EmptyStateViewport extends JViewport {
        private final JTable table;
        private final String message;

        EmptyStateViewport(JTable table, String message) {
            this.table = table;
            this.message = (message == null || message.isBlank()) ? "Chưa có dữ liệu hiển thị" : message;
        }

        @Override
        protected void paintChildren(Graphics g) {
            super.paintChildren(g);
            if (table != null && table.getRowCount() == 0 && getWidth() > 140 && getHeight() > 90) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

                int cx = getWidth() / 2;
                int cy = getHeight() / 2 - 12;

                g2.setColor(ZEBRA_ROW);
                g2.fillOval(cx - 18, cy - 22, 36, 36);
                g2.setColor(CARD_BORDER);
                g2.drawOval(cx - 18, cy - 22, 36, 36);

                g2.setColor(TEXT_SECONDARY);
                g2.setStroke(new BasicStroke(1.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g2.drawRoundRect(cx - 8, cy - 12, 16, 16, 3, 3);
                g2.drawLine(cx - 5, cy - 6, cx + 5, cy - 6);
                g2.drawLine(cx - 5, cy - 2, cx + 3, cy - 2);

                Font base = table.getFont() != null ? table.getFont() : resolveCrispFont(12);
                g2.setFont(base.deriveFont(Font.BOLD, 12.5f));
                g2.setColor(TEXT_PRIMARY);
                FontMetrics fmTitle = g2.getFontMetrics();
                g2.drawString(message, cx - fmTitle.stringWidth(message) / 2, cy + 32);

                String hint = "Dữ liệu sẽ xuất hiện tự động khi có bản ghi";
                g2.setFont(base.deriveFont(Font.PLAIN, 11f));
                g2.setColor(TEXT_SECONDARY);
                FontMetrics fmHint = g2.getFontMetrics();
                g2.drawString(hint, cx - fmHint.stringWidth(hint) / 2, cy + 50);
                g2.dispose();
            }
        }
    }

    /**
     * Wraps a vertical page container inside a borderless vertical-only scroll pane
     * whose viewport width is tracked automatically and short pages expand smoothly to fill tall viewports.
     */
    static JScrollPane wrapScrollablePage(JComponent content) {
        JPanel wrapper = new ScrollableWidthPanel(new BorderLayout());
        wrapper.setBackground(APP_BG);
        wrapper.add(content, BorderLayout.CENTER);
        JScrollPane scroll = new JScrollPane(
                wrapper,
                ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED,
                ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        scroll.getViewport().setBackground(APP_BG);
        scroll.getViewport().putClientProperty("uiPageViewport", Boolean.TRUE);
        scroll.getVerticalScrollBar().setUnitIncrement(18);
        return scroll;
    }

    static void styleIconToolButton(JButton btn) {
        btn.putClientProperty("uiButtonVariant", "iconTool");
        if (darkMode) {
            applyButtonStyle(btn,
                    "background: #1E293B; foreground: #E2E8F0; borderColor: #475569; hoverBackground: #334155; pressedBackground: #475569",
                    CARD_BG, TEXT_PRIMARY);
        } else {
            applyButtonStyle(btn,
                    "background: #F8FAFC; foreground: #475569; borderColor: #CBD5E1; hoverBackground: #E2E8F0; pressedBackground: #CBD5E1",
                    new Color(248, 250, 252), TEXT_SECONDARY);
        }
    }

    private static final class ScrollableWidthPanel extends JPanel implements Scrollable {
        ScrollableWidthPanel(LayoutManager layout) {
            super(layout);
        }

        @Override
        public Dimension getPreferredScrollableViewportSize() {
            return getPreferredSize();
        }

        @Override
        public int getScrollableUnitIncrement(java.awt.Rectangle visibleRect, int orientation, int direction) {
            return 18;
        }

        @Override
        public int getScrollableBlockIncrement(java.awt.Rectangle visibleRect, int orientation, int direction) {
            return Math.max(60, visibleRect.height - 40);
        }

        @Override
        public boolean getScrollableTracksViewportWidth() {
            return true;
        }

        @Override
        public boolean getScrollableTracksViewportHeight() {
            return getParent() instanceof JViewport vp && vp.getHeight() > getPreferredSize().height;
        }
    }

    static Icon createCalendarIcon(Color color) {
        return new Icon() {
            @Override
            public int getIconWidth() {
                return 14;
            }

            @Override
            public int getIconHeight() {
                return 14;
            }

            @Override
            public void paintIcon(Component c, Graphics g, int x, int y) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(color);
                g2.setStroke(new BasicStroke(1.3f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g2.drawRoundRect(x + 1, y + 3, 11, 10, 2, 2);
                g2.drawLine(x + 1, y + 6, x + 12, y + 6);
                g2.drawLine(x + 4, y + 1, x + 4, y + 4);
                g2.drawLine(x + 9, y + 1, x + 9, y + 4);
                g2.fillRect(x + 4, y + 8, 2, 2);
                g2.fillRect(x + 8, y + 8, 2, 2);
                g2.dispose();
            }
        };
    }

    static Icon createChevronDownIcon(Color color) {
        return new Icon() {
            @Override
            public int getIconWidth() {
                return 10;
            }

            @Override
            public int getIconHeight() {
                return 10;
            }

            @Override
            public void paintIcon(Component c, Graphics g, int x, int y) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(color);
                g2.setStroke(new BasicStroke(1.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g2.drawLine(x + 1, y + 3, x + 5, y + 7);
                g2.drawLine(x + 5, y + 7, x + 9, y + 3);
                g2.dispose();
            }
        };
    }
}
