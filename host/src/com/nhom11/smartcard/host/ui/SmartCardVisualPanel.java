package com.nhom11.smartcard.host.ui;

import com.nhom11.smartcard.host.model.CardStatus;
import com.nhom11.smartcard.host.model.Employee;
import com.nhom11.smartcard.host.model.VirtualCard;
import com.nhom11.smartcard.host.provider.ApduSimulatorCardGateway;
import com.nhom11.smartcard.host.service.CardPhotoService;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Image;
import java.awt.RenderingHints;
import java.awt.event.HierarchyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseMotionAdapter;
import java.awt.geom.Arc2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import javax.imageio.ImageIO;
import javax.swing.JPanel;
import javax.swing.Timer;

/**
 * Custom Java2D visual representation of an employee contactless smart card with interactive 3D flip to back face.
 */
public final class SmartCardVisualPanel extends JPanel {

    private static final double CARD_ASPECT = 1.586;
    private static final int CARD_W = 324;
    private static final int CARD_H = 204;
    private static final int MAX_CARD_W = 332;
    private static final int MAX_CARD_H = 209;
    private static final int FLIP_STEP_MS = 16;
    private static final double FLIP_DURATION_MS = 240.0;
    private static final double SCAN_DURATION_MS = 700.0;

    private Employee employee;
    private VirtualCard card;
    private BufferedImage photoImage;

    private boolean showingBack = false;
    private double flipAngle = 0.0;
    private long animStartMs = 0L;
    private double animStartAngle = 0.0;
    private double animTargetAngle = 0.0;
    private Runnable onFlipChanged;

    private boolean hovering = false;
    private float hoverNormX = 0.5f;

    private double scanProgress = 0.0;
    private boolean scanSuccess = true;
    private long scanStartMs = 0L;

    private final Timer flipTimer;
    private final Timer scanTimer;

    public SmartCardVisualPanel() {
        setOpaque(false);
        setPreferredSize(new Dimension(CARD_W + 8, CARD_H + 8));
        setMinimumSize(new Dimension(280, 178));
        setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        setToolTipText("Nhấn vào thẻ để xoay mặt trước / mặt sau");

        flipTimer = new Timer(FLIP_STEP_MS, e -> onFlipTick());
        flipTimer.setRepeats(true);

        scanTimer = new Timer(FLIP_STEP_MS, e -> onScanTick());
        scanTimer.setRepeats(true);

        addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                toggleSide();
            }

            @Override
            public void mouseEntered(MouseEvent e) {
                hovering = true;
                updateHoverPosition(e.getX());
                repaint();
            }

            @Override
            public void mouseExited(MouseEvent e) {
                hovering = false;
                repaint();
            }
        });

        addMouseMotionListener(new MouseMotionAdapter() {
            @Override
            public void mouseMoved(MouseEvent e) {
                if (!hovering) {
                    hovering = true;
                }
                updateHoverPosition(e.getX());
                repaint();
            }
        });

        addHierarchyListener(e -> {
            if ((e.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) != 0 && !isShowing()) {
                flipTimer.stop();
                scanTimer.stop();
            }
        });
    }

    private void updateHoverPosition(int mouseX) {
        int w = Math.max(1, getWidth());
        hoverNormX = Math.max(0f, Math.min(1f, mouseX / (float) w));
    }

    /** Triggers a brief glowing NFC scan ripple across the card after check-in/out or door access. */
    public void triggerScanFeedback(boolean success) {
        this.scanSuccess = success;
        this.scanStartMs = System.currentTimeMillis();
        this.scanProgress = 0.001;
        if (isShowing() && !scanTimer.isRunning()) {
            scanTimer.start();
        } else if (!isShowing()) {
            scanProgress = 0.0;
        }
        repaint();
    }

    private void onScanTick() {
        if (!isShowing()) {
            scanProgress = 0.0;
            scanTimer.stop();
            return;
        }
        double elapsed = System.currentTimeMillis() - scanStartMs;
        scanProgress = Math.min(1.0, elapsed / SCAN_DURATION_MS);
        if (scanProgress >= 1.0) {
            scanProgress = 0.0;
            scanTimer.stop();
        }
        repaint();
    }

    public void setOnFlipChanged(Runnable onFlipChanged) {
        this.onFlipChanged = onFlipChanged;
    }

    public boolean isShowingBack() {
        return showingBack;
    }

    public void toggleSide() {
        setShowingBack(!showingBack);
    }

    public void setShowingBack(boolean back) {
        if (this.showingBack == back && !flipTimer.isRunning()) {
            return;
        }
        this.showingBack = back;
        this.animStartAngle = this.flipAngle;
        this.animTargetAngle = back ? Math.PI : 0.0;
        this.animStartMs = System.currentTimeMillis();
        if (!flipTimer.isRunning()) {
            flipTimer.start();
        }
        if (onFlipChanged != null) {
            onFlipChanged.run();
        }
    }

    /** Immediately snaps the card to front or back without animation (useful for off-screen rendering tests). */
    public void snapToSide(boolean back) {
        flipTimer.stop();
        this.showingBack = back;
        this.flipAngle = back ? Math.PI : 0.0;
        repaint();
        if (onFlipChanged != null) {
            onFlipChanged.run();
        }
    }

    private void onFlipTick() {
        double elapsed = System.currentTimeMillis() - animStartMs;
        double t = Math.min(1.0, elapsed / FLIP_DURATION_MS);
        // Smooth ease-in-out cubic
        double eased = t < 0.5 ? 4.0 * t * t * t : 1.0 - Math.pow(-2.0 * t + 2.0, 3.0) / 2.0;
        flipAngle = animStartAngle + (animTargetAngle - animStartAngle) * eased;
        if (t >= 1.0) {
            flipAngle = animTargetAngle;
            flipTimer.stop();
        }
        repaint();
    }

    public void setCard(Employee employee, VirtualCard card, CardPhotoService photoService) {
        byte[] photoBytes = null;
        if (card != null && photoService != null) {
            try {
                photoBytes = photoService.loadHostPhoto(card.getCardId()).orElse(null);
            } catch (Exception ignored) {
                photoBytes = null;
            }
        }
        setCard(employee, card, photoBytes);
    }

    public void setCard(Employee employee, VirtualCard card, byte[] photoBytes) {
        this.employee = employee;
        this.card = card;
        this.photoImage = decodePhoto(photoBytes);
        repaint();
    }

    private static BufferedImage decodePhoto(byte[] photoBytes) {
        if (photoBytes == null || photoBytes.length == 0) {
            return null;
        }
        try {
            return ImageIO.read(new ByteArrayInputStream(photoBytes));
        } catch (Exception ignored) {
            return null;
        }
    }

    /** Computes the CR80-proportioned card bounds inside a panel of size (panelW, panelH). */
    public Dimension computeCardSize(int panelW, int panelH) {
        int availW = Math.max(240, panelW - 8);
        int availH = Math.max(152, panelH - 8);
        int w = Math.min(availW, MAX_CARD_W);
        int h = (int) Math.round(w / CARD_ASPECT);
        int maxH = Math.min(availH, MAX_CARD_H);
        if (h > maxH) {
            h = maxH;
            w = (int) Math.round(h * CARD_ASPECT);
        }
        return new Dimension(w, h);
    }

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);

        Dimension cardSize = computeCardSize(getWidth(), getHeight());
        int w = cardSize.width;
        int h = cardSize.height;
        int x = Math.max(4, (getWidth() - w) / 2);
        int y = Math.max(4, (getHeight() - h) / 2);

        double scaleX = Math.max(0.03, Math.abs(Math.cos(flipAngle)));
        if (scaleX < 0.999) {
            double cx = x + w / 2.0;
            g2.translate(cx, 0);
            g2.scale(scaleX, 1.0);
            g2.translate(-cx, 0);
        }

        boolean renderBack = flipAngle > (Math.PI / 2.0);
        if (renderBack) {
            paintBackFace(g2, x, y, w, h);
        } else {
            paintFrontFace(g2, x, y, w, h);
        }

        if (scanProgress > 0.0 && scanProgress < 1.0) {
            paintScanPulse(g2, x, y, w, h, renderBack);
        }

        g2.dispose();
    }

    private void paintHolographicSheen(Graphics2D g2, RoundRectangle2D cardShape, int x, int y, int w, int h) {
        if (!hovering) {
            return;
        }
        java.awt.Shape prevClip = g2.getClip();
        g2.clip(cardShape);
        int center = x + Math.round(hoverNormX * w);
        int bandHalf = Math.max(48, w / 4);
        int x1 = center - bandHalf;
        int x2 = center + bandHalf;
        g2.setPaint(new GradientPaint(x1, y, new Color(255, 255, 255, 0),
                center, y + h / 2f, new Color(224, 242, 254, 48)));
        g2.fillPolygon(
                new int[] { x1, center, center + 36, x1 + 36 },
                new int[] { y + h, y, y, y + h },
                4);
        g2.setPaint(new GradientPaint(center, y + h / 2f, new Color(224, 242, 254, 48),
                x2, y + h, new Color(255, 255, 255, 0)));
        g2.fillPolygon(
                new int[] { center, x2, x2 + 36, center + 36 },
                new int[] { y + h, y, y, y + h },
                4);
        g2.setClip(prevClip);
    }

    private void paintScanPulse(Graphics2D g2, int x, int y, int w, int h, boolean renderBack) {
        double p = scanProgress;
        Color pulseColor = scanSuccess ? new Color(34, 197, 94) : new Color(239, 68, 68);
        int borderAlpha = Math.max(0, Math.min(255, (int) Math.round((1.0 - p) * 210)));
        g2.setColor(new Color(pulseColor.getRed(), pulseColor.getGreen(), pulseColor.getBlue(), borderAlpha));
        g2.setStroke(new BasicStroke((float) (2.6 - 1.2 * p)));
        g2.drawRoundRect(x - 1, y - 1, w + 2, h + 2, 21, 21);

        int originX = renderBack ? (x + w / 2) : (x + w - 34);
        int originY = renderBack ? (y + h / 2) : (y + 18);
        java.awt.Shape prevClip = g2.getClip();
        g2.clipRect(0, 0, getWidth(), getHeight());
        for (int i = 0; i < 3; i++) {
            double local = Math.max(0.0, Math.min(1.0, p * 1.25 - i * 0.16));
            if (local <= 0.0 || local >= 1.0) {
                continue;
            }
            int r = (int) Math.round(10 + local * 95);
            int alpha = (int) Math.round((1.0 - local) * 190);
            g2.setColor(new Color(pulseColor.getRed(), pulseColor.getGreen(), pulseColor.getBlue(), alpha));
            g2.setStroke(new BasicStroke((float) (2.2 - local * 1.2)));
            g2.drawOval(originX - r, originY - r, r * 2, r * 2);
        }
        g2.setClip(prevClip);
    }

    private void paintFrontFace(Graphics2D g2, int x, int y, int w, int h) {
        Color startColor;
        Color endColor;
        CardStatus status = card != null ? card.getStatus() : null;
        if (status == CardStatus.ACTIVE) {
            startColor = new Color(15, 23, 42);
            endColor = new Color(29, 78, 216);
        } else if (status == CardStatus.LOCKED) {
            startColor = new Color(51, 65, 85);
            endColor = new Color(180, 83, 9);
        } else if (status == CardStatus.REVOKED) {
            startColor = new Color(45, 24, 32);
            endColor = new Color(153, 27, 27);
        } else {
            startColor = new Color(51, 65, 85);
            endColor = new Color(100, 116, 139);
        }

        RoundRectangle2D cardShape = new RoundRectangle2D.Double(x, y, w, h, 20, 20);
        g2.setColor(new Color(15, 23, 42, 12));
        g2.fillRoundRect(x + 2, y + 7, w, h, 20, 20);
        g2.setColor(new Color(15, 23, 42, 24));
        g2.fillRoundRect(x + 1, y + 4, w, h, 20, 20);

        g2.setPaint(new GradientPaint(x, y, startColor, x + w, y + h, endColor));
        g2.fill(cardShape);

        java.awt.Shape decorClip = g2.getClip();
        g2.clip(cardShape);
        g2.setColor(new Color(255, 255, 255, 22));
        g2.fillOval(x + w - 120, y - 45, 170, 170);
        g2.setColor(new Color(255, 255, 255, 14));
        g2.fillOval(x + w - 180, y + h - 90, 210, 210);
        g2.setClip(decorClip);
        paintHolographicSheen(g2, cardShape, x, y, w, h);

        g2.setColor(new Color(255, 255, 255, 55));
        g2.setStroke(new BasicStroke(1f));
        g2.draw(cardShape);
        g2.setColor(new Color(255, 255, 255, 70));
        g2.drawLine(x + 14, y + 1, x + w - 14, y + 1);

        Font base = getFont() != null ? getFont() : UiTheme.resolveCrispFont(12);
        g2.setColor(new Color(226, 232, 240));
        g2.setFont(base.deriveFont(Font.BOLD, 10.5f));
        g2.drawString("SMART EMPLOYEE CARD · NHÓM 11", x + 16, y + 22);

        drawContactlessWaves(g2, x + w - 34, y + 18);

        // EMV Chip
        int chipX = x + 16;
        int chipY = y + 32;
        drawEmvChip(g2, chipX, chipY);

        // Avatar box (4:5 portrait proportion)
        int photoX = x + 16;
        int photoY = y + 70;
        int photoW = 64;
        int photoH = 80;
        RoundRectangle2D photoFrame = new RoundRectangle2D.Double(photoX, photoY, photoW, photoH, 10, 10);
        g2.setColor(new Color(255, 255, 255, 30));
        g2.fill(photoFrame);

        if (photoImage != null) {
            java.awt.Shape photoClip = g2.getClip();
            g2.clip(photoFrame);
            Image scaled = photoImage.getScaledInstance(photoW, photoH, Image.SCALE_SMOOTH);
            g2.drawImage(scaled, photoX, photoY, null);
            g2.setClip(photoClip);
        } else {
            g2.setColor(new Color(255, 255, 255, 200));
            g2.setFont(base.deriveFont(Font.BOLD, 20f));
            String initials = extractInitials(employee != null ? employee.getFullName() : "NV");
            FontMetrics fm = g2.getFontMetrics();
            int tx = photoX + (photoW - fm.stringWidth(initials)) / 2;
            int ty = photoY + (photoH + fm.getAscent() - fm.getDescent()) / 2;
            g2.drawString(initials, tx, ty);
        }
        g2.setColor(new Color(255, 255, 255, 90));
        g2.draw(photoFrame);

        // Employee & Card info on the right
        int textX = photoX + photoW + 14;
        int maxTextW = (x + w - 14) - textX;

        if (card == null && employee == null) {
            g2.setColor(Color.WHITE);
            g2.setFont(base.deriveFont(Font.BOLD, 14f));
            g2.drawString("Chưa chọn thẻ nhân viên", textX, y + 96);
            g2.setColor(new Color(203, 213, 225));
            g2.setFont(base.deriveFont(Font.PLAIN, 11.5f));
            g2.drawString("Chọn thẻ từ danh sách để xem", textX, y + 116);
        } else {
            String fullName = employee != null ? employee.getFullName() : "Không rõ nhân viên";
            String empId = employee != null ? employee.getEmployeeId() : (card != null ? card.getEmployeeId() : "-");
            String deptPos = employee != null
                    ? employee.getDepartment() + " · " + employee.getPosition()
                    : "Chưa có thông tin phòng ban";
            String cardIdText = card != null ? card.getCardId() : "Chưa cấp thẻ";

            g2.setColor(Color.WHITE);
            g2.setFont(base.deriveFont(Font.BOLD, 14.5f));
            g2.drawString(ellipsize(fullName, g2.getFontMetrics(), maxTextW), textX, y + 84);

            g2.setColor(new Color(191, 219, 254));
            g2.setFont(base.deriveFont(Font.BOLD, 11.5f));
            g2.drawString("ID: " + empId + "  |  " + cardIdText, textX, y + 104);

            g2.setColor(new Color(226, 232, 240));
            g2.setFont(base.deriveFont(Font.PLAIN, 11.5f));
            g2.drawString(ellipsize(deptPos, g2.getFontMetrics(), maxTextW), textX, y + 123);

            int pillY = y + 132;
            if (status != null) {
                Color pillBg = status == CardStatus.ACTIVE
                        ? new Color(22, 163, 74)
                        : (status == CardStatus.LOCKED ? new Color(217, 119, 6) : new Color(220, 38, 38));
                int nextX = drawPill(g2, textX, pillY, status.name(), pillBg, Color.WHITE, base);
                String pinText = card.isPinVerified() ? "PIN: OK" : "PIN: Chưa";
                Color pinBg = card.isPinVerified() ? new Color(255, 255, 255, 45) : new Color(255, 255, 255, 25);
                nextX = drawPill(g2, nextX + 5, pillY, pinText, pinBg, Color.WHITE, base);
                String cryptoText = card.isCryptoVerified() ? "AES/RSA: OK" : "AES/RSA: -";
                drawPill(g2, nextX + 5, pillY, cryptoText, pinBg, Color.WHITE, base);
            }
        }

        // Bottom footer + flip hint
        g2.setColor(new Color(255, 255, 255, 175));
        g2.setFont(base.deriveFont(Font.PLAIN, 10f));
        String footer = card != null && card.getIssuedAt() != null
                ? "Issued: " + card.getIssuedAt().format(UiTheme.DATE_FMT) + " · AES/RSA"
                : "Java Card Smart Employee System";
        g2.drawString(footer, x + 16, y + h - 14);
        int frontFlipW = measureFlipHintWidth(g2, "Mặt sau", base);
        drawFlipHint(g2, x + w - frontFlipW - 14, y + h - 25, "Mặt sau", base);
    }

    private void paintBackFace(Graphics2D g2, int x, int y, int w, int h) {
        Color startColor;
        Color endColor;
        CardStatus status = card != null ? card.getStatus() : null;
        if (status == CardStatus.ACTIVE) {
            startColor = new Color(15, 23, 42);
            endColor = new Color(30, 41, 59);
        } else if (status == CardStatus.LOCKED) {
            startColor = new Color(41, 37, 36);
            endColor = new Color(120, 53, 15);
        } else if (status == CardStatus.REVOKED) {
            startColor = new Color(39, 20, 26);
            endColor = new Color(127, 29, 29);
        } else {
            startColor = new Color(30, 41, 59);
            endColor = new Color(71, 85, 105);
        }

        RoundRectangle2D cardShape = new RoundRectangle2D.Double(x, y, w, h, 20, 20);
        g2.setColor(new Color(15, 23, 42, 12));
        g2.fillRoundRect(x + 2, y + 7, w, h, 20, 20);
        g2.setColor(new Color(15, 23, 42, 24));
        g2.fillRoundRect(x + 1, y + 4, w, h, 20, 20);

        g2.setPaint(new GradientPaint(x, y, startColor, x + w, y + h, endColor));
        g2.fill(cardShape);

        java.awt.Shape backClip = g2.getClip();
        g2.clip(cardShape);
        // Magnetic stripe
        int stripeY = y + 18;
        int stripeH = 28;
        g2.setPaint(new GradientPaint(x, stripeY, new Color(2, 6, 23), x + w, stripeY + stripeH, new Color(15, 23, 42)));
        g2.fillRect(x, stripeY, w, stripeH);
        g2.setColor(new Color(255, 255, 255, 25));
        g2.drawLine(x, stripeY, x + w, stripeY);
        g2.drawLine(x, stripeY + stripeH, x + w, stripeY + stripeH);
        g2.setClip(backClip);
        paintHolographicSheen(g2, cardShape, x, y, w, h);

        g2.setColor(new Color(255, 255, 255, 55));
        g2.setStroke(new BasicStroke(1f));
        g2.draw(cardShape);
        g2.setColor(new Color(255, 255, 255, 70));
        g2.drawLine(x + 14, y + 1, x + w - 14, y + 1);

        Font base = getFont() != null ? getFont() : UiTheme.resolveCrispFont(12);

        // Signature strip & serial code box
        int sigX = x + 16;
        int sigY = y + 56;
        int sigW = w - 98;
        int sigH = 24;
        g2.setColor(new Color(241, 245, 249));
        g2.fillRoundRect(sigX, sigY, sigW, sigH, 5, 5);
        g2.setColor(new Color(203, 213, 225));
        for (int ly = sigY + 6; ly < sigY + sigH; ly += 6) {
            g2.drawLine(sigX + 4, ly, sigX + sigW - 4, ly);
        }
        String sigText = employee != null ? employee.getFullName() : "Authorized Employee";
        g2.setColor(new Color(30, 41, 59));
        g2.setFont(base.deriveFont(Font.ITALIC | Font.BOLD, 11.5f));
        g2.drawString(ellipsize(sigText, g2.getFontMetrics(), sigW - 14), sigX + 8, sigY + 16);

        int codeBoxX = sigX + sigW + 6;
        int codeBoxW = 60;
        g2.setColor(Color.WHITE);
        g2.fillRoundRect(codeBoxX, sigY, codeBoxW, sigH, 5, 5);
        g2.setColor(new Color(15, 23, 42));
        g2.setFont(base.deriveFont(Font.BOLD, 10.5f));
        String serial = card != null ? card.getCardId() : "N/A";
        FontMetrics sfm = g2.getFontMetrics();
        g2.drawString(ellipsize(serial, sfm, codeBoxW - 6),
                codeBoxX + Math.max(3, (codeBoxW - sfm.stringWidth(serial)) / 2), sigY + 16);

        // Back metadata + QR Matrix
        int infoX = x + 16;
        int qrSize = 58;
        int qrX = x + w - qrSize - 16;
        int qrY = y + 92;
        int maxInfoW = qrX - infoX - 10;

        String aidStr = resolveAidDisplay(card);
        String empDetail = employee != null
                ? employee.getEmployeeId() + " · " + employee.getDepartment() + " · " + (employee.isActive() ? "Hoạt động" : "Ngừng")
                : (card != null ? card.getEmployeeId() : "Chưa gắn hồ sơ");
        String secDetail = card != null
                ? "PIN: " + (card.isPinVerified() ? "OK" : "Chưa")
                        + "  |  AES/RSA: " + (card.isCryptoVerified() ? "OK" : "Chưa")
                : "Bảo mật: Java Card PIN + AES-GCM + RSA";
        String noteLine = "Thẻ nội bộ — Vui lòng bảo mật mã PIN";

        g2.setColor(new Color(147, 197, 253));
        g2.setFont(base.deriveFont(Font.BOLD, 10.5f));
        g2.drawString("AID: " + ellipsize(aidStr, g2.getFontMetrics(), maxInfoW), infoX, y + 102);

        g2.setColor(Color.WHITE);
        g2.setFont(base.deriveFont(Font.PLAIN, 10.5f));
        g2.drawString("Hồ sơ: " + ellipsize(empDetail, g2.getFontMetrics(), maxInfoW), infoX, y + 120);

        g2.setColor(new Color(226, 232, 240));
        g2.drawString(ellipsize(secDetail, g2.getFontMetrics(), maxInfoW), infoX, y + 137);

        g2.setColor(new Color(148, 163, 184));
        g2.setFont(base.deriveFont(Font.PLAIN, 9.5f));
        g2.drawString(ellipsize(noteLine, g2.getFontMetrics(), maxInfoW), infoX, y + 154);

        drawQrMatrix(g2, qrX, qrY, qrSize, (card != null ? card.getCardId() : "NONE")
                + "|" + (employee != null ? employee.getEmployeeId() : "EMP"));

        // Bottom bar + flip back hint
        g2.setColor(new Color(203, 213, 225, 190));
        g2.setFont(base.deriveFont(Font.PLAIN, 9.5f));
        String issued = card != null && card.getIssuedAt() != null
                ? "Cấp ngày: " + card.getIssuedAt().format(UiTheme.DATE_FMT) + " · " + card.getStatus()
                : "SmartCard HR · Nhóm 11";
        g2.drawString(issued, x + 16, y + h - 14);
        int backFlipW = measureFlipHintWidth(g2, "Mặt trước", base);
        drawFlipHint(g2, x + w - backFlipW - 14, y + h - 25, "Mặt trước", base);
    }

    private static String resolveAidDisplay(VirtualCard card) {
        if (card == null) {
            return "11 22 33 44 55 01";
        }
        try {
            return ApduSimulatorCardGateway.formatAidHex(
                    ApduSimulatorCardGateway.resolveAppletAid(card.getCardId()));
        } catch (Exception ignored) {
            return "11 22 33 44 55";
        }
    }

    private static int measureFlipHintWidth(Graphics2D g2, String label, Font base) {
        g2.setFont(base.deriveFont(Font.BOLD, 9.5f));
        FontMetrics fm = g2.getFontMetrics();
        return 12 + fm.stringWidth(label) + 12;
    }

    private static void drawFlipHint(Graphics2D g2, int x, int y, String label, Font base) {
        g2.setFont(base.deriveFont(Font.BOLD, 9.5f));
        FontMetrics fm = g2.getFontMetrics();
        int iconW = 12;
        int pw = iconW + fm.stringWidth(label) + 12;
        int ph = 18;
        g2.setColor(new Color(255, 255, 255, 36));
        g2.fillRoundRect(x, y, pw, ph, 9, 9);
        g2.setColor(new Color(255, 255, 255, 225));
        g2.setStroke(new BasicStroke(1.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g2.drawArc(x + 6, y + 5, 8, 8, 30, 265);
        g2.drawLine(x + 13, y + 5, x + 14, y + 7);
        g2.drawLine(x + 14, y + 7, x + 11, y + 7);
        g2.drawString(label, x + 6 + iconW, y + 12);
    }

    private static void drawQrMatrix(Graphics2D g2, int x, int y, int size, String seed) {
        g2.setColor(Color.WHITE);
        g2.fillRoundRect(x, y, size, size, 6, 6);

        int grid = 9;
        int pad = 5;
        int cell = Math.max(2, (size - pad * 2) / grid);
        int offset = x + (size - cell * grid) / 2;
        int offsetY = y + (size - cell * grid) / 2;

        byte[] digest;
        try {
            digest = MessageDigest.getInstance("SHA-256").digest(seed.getBytes(StandardCharsets.UTF_8));
        } catch (Exception ex) {
            digest = seed.getBytes(StandardCharsets.UTF_8);
        }

        g2.setColor(new Color(15, 23, 42));
        for (int r = 0; r < grid; r++) {
            for (int c = 0; c < grid; c++) {
                boolean finder = (r < 3 && c < 3) || (r < 3 && c >= grid - 3) || (r >= grid - 3 && c < 3);
                boolean fill;
                if (finder) {
                    boolean border = (r == 0 || r == 2 || r == grid - 3 || r == grid - 1
                            || c == 0 || c == 2 || c == grid - 3 || c == grid - 1);
                    boolean center = (r == 1 && c == 1) || (r == 1 && c == grid - 2) || (r == grid - 2 && c == 1);
                    fill = border || center;
                } else {
                    int idx = (r * grid + c) % digest.length;
                    fill = ((digest[idx] >> ((r + c) & 7)) & 1) == 1;
                }
                if (fill) {
                    g2.fillRect(offset + c * cell, offsetY + r * cell, cell, cell);
                }
            }
        }
    }

    private static void drawEmvChip(Graphics2D g2, int x, int y) {
        int cw = 36;
        int ch = 26;
        g2.setPaint(new GradientPaint(x, y, new Color(253, 224, 71), x + cw, y + ch, new Color(202, 138, 4)));
        g2.fillRoundRect(x, y, cw, ch, 6, 6);
        g2.setColor(new Color(133, 77, 14, 150));
        g2.setStroke(new BasicStroke(1f));
        g2.drawRoundRect(x, y, cw, ch, 6, 6);
        g2.drawLine(x + 12, y, x + 12, y + ch);
        g2.drawLine(x + 24, y, x + 24, y + ch);
        g2.drawLine(x, y + 9, x + 12, y + 9);
        g2.drawLine(x, y + 17, x + 12, y + 17);
        g2.drawLine(x + 24, y + 9, x + cw, y + 9);
        g2.drawLine(x + 24, y + 17, x + cw, y + 17);
    }

    private static void drawContactlessWaves(Graphics2D g2, int cx, int cy) {
        g2.setColor(new Color(255, 255, 255, 190));
        g2.setStroke(new BasicStroke(1.8f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        for (int i = 0; i < 3; i++) {
            int r = 6 + i * 5;
            g2.draw(new Arc2D.Double(cx - r, cy - r, r * 2, r * 2, -40, 80, Arc2D.OPEN));
        }
    }

    private static int drawPill(Graphics2D g2, int x, int y, String text, Color bg, Color fg, Font base) {
        Font pillFont = base.deriveFont(Font.BOLD, 10f);
        g2.setFont(pillFont);
        FontMetrics fm = g2.getFontMetrics();
        int pw = fm.stringWidth(text) + 12;
        int ph = 18;
        g2.setColor(bg);
        g2.fillRoundRect(x, y, pw, ph, 9, 9);
        g2.setColor(fg);
        g2.drawString(text, x + 6, y + 13);
        return x + pw;
    }

    private static String extractInitials(String fullName) {
        if (fullName == null || fullName.isBlank()) {
            return "NV";
        }
        String[] parts = fullName.trim().split("\\s+");
        if (parts.length == 1) {
            return parts[0].substring(0, Math.min(2, parts[0].length())).toUpperCase();
        }
        String first = parts[0].substring(0, 1);
        String last = parts[parts.length - 1].substring(0, 1);
        return (first + last).toUpperCase();
    }

    private static String ellipsize(String text, FontMetrics fm, int maxWidth) {
        if (text == null) {
            return "";
        }
        if (fm.stringWidth(text) <= maxWidth) {
            return text;
        }
        String ellipsis = "...";
        int limit = Math.max(0, maxWidth - fm.stringWidth(ellipsis));
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (fm.stringWidth(sb.toString() + c) > limit) {
                break;
            }
            sb.append(c);
        }
        return sb.append(ellipsis).toString();
    }
}
