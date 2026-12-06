package com.nhom11.smartcard.host.ui;

import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridLayout;
import java.awt.RenderingHints;
import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JPanel;

/**
 * Visualizes applet EEPROM storage partitions: AES-128 profile, AES-CTR photo slot, attendance ring, and RSA-1024 CRT keys.
 */
final class ChipEepromMapPanel extends JPanel {

    private static final int PROFILE_CAPACITY = 64;
    private static final int PHOTO_CAPACITY = 16384;
    private static final int ATTENDANCE_CAPACITY = 16;

    private static final Color COL_PROFILE = new Color(37, 99, 235);
    private static final Color COL_PHOTO = new Color(13, 148, 136);
    private static final Color COL_ATTENDANCE = new Color(217, 119, 6);
    private static final Color COL_RSA = new Color(124, 58, 237);

    private boolean connected = false;
    private int profileBytes = 0;
    private int photoBytes = 0;
    private int punchCount = 0;
    private boolean rsaInitialized = false;

    private final JLabel headerHintLabel;
    private final JLabel profileTileVal;
    private final JLabel photoTileVal;
    private final JLabel attendanceTileVal;
    private final JLabel rsaTileVal;
    private final JPanel barCanvas;

    ChipEepromMapPanel() {
        super(new BorderLayout(0, 8));
        setOpaque(false);
        setBorder(BorderFactory.createEmptyBorder(8, 2, 2, 2));

        JPanel topRow = new JPanel(new BorderLayout(8, 0));
        topRow.setOpaque(false);
        JLabel titleLbl = new JLabel("Bản đồ bộ nhớ EEPROM trên Chip");
        titleLbl.setFont(UiTheme.resolveCrispFont(12).deriveFont(Font.BOLD, 12.5f));
        titleLbl.setForeground(UiTheme.TEXT_PRIMARY);
        headerHintLabel = new JLabel("Chưa đọc từ thẻ");
        headerHintLabel.setFont(UiTheme.resolveCrispFont(11).deriveFont(Font.PLAIN, 11.5f));
        headerHintLabel.setForeground(UiTheme.TEXT_SECONDARY);
        topRow.add(titleLbl, BorderLayout.WEST);
        topRow.add(headerHintLabel, BorderLayout.EAST);

        barCanvas = new JPanel() {
            @Override
            protected void paintComponent(Graphics g) {
                super.paintComponent(g);
                paintMemoryBar((Graphics2D) g);
            }
        };
        barCanvas.setOpaque(false);
        barCanvas.setPreferredSize(new Dimension(480, 22));

        JPanel tiles = new JPanel(new GridLayout(1, 4, 8, 0));
        tiles.setOpaque(false);

        profileTileVal = new JLabel("--");
        photoTileVal = new JLabel("--");
        attendanceTileVal = new JLabel("--");
        rsaTileVal = new JLabel("--");

        tiles.add(createPartitionTile("Hồ sơ AES-128", COL_PROFILE, profileTileVal));
        tiles.add(createPartitionTile("Ảnh AES-CTR", COL_PHOTO, photoTileVal));
        tiles.add(createPartitionTile("Chấm công", COL_ATTENDANCE, attendanceTileVal));
        tiles.add(createPartitionTile("RSA-1024 CRT", COL_RSA, rsaTileVal));

        add(topRow, BorderLayout.NORTH);
        add(barCanvas, BorderLayout.CENTER);
        add(tiles, BorderLayout.SOUTH);
    }

    void updateUsage(
            boolean connected,
            int profileBytes,
            int photoBytes,
            int punchCount,
            boolean rsaInitialized,
            String statusLine) {
        this.connected = connected;
        this.profileBytes = Math.max(0, profileBytes);
        this.photoBytes = Math.max(0, photoBytes);
        this.punchCount = Math.max(0, punchCount);
        this.rsaInitialized = rsaInitialized;

        if (!connected) {
            clearUsage();
            return;
        }

        headerHintLabel.setForeground(UiTheme.TEXT_SECONDARY);
        headerHintLabel.setText(statusLine == null || statusLine.isBlank()
                ? "Dữ liệu EEPROM đang được mã hóa trên chip"
                : statusLine);

        profileTileVal.setText(this.profileBytes > 0
                ? this.profileBytes + " / " + PROFILE_CAPACITY + " B"
                : "Chưa nạp");
        photoTileVal.setText(this.photoBytes > 0
                ? String.format("%.1f / 16 KiB", this.photoBytes / 1024.0)
                : "0 / 16 KiB");
        attendanceTileVal.setText(this.punchCount + " / " + ATTENDANCE_CAPACITY + " bản ghi");
        rsaTileVal.setText(this.rsaInitialized ? "Đã nạp khóa" : "Chưa sinh khóa");

        repaint();
    }

    void clearUsage() {
        this.connected = false;
        this.profileBytes = 0;
        this.photoBytes = 0;
        this.punchCount = 0;
        this.rsaInitialized = false;
        headerHintLabel.setForeground(UiTheme.TEXT_SECONDARY);
        headerHintLabel.setText("Chưa kết nối thẻ hoặc chưa đọc chip");
        profileTileVal.setText("--");
        photoTileVal.setText("--");
        attendanceTileVal.setText("--");
        rsaTileVal.setText("--");
        repaint();
    }

    private JPanel createPartitionTile(String title, Color dotColor, JLabel valueLabel) {
        JPanel tile = new JPanel(new BorderLayout(0, 2)) {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(UiTheme.ZEBRA_ROW);
                g2.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 10, 10);
                g2.setColor(UiTheme.CARD_BORDER);
                g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 10, 10);
                g2.setColor(dotColor);
                g2.fillOval(10, 10, 8, 8);
                g2.dispose();
            }
        };
        tile.setOpaque(false);
        tile.setBorder(BorderFactory.createEmptyBorder(7, 24, 7, 10));

        JLabel titleLbl = new JLabel(title);
        titleLbl.setFont(UiTheme.resolveCrispFont(11).deriveFont(Font.BOLD, 11f));
        titleLbl.setForeground(UiTheme.TEXT_SECONDARY);

        valueLabel.setFont(UiTheme.resolveCrispFont(12).deriveFont(Font.BOLD, 12f));
        valueLabel.setForeground(UiTheme.TEXT_PRIMARY);

        tile.add(titleLbl, BorderLayout.NORTH);
        tile.add(valueLabel, BorderLayout.CENTER);
        return tile;
    }

    private void paintMemoryBar(Graphics2D g2Raw) {
        Graphics2D g2 = (Graphics2D) g2Raw.create();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

        int w = barCanvas.getWidth();
        int h = barCanvas.getHeight();
        int barY = 3;
        int barH = Math.max(12, h - 6);

        g2.setColor(UiTheme.ZEBRA_ROW);
        g2.fillRoundRect(0, barY, w - 1, barH, 8, 8);

        if (connected) {
            int gap = 4;
            int usableW = Math.max(40, w - gap * 3 - 4);
            int[] slotWidths = {
                    Math.round(usableW * 0.18f),
                    Math.round(usableW * 0.44f),
                    Math.round(usableW * 0.20f),
                    usableW - Math.round(usableW * 0.18f) - Math.round(usableW * 0.44f) - Math.round(usableW * 0.20f)
            };
            float[] fills = {
                    Math.min(1f, profileBytes / (float) PROFILE_CAPACITY),
                    Math.min(1f, photoBytes / (float) PHOTO_CAPACITY),
                    Math.min(1f, punchCount / (float) ATTENDANCE_CAPACITY),
                    rsaInitialized ? 1f : 0f
            };
            Color[] colors = { COL_PROFILE, COL_PHOTO, COL_ATTENDANCE, COL_RSA };

            int cursorX = 2;
            for (int i = 0; i < 4; i++) {
                int sw = Math.max(8, slotWidths[i]);
                g2.setColor(new Color(colors[i].getRed(), colors[i].getGreen(), colors[i].getBlue(), 45));
                g2.fillRoundRect(cursorX, barY + 1, sw, barH - 2, 6, 6);
                int fw = Math.round(sw * fills[i]);
                if (fw > 0) {
                    g2.setColor(colors[i]);
                    g2.fillRoundRect(cursorX, barY + 1, Math.max(6, fw), barH - 2, 6, 6);
                }
                cursorX += sw + gap;
            }
        }

        g2.setColor(UiTheme.CARD_BORDER);
        g2.setStroke(new BasicStroke(1f));
        g2.drawRoundRect(0, barY, w - 1, barH, 8, 8);
        g2.dispose();
    }
}
