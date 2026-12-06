package com.nhom11.smartcard.host.ui;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.event.HierarchyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.function.Consumer;
import javax.swing.JPanel;
import javax.swing.Timer;

/**
 * Responsive interactive architectural floor plan with central corridor, animated RFID doors,
 * vector room icons, and zero-clipping layouts for compact and expanded window sizes.
 */
final class FloorPlanPanel extends JPanel {

    private enum IconKind {
        LOBBY,
        ACCOUNTING,
        SERVER,
        ARCHIVE
    }

    private static final class RoomDef {
        final String areaId;
        final String shortTag;
        final String title;
        final String securityLevel;
        final Color accent;
        final IconKind iconKind;

        RoomDef(String areaId, String shortTag, String title, String securityLevel, Color accent, IconKind iconKind) {
            this.areaId = areaId;
            this.shortTag = shortTag;
            this.title = title;
            this.securityLevel = securityLevel;
            this.accent = accent;
            this.iconKind = iconKind;
        }
    }

    private static final RoomDef[] ROOMS = {
            new RoomDef("AREA-LOBBY", "LOBBY", "Sảnh chính", "Mọi nhân viên", new Color(37, 99, 235), IconKind.LOBBY),
            new RoomDef("AREA-ACCT", "ACCT", "Phòng Kế toán", "Kế toán · Hạn mức", new Color(13, 148, 136), IconKind.ACCOUNTING),
            new RoomDef("AREA-SERVER", "SERVER", "Phòng Máy chủ", "IT / Quản trị viên", new Color(124, 58, 237), IconKind.SERVER),
            new RoomDef("AREA-ARCHIVE", "ARCHIVE", "Kho Lưu trữ", "Giới hạn · Hạn thẻ", new Color(217, 119, 6), IconKind.ARCHIVE)
    };

    private final Rectangle[] roomBounds = {
            new Rectangle(), new Rectangle(), new Rectangle(), new Rectangle()
    };

    private String selectedAreaId = "AREA-LOBBY";
    private String hoveredAreaId = null;
    private String flashAreaId = null;
    private boolean flashAllow = true;
    private float flashStrength = 0f;
    private Timer flashTimer;
    private Consumer<String> onAreaSelected;

    FloorPlanPanel() {
        setOpaque(false);
        setPreferredSize(new Dimension(440, 175));
        setMinimumSize(new Dimension(360, 128));
        setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));

        MouseAdapter mouseHandler = new MouseAdapter() {
            @Override
            public void mouseMoved(MouseEvent e) {
                String hit = hitTest(e.getX(), e.getY());
                if ((hit == null && hoveredAreaId != null) || (hit != null && !hit.equals(hoveredAreaId))) {
                    hoveredAreaId = hit;
                    repaint();
                }
            }

            @Override
            public void mouseExited(MouseEvent e) {
                if (hoveredAreaId != null) {
                    hoveredAreaId = null;
                    repaint();
                }
            }

            @Override
            public void mouseClicked(MouseEvent e) {
                String hit = hitTest(e.getX(), e.getY());
                if (hit != null) {
                    selectedAreaId = hit;
                    repaint();
                    if (onAreaSelected != null) {
                        onAreaSelected.accept(hit);
                    }
                }
            }
        };
        addMouseListener(mouseHandler);
        addMouseMotionListener(mouseHandler);

        addHierarchyListener(e -> {
            if ((e.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) != 0 && !isShowing() && flashTimer != null) {
                flashTimer.stop();
            }
        });
    }

    void setOnAreaSelected(Consumer<String> onAreaSelected) {
        this.onAreaSelected = onAreaSelected;
    }

    void setSelectedArea(String areaId) {
        if (areaId == null || areaId.isBlank()) {
            return;
        }
        String norm = areaId.trim().toUpperCase();
        for (RoomDef room : ROOMS) {
            if (room.areaId.equals(norm)) {
                this.selectedAreaId = norm;
                repaint();
                return;
            }
        }
    }

    void flashDecision(String areaId, boolean allow) {
        if (areaId != null && !areaId.isBlank()) {
            setSelectedArea(areaId);
            this.flashAreaId = areaId.trim().toUpperCase();
        } else {
            this.flashAreaId = selectedAreaId;
        }
        this.flashAllow = allow;
        this.flashStrength = 1f;
        if (!isShowing()) {
            repaint();
            return;
        }
        if (flashTimer != null) {
            flashTimer.stop();
        }
        flashTimer = new Timer(24, e -> {
            if (!isShowing()) {
                flashTimer.stop();
                flashStrength = 0f;
                return;
            }
            flashStrength = Math.max(0f, flashStrength - 0.042f);
            if (flashStrength <= 0.01f) {
                flashStrength = 0f;
                flashTimer.stop();
            }
            repaint();
        });
        flashTimer.setRepeats(true);
        flashTimer.start();
    }

    private String hitTest(int x, int y) {
        for (int i = 0; i < ROOMS.length; i++) {
            if (roomBounds[i].contains(x, y)) {
                return ROOMS[i].areaId;
            }
        }
        return null;
    }

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

        int w = getWidth();
        int h = getHeight();
        boolean dark = UiTheme.isDarkMode();

        int bx = 2;
        int by = 2;
        int bw = Math.max(120, w - 4);
        int bh = Math.max(96, h - 4);

        boolean compact = bh < 190;
        boolean ultraCompact = bh < 132;

        Color floorBg = dark ? new Color(17, 25, 40) : new Color(244, 247, 252);
        Color floorWall = dark ? new Color(56, 72, 97) : new Color(203, 213, 225);
        g2.setColor(floorBg);
        g2.fillRoundRect(bx, by, bw, bh, 14, 14);

        // Subtle blueprint coordinate dot grid
        g2.setColor(dark ? new Color(51, 65, 85, 110) : new Color(148, 163, 184, 70));
        for (int gx = bx + 14; gx < bx + bw - 8; gx += 16) {
            for (int gy = by + 12; gy < by + bh - 8; gy += 16) {
                g2.fillRect(gx, gy, 1, 1);
            }
        }

        // Building perimeter wall
        g2.setColor(floorWall);
        g2.setStroke(new BasicStroke(1.5f));
        g2.drawRoundRect(bx, by, bw, bh, 14, 14);

        // Strictly compute roomH to fit completely inside bh without ever overflowing bottom edge
        int pad = compact ? 7 : 12;
        int corridorH = ultraCompact ? 18 : (compact ? 22 : 28);
        int colGap = compact ? 10 : 14;
        int roomW = Math.max(90, (bw - pad * 2 - colGap) / 2);
        int roomH = Math.max(32, (bh - pad * 2 - corridorH) / 2);

        int xLeft = bx + pad;
        int xRight = xLeft + roomW + colGap;
        int yTop = by + pad;
        int yBottom = by + bh - pad - roomH;
        int midY = yTop + roomH + corridorH / 2;

        // Corridor centerline dashed guide
        g2.setColor(dark ? new Color(71, 85, 105, 140) : new Color(148, 163, 184, 130));
        g2.setStroke(new BasicStroke(1.1f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND,
                0f, new float[] { 5f, 5f }, 0f));
        g2.drawLine(xLeft + 8, midY, xRight + roomW - 8, midY);

        int[] xs = { xLeft, xRight, xLeft, xRight };
        int[] ys = { yTop, yTop, yBottom, yBottom };

        Font tagFont = UiTheme.resolveCrispFont(10).deriveFont(Font.BOLD, compact ? 9.5f : 10f);
        Font statusFont = UiTheme.resolveCrispFont(9).deriveFont(Font.BOLD, 9f);
        Font titleFont = UiTheme.resolveCrispFont(13).deriveFont(Font.BOLD, compact ? 12.5f : 13.5f);
        Font subFont = UiTheme.resolveCrispFont(11).deriveFont(Font.PLAIN, compact ? 10.5f : 11.5f);

        for (int i = 0; i < ROOMS.length; i++) {
            RoomDef room = ROOMS[i];
            Rectangle r = roomBounds[i];
            r.setBounds(xs[i], ys[i], roomW, roomH);

            boolean topRow = (i < 2);
            boolean selected = room.areaId.equals(selectedAreaId);
            boolean hovered = room.areaId.equals(hoveredAreaId);
            boolean flashing = room.areaId.equals(flashAreaId) && flashStrength > 0.01f;

            Color baseRoomBg = UiTheme.CARD_BG;
            if (selected) {
                baseRoomBg = UiTheme.blendColor(UiTheme.CARD_BG, room.accent, dark ? 0.25f : 0.08f);
            } else if (hovered) {
                baseRoomBg = UiTheme.blendColor(UiTheme.CARD_BG, room.accent, dark ? 0.14f : 0.04f);
            }
            if (flashing) {
                Color flashCol = flashAllow ? UiTheme.SUCCESS : UiTheme.DANGER;
                baseRoomBg = UiTheme.blendColor(baseRoomBg, flashCol, flashStrength * 0.36f);
            }

            g2.setColor(new Color(15, 23, 42, dark ? 65 : 14));
            g2.fillRoundRect(r.x + 1, r.y + 2, r.width, r.height, 10, 10);

            g2.setColor(baseRoomBg);
            g2.fillRoundRect(r.x, r.y, r.width, r.height, 10, 10);

            Color borderCol = flashing
                    ? (flashAllow ? UiTheme.SUCCESS : UiTheme.DANGER)
                    : (selected ? room.accent : floorWall);
            g2.setColor(borderCol);
            g2.setStroke(new BasicStroke(selected || flashing ? 2.0f : 1.1f));
            g2.drawRoundRect(r.x, r.y, r.width, r.height, 10, 10);

            Color accentFg = dark ? lighten(room.accent) : room.accent;

            if (ultraCompact) {
                // Single crisp row: [Icon] [Room Title] .... [Status or ShortTag]
                int centerY = r.y + r.height / 2;
                paintRoomVectorIcon(g2, room.iconKind, r.x + 8, centerY - 7, accentFg);

                String rightText = flashing ? (flashAllow ? "MỞ CỬA" : "TỪ CHỐI")
                        : (selected ? "ĐANG CHỌN" : room.shortTag);
                Color rtFg = flashing
                        ? (flashAllow ? UiTheme.COLOR_ALLOW_FG : UiTheme.COLOR_DENY_FG)
                        : accentFg;
                Color rtBg = flashing
                        ? new Color((flashAllow ? UiTheme.SUCCESS : UiTheme.DANGER).getRed(),
                                (flashAllow ? UiTheme.SUCCESS : UiTheme.DANGER).getGreen(),
                                (flashAllow ? UiTheme.SUCCESS : UiTheme.DANGER).getBlue(), dark ? 85 : 32)
                        : new Color(room.accent.getRed(), room.accent.getGreen(), room.accent.getBlue(),
                                dark ? 70 : 26);

                g2.setFont(statusFont);
                FontMetrics fmRt = g2.getFontMetrics();
                int rtW = fmRt.stringWidth(rightText) + 10;
                int rtX = r.x + r.width - 8 - rtW;
                g2.setColor(rtBg);
                g2.fillRoundRect(rtX, centerY - 8, rtW, 16, 8, 8);
                g2.setColor(rtFg);
                g2.drawString(rightText, rtX + 5, centerY + 3);

                g2.setFont(titleFont);
                g2.setColor(UiTheme.TEXT_PRIMARY);
                int maxTitleW = Math.max(30, rtX - (r.x + 28) - 6);
                g2.drawString(clipText(room.title, g2.getFontMetrics(), maxTitleW), r.x + 27, centerY + 4);
            } else if (compact) {
                // Two crisp non-overlapping rows:
                // Row 1 (top): [Icon] [Room Title] ...... [Status/Tag Pill]
                // Row 2 (bottom): [Security Level Subtitle]
                int row1BaseY = r.y + Math.min(22, Math.max(17, r.height / 2 - 4));
                paintRoomVectorIcon(g2, room.iconKind, r.x + 9, row1BaseY - 12, accentFg);

                String rightText = flashing ? (flashAllow ? "MỞ CỬA" : "TỪ CHỐI")
                        : (selected ? "ĐANG CHỌN" : room.shortTag);
                Color rtFg = flashing
                        ? (flashAllow ? UiTheme.COLOR_ALLOW_FG : UiTheme.COLOR_DENY_FG)
                        : accentFg;
                Color rtBg = flashing
                        ? new Color((flashAllow ? UiTheme.SUCCESS : UiTheme.DANGER).getRed(),
                                (flashAllow ? UiTheme.SUCCESS : UiTheme.DANGER).getGreen(),
                                (flashAllow ? UiTheme.SUCCESS : UiTheme.DANGER).getBlue(), dark ? 85 : 32)
                        : new Color(room.accent.getRed(), room.accent.getGreen(), room.accent.getBlue(),
                                dark ? 72 : 26);

                g2.setFont(statusFont);
                FontMetrics fmRt = g2.getFontMetrics();
                int rtW = fmRt.stringWidth(rightText) + 10;
                int rtX = r.x + r.width - 9 - rtW;
                g2.setColor(rtBg);
                g2.fillRoundRect(rtX, row1BaseY - 12, rtW, 16, 8, 8);
                g2.setColor(rtFg);
                g2.drawString(rightText, rtX + 5, row1BaseY - 1);

                g2.setFont(titleFont);
                g2.setColor(UiTheme.TEXT_PRIMARY);
                int maxTitleW = Math.max(36, rtX - (r.x + 29) - 6);
                g2.drawString(clipText(room.title, g2.getFontMetrics(), maxTitleW), r.x + 29, row1BaseY);

                g2.setFont(subFont);
                g2.setColor(UiTheme.TEXT_SECONDARY);
                int subY = Math.min(r.y + r.height - 8, row1BaseY + 17);
                int maxSubW = Math.max(40, r.width - 18);
                g2.drawString(clipText(room.securityLevel, g2.getFontMetrics(), maxSubW), r.x + 9, subY);
            } else {
                // Full 3-row architectural layout when vertical space >= 190px
                paintRoomVectorIcon(g2, room.iconKind, r.x + 11, r.y + 10, accentFg);

                g2.setFont(tagFont);
                FontMetrics fmTag = g2.getFontMetrics();
                int pillW = fmTag.stringWidth(room.shortTag) + 12;
                int pillX = r.x + 31;
                int pillY = r.y + 9;
                g2.setColor(new Color(room.accent.getRed(), room.accent.getGreen(), room.accent.getBlue(),
                        dark ? 78 : 28));
                g2.fillRoundRect(pillX, pillY, pillW, 18, 9, 9);
                g2.setColor(accentFg);
                g2.drawString(room.shortTag, pillX + 6, pillY + 13);

                if (flashing || selected) {
                    String statusText = flashing ? (flashAllow ? "MỞ CỬA" : "TỪ CHỐI") : "ĐANG CHỌN";
                    Color stFg = flashing
                            ? (flashAllow ? UiTheme.COLOR_ALLOW_FG : UiTheme.COLOR_DENY_FG)
                            : accentFg;
                    Color stBg = flashing
                            ? new Color((flashAllow ? UiTheme.SUCCESS : UiTheme.DANGER).getRed(),
                                    (flashAllow ? UiTheme.SUCCESS : UiTheme.DANGER).getGreen(),
                                    (flashAllow ? UiTheme.SUCCESS : UiTheme.DANGER).getBlue(), dark ? 85 : 32)
                            : new Color(stFg.getRed(), stFg.getGreen(), stFg.getBlue(), dark ? 60 : 24);
                    g2.setFont(statusFont);
                    FontMetrics fmSt = g2.getFontMetrics();
                    int stW = fmSt.stringWidth(statusText) + 10;
                    int maxStAvail = r.x + r.width - 10 - (pillX + pillW + 6);
                    if (maxStAvail >= stW) {
                        int stX = r.x + r.width - 10 - stW;
                        g2.setColor(stBg);
                        g2.fillRoundRect(stX, pillY + 1, stW, 16, 8, 8);
                        g2.setColor(stFg);
                        g2.drawString(statusText, stX + 5, pillY + 12);
                    }
                }

                int textMaxW = Math.max(50, r.width - 22);
                int titleY = r.y + Math.max(46, Math.round(r.height * 0.56f));
                int subY = Math.min(r.y + r.height - 10, titleY + 17);

                g2.setFont(titleFont);
                g2.setColor(UiTheme.TEXT_PRIMARY);
                g2.drawString(clipText(room.title, g2.getFontMetrics(), textMaxW), r.x + 11, titleY);

                g2.setFont(subFont);
                g2.setColor(UiTheme.TEXT_SECONDARY);
                g2.drawString(clipText(room.securityLevel, g2.getFontMetrics(), textMaxW), r.x + 11, subY);
            }

            // Architectural door threshold & RFID reader in corridor edge
            int doorW = compact ? 18 : 24;
            int doorCenterX = r.x + r.width / 2;
            int doorX = doorCenterX - doorW / 2;
            int wallY = topRow ? r.y + r.height : r.y;

            g2.setColor(floorBg);
            g2.fillRect(doorX, wallY - 2, doorW, 4);

            g2.setColor(borderCol);
            g2.setStroke(new BasicStroke(1.6f));
            g2.drawLine(doorX, wallY - 2, doorX, wallY + 2);
            g2.drawLine(doorX + doorW, wallY - 2, doorX + doorW, wallY + 2);

            Color doorCol = flashing
                    ? (flashAllow ? UiTheme.SUCCESS : UiTheme.DANGER)
                    : (selected ? room.accent : (dark ? new Color(100, 116, 139) : new Color(148, 163, 184)));
            double openAngleRad = (flashing && flashAllow)
                    ? Math.toRadians(22 + 52 * flashStrength)
                    : Math.toRadians(18);
            int leafLen = compact ? 8 : 12;
            int dirY = topRow ? 1 : -1;
            int leafEndX = doorX + (int) Math.round(Math.cos(openAngleRad) * leafLen);
            int leafEndY = wallY + dirY * (int) Math.round(Math.sin(openAngleRad) * leafLen);
            g2.setColor(doorCol);
            g2.setStroke(new BasicStroke(1.8f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g2.drawLine(doorX, wallY, leafEndX, leafEndY);

            g2.setColor(new Color(doorCol.getRed(), doorCol.getGreen(), doorCol.getBlue(), 90));
            g2.setStroke(new BasicStroke(1f));
            g2.drawArc(doorX - leafLen, wallY - leafLen, leafLen * 2, leafLen * 2, 0, topRow ? -65 : 65);

            int readerX = doorX + doorW + 4;
            int readerY = topRow ? wallY + 2 : wallY - 8;
            g2.setColor(dark ? new Color(30, 41, 59) : Color.WHITE);
            g2.fillRoundRect(readerX, readerY, 8, 6, 3, 3);
            g2.setColor(doorCol);
            g2.fillOval(readerX + 2, readerY + 1, 4, 4);
        }

        // Centered corridor badge pill
        String corridorLabel = "HÀNH LANG AN NINH";
        g2.setFont(statusFont);
        FontMetrics fmCor = g2.getFontMetrics();
        int cPillW = fmCor.stringWidth(corridorLabel) + 16;
        int cPillX = bx + (bw - cPillW) / 2;
        int cPillH = ultraCompact ? 13 : 15;
        int cPillY = midY - cPillH / 2;
        g2.setColor(floorBg);
        g2.fillRoundRect(cPillX, cPillY, cPillW, cPillH, 8, 8);
        g2.setColor(floorWall);
        g2.setStroke(new BasicStroke(1f));
        g2.drawRoundRect(cPillX, cPillY, cPillW, cPillH, 8, 8);
        g2.setColor(UiTheme.TEXT_SECONDARY);
        g2.drawString(corridorLabel, cPillX + 8, cPillY + cPillH - 4);

        g2.dispose();
    }

    private static void paintRoomVectorIcon(Graphics2D g2, IconKind kind, int x, int y, Color col) {
        g2.setColor(col);
        g2.setStroke(new BasicStroke(1.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        switch (kind) {
            case LOBBY -> {
                g2.drawRoundRect(x + 1, y + 3, 12, 11, 2, 2);
                g2.drawLine(x + 5, y + 14, x + 5, y + 8);
                g2.drawLine(x + 9, y + 14, x + 9, y + 8);
                g2.drawLine(x + 5, y + 8, x + 9, y + 8);
                g2.drawLine(x + 4, y + 1, x + 10, y + 1);
            }
            case ACCOUNTING -> {
                g2.drawRoundRect(x + 2, y + 1, 11, 13, 2, 2);
                g2.drawLine(x + 5, y + 5, x + 10, y + 5);
                g2.drawLine(x + 5, y + 8, x + 10, y + 8);
                g2.drawLine(x + 5, y + 11, x + 8, y + 11);
            }
            case SERVER -> {
                g2.drawRoundRect(x + 1, y + 2, 13, 5, 2, 2);
                g2.drawRoundRect(x + 1, y + 9, 13, 5, 2, 2);
                g2.fillOval(x + 10, y + 4, 2, 2);
                g2.fillOval(x + 10, y + 11, 2, 2);
            }
            case ARCHIVE -> {
                g2.drawRoundRect(x + 2, y + 6, 11, 8, 2, 2);
                g2.drawArc(x + 4, y + 1, 7, 7, 0, 180);
                g2.fillOval(x + 6, y + 9, 3, 3);
            }
        }
    }

    private static Color lighten(Color c) {
        return new Color(
                Math.min(255, c.getRed() + 95),
                Math.min(255, c.getGreen() + 95),
                Math.min(255, c.getBlue() + 95));
    }

    private static String clipText(String text, FontMetrics fm, int maxW) {
        if (fm.stringWidth(text) <= maxW) {
            return text;
        }
        String t = text;
        while (t.length() > 3 && fm.stringWidth(t + "...") > maxW) {
            t = t.substring(0, t.length() - 1);
        }
        return t + "...";
    }
}
