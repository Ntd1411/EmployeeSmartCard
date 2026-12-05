package com.nhom11.smartcard.host.ui;

import com.nhom11.smartcard.host.service.AccountService;
import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Composite;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.Point;
import java.awt.RadialGradientPaint;
import java.awt.RenderingHints;
import java.awt.event.HierarchyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseMotionAdapter;
import java.awt.geom.Arc2D;
import java.awt.geom.Point2D;
import java.util.Arrays;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JTextField;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.Timer;

/**
 * Animated split-card authentication gate featuring a 3D spinning smart card intro and radial NFC burst.
 */
public final class LoginPanel extends JPanel {

    private static final double INTRO_DURATION_MS = 1450.0;
    private static final double SPIN_PHASE_END = 0.58;

    private final AccountService accounts;
    private final Runnable onAuthenticated;

    private final JLabel headingLabel = new JLabel("", SwingConstants.LEFT);
    private final JLabel subtitleLabel = new JLabel("", SwingConstants.LEFT);
    private final JTextField usernameField = new JTextField(22);
    private final JPasswordField passwordField = new JPasswordField(22);
    private final JButton submitButton = new JButton();
    private final JLabel statusLabel = new JLabel(" ", SwingConstants.LEFT);
    private final JPanel shell;
    private final ReplayGlassButton replayIntroBtn = new ReplayGlassButton("Xem lại hiệu ứng");

    private double introProgress = 1.0;
    private boolean pendingIntro = true;
    private long introStartMs = 0L;
    private double emblemPhase = 0.0;
    private double bgPhase = 0.0;
    private double mouseTargetX = 0.0;
    private double mouseTargetY = 0.0;
    private double mouseCurX = 0.0;
    private double mouseCurY = 0.0;
    private final Timer introTimer;
    private final Timer ambientTimer;

    public LoginPanel(AccountService accounts, Runnable onAuthenticated) {
        this.accounts = accounts;
        this.onAuthenticated = onAuthenticated;

        setLayout(new GridBagLayout());
        setBackground(new Color(8, 22, 48));

        shell = new JPanel(new BorderLayout()) {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(new Color(2, 6, 23, 95));
                g2.fillRoundRect(4, 8, getWidth() - 8, getHeight() - 8, 22, 22);
                g2.setColor(UiTheme.CARD_BG);
                g2.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 18, 18);
                g2.setColor(new Color(147, 197, 253, 120));
                g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 18, 18);
                g2.dispose();
            }
        };
        shell.setOpaque(false);
        shell.setPreferredSize(new Dimension(880, 480));

        JPanel brandPane = buildBrandPane();
        brandPane.setPreferredSize(new Dimension(375, 480));

        JPanel formPane = buildFormPane();

        shell.add(brandPane, BorderLayout.WEST);
        shell.add(formPane, BorderLayout.CENTER);

        GridBagConstraints rootGbc = new GridBagConstraints();
        rootGbc.gridx = 0;
        rootGbc.gridy = 0;
        rootGbc.anchor = GridBagConstraints.CENTER;
        add(shell, rootGbc);

        replayIntroBtn.addActionListener(e -> replayIntro());
        rootGbc.gridy = 1;
        rootGbc.insets = new Insets(14, 0, 0, 0);
        add(replayIntroBtn, rootGbc);

        MouseMotionAdapter parallaxTracker = new MouseMotionAdapter() {
            @Override
            public void mouseMoved(MouseEvent e) {
                int w = Math.max(1, LoginPanel.this.getWidth());
                int h = Math.max(1, LoginPanel.this.getHeight());
                Point pt = SwingUtilities.convertPoint(e.getComponent(), e.getPoint(), LoginPanel.this);
                mouseTargetX = Math.max(-1.0, Math.min(1.0, (pt.x / (double) w) * 2.0 - 1.0));
                mouseTargetY = Math.max(-1.0, Math.min(1.0, (pt.y / (double) h) * 2.0 - 1.0));
            }
        };
        attachParallaxTracker(this, parallaxTracker);

        introTimer = new Timer(16, e -> onIntroTick());
        introTimer.setRepeats(true);

        ambientTimer = new Timer(33, e -> {
            emblemPhase = (emblemPhase + 0.07) % (Math.PI * 2.0);
            bgPhase = (bgPhase + 0.018) % (Math.PI * 200.0);
            mouseCurX += (mouseTargetX - mouseCurX) * 0.08;
            mouseCurY += (mouseTargetY - mouseCurY) * 0.08;
            if (isShowing()) {
                repaint();
            }
        });
        ambientTimer.setRepeats(true);

        addHierarchyListener(e -> {
            if ((e.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) != 0) {
                if (isShowing()) {
                    if (!ambientTimer.isRunning()) {
                        ambientTimer.start();
                    }
                    if (pendingIntro) {
                        pendingIntro = false;
                        introStartMs = System.currentTimeMillis();
                        if (!introTimer.isRunning()) {
                            introTimer.start();
                        }
                    }
                } else {
                    ambientTimer.stop();
                    introTimer.stop();
                }
            }
        });

        addMouseListener(new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent e) {
                if (introProgress < 1.0) {
                    skipIntro();
                }
            }
        });

        refreshMode();
    }

    /** Plays the 3D card spin -> radial NFC burst intro animation when entering the login gate. */
    public void refreshMode() {
        boolean setup = accounts.needsSetup();
        if (setup) {
            headingLabel.setText("Thiết lập Quản trị viên đầu tiên");
            subtitleLabel.setText("Tạo tài khoản ADMIN (tên 3–40 ký tự, mật khẩu 8–128 ký tự)");
            submitButton.setText("Tạo tài khoản Quản trị viên");
        } else {
            headingLabel.setText("Đăng nhập Hệ thống");
            subtitleLabel.setText("Phân quyền tự động theo vai trò ADMIN hoặc USER");
            submitButton.setText("Đăng nhập");
        }
        usernameField.setText("");
        passwordField.setText("");
        UiTheme.setNeutralBanner(statusLabel, setup
                ? "Chưa có tài khoản trên hệ thống. Vui lòng tạo tài khoản ADMIN."
                : "Nhập tài khoản và mật khẩu để truy cập hệ thống.");
        startIntroAnimation();
        revalidate();
        repaint();
    }

    private static void attachParallaxTracker(Component comp, MouseMotionAdapter tracker) {
        comp.addMouseMotionListener(tracker);
        if (comp instanceof java.awt.Container) {
            for (Component child : ((java.awt.Container) comp).getComponents()) {
                attachParallaxTracker(child, tracker);
            }
        }
    }

    /** Replays the 3D spinning smart-card intro animation on demand. */
    public void replayIntro() {
        startIntroAnimation();
        revalidate();
        repaint();
    }

    private void startIntroAnimation() {
        introProgress = 0.0;
        pendingIntro = true;
        shell.setVisible(false);
        replayIntroBtn.setVisible(false);
        if (isShowing()) {
            pendingIntro = false;
            introStartMs = System.currentTimeMillis();
            if (!introTimer.isRunning()) {
                introTimer.start();
            }
        }
    }

    private void skipIntro() {
        pendingIntro = false;
        introTimer.stop();
        introProgress = 1.0;
        shell.setVisible(true);
        replayIntroBtn.setVisible(true);
        usernameField.requestFocusInWindow();
        revalidate();
        repaint();
    }

    private void onIntroTick() {
        double elapsed = System.currentTimeMillis() - introStartMs;
        introProgress = Math.min(1.0, elapsed / INTRO_DURATION_MS);
        boolean shouldShowShell = introProgress >= SPIN_PHASE_END;
        if (shell.isVisible() != shouldShowShell) {
            shell.setVisible(shouldShowShell);
        }
        if (introProgress >= 1.0) {
            introTimer.stop();
            shell.setVisible(true);
            replayIntroBtn.setVisible(true);
            usernameField.requestFocusInWindow();
        }
        repaint();
    }

    /** Package-private helper for off-screen animation frame verification. */
    void setIntroProgressForPreview(double progress) {
        pendingIntro = false;
        introTimer.stop();
        this.introProgress = Math.max(0.0, Math.min(1.0, progress));
        shell.setVisible(this.introProgress >= SPIN_PHASE_END);
        replayIntroBtn.setVisible(this.introProgress >= 1.0);
        revalidate();
        repaint();
    }

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

        int w = getWidth();
        int h = getHeight();
        int cx = w / 2;
        int cy = h / 2;

        paintAnimatedSmartCardBackdrop(g2, w, h, cx, cy);

        if (introProgress < 1.0) {
            if (introProgress < SPIN_PHASE_END) {
                double p = introProgress / SPIN_PHASE_END;
                paintSpinningCard(g2, cx, cy, p, 1.0f);
                paintIntroHint(g2, cx, h - 32);
            } else {
                double burst = (introProgress - SPIN_PHASE_END) / (1.0 - SPIN_PHASE_END);
                paintRadialNfcBurst(g2, cx, cy, burst);
                if (burst < 0.35) {
                    float cardAlpha = (float) Math.max(0.0, 1.0 - burst / 0.35);
                    paintSpinningCard(g2, cx, cy, 1.0 + burst * 0.25, cardAlpha);
                }
            }
        }
        g2.dispose();
    }

    private void paintAnimatedSmartCardBackdrop(Graphics2D g2, int w, int h, int cx, int cy) {
        // 1. Deep royal-blue gradient backdrop
        g2.setPaint(new GradientPaint(
                0, 0, new Color(7, 20, 46),
                w, h, new Color(23, 58, 132)));
        g2.fillRect(0, 0, w, h);

        // 2. Drifting cyan & electric-blue ambient aurora glows with subtle mouse parallax
        float g1x = (float) (w * 0.22 + Math.cos(bgPhase * 0.7) * 60.0 + mouseCurX * 18.0);
        float g1y = (float) (h * 0.25 + Math.sin(bgPhase * 0.5) * 40.0 + mouseCurY * 14.0);
        g2.setPaint(new RadialGradientPaint(
                new Point2D.Float(g1x, g1y), 340f,
                new float[] { 0f, 1f },
                new Color[] { new Color(56, 189, 248, 52), new Color(56, 189, 248, 0) }));
        g2.fillOval(Math.round(g1x - 340), Math.round(g1y - 340), 680, 680);

        float g2x = (float) (w * 0.80 + Math.sin(bgPhase * 0.6) * 55.0 - mouseCurX * 16.0);
        float g2y = (float) (h * 0.78 + Math.cos(bgPhase * 0.8) * 45.0 - mouseCurY * 12.0);
        g2.setPaint(new RadialGradientPaint(
                new Point2D.Float(g2x, g2y), 360f,
                new float[] { 0f, 1f },
                new Color[] { new Color(59, 130, 246, 72), new Color(37, 99, 235, 0) }));
        g2.fillOval(Math.round(g2x - 360), Math.round(g2y - 360), 720, 720);

        // 3. Subtle smart-card matrix dot grid
        g2.setColor(new Color(147, 197, 253, 24));
        int gridStep = 44;
        for (int gx = 22; gx < w; gx += gridStep) {
            for (int gy = 22; gy < h; gy += gridStep) {
                g2.fillOval(gx, gy, 2, 2);
            }
        }

        // 4. Animated PCB smart-chip circuit traces + glowing data pulses
        paintCircuitTrace(g2, 0, (int) (h * 0.18), (int) (w * 0.26), (int) (h * 0.18), (int) (w * 0.34), (int) (h * 0.30), bgPhase * 0.6);
        paintCircuitTrace(g2, 0, (int) (h * 0.80), (int) (w * 0.22), (int) (h * 0.80), (int) (w * 0.32), (int) (h * 0.68), bgPhase * 0.6 + 1.8);
        paintCircuitTrace(g2, w, (int) (h * 0.22), (int) (w * 0.76), (int) (h * 0.22), (int) (w * 0.66), (int) (h * 0.34), bgPhase * 0.6 + 0.9);
        paintCircuitTrace(g2, w, (int) (h * 0.82), (int) (w * 0.74), (int) (h * 0.82), (int) (w * 0.64), (int) (h * 0.70), bgPhase * 0.6 + 2.7);

        // 5. Ambient pulsing NFC signal rings around center
        int ringCx = (int) Math.round(cx + mouseCurX * 12.0);
        int ringCy = (int) Math.round(cy + mouseCurY * 10.0);
        for (int i = 0; i < 3; i++) {
            double ringT = ((bgPhase * 0.28 + i * 0.333) % 1.0);
            int rr = (int) Math.round(140 + ringT * 360);
            int alpha = (int) Math.round((1.0 - ringT) * 42.0);
            g2.setColor(new Color(125, 211, 252, alpha));
            g2.setStroke(new BasicStroke(1.4f));
            g2.drawOval(ringCx - rr, ringCy - rr, rr * 2, rr * 2);
        }

        // 6. Four floating translucent glass smart-card silhouettes drifting in parallax
        paintFloatingMiniCard(g2,
                w * 0.09 + Math.sin(bgPhase * 0.9) * 10 - mouseCurX * 22.0,
                h * 0.16 + Math.cos(bgPhase * 0.7) * 9 - mouseCurY * 18.0,
                -0.22 + Math.sin(bgPhase * 0.5) * 0.04, 1.05);
        paintFloatingMiniCard(g2,
                w * 0.90 + Math.cos(bgPhase * 0.8) * 11 - mouseCurX * 18.0,
                h * 0.18 + Math.sin(bgPhase * 0.6) * 8 - mouseCurY * 15.0,
                0.24 + Math.cos(bgPhase * 0.5) * 0.04, 0.95);
        paintFloatingMiniCard(g2,
                w * 0.10 + Math.cos(bgPhase * 0.75) * 9 - mouseCurX * 16.0,
                h * 0.83 + Math.sin(bgPhase * 0.85) * 10 - mouseCurY * 14.0,
                0.18 + Math.sin(bgPhase * 0.4) * 0.04, 0.90);
        paintFloatingMiniCard(g2,
                w * 0.89 + Math.sin(bgPhase * 0.65) * 10 - mouseCurX * 24.0,
                h * 0.82 + Math.cos(bgPhase * 0.75) * 9 - mouseCurY * 19.0,
                -0.19 + Math.cos(bgPhase * 0.4) * 0.04, 1.08);

        // 7. Drifting luminous particles
        for (int i = 0; i < 14; i++) {
            double px = ((w * (0.07 * i + 0.05) + Math.sin(bgPhase * 0.5 + i) * 28.0 - mouseCurX * 14.0) % w + w) % w;
            double py = ((h * (0.09 * ((i * 5) % 11) + 0.06) + Math.cos(bgPhase * 0.45 + i * 1.3) * 22.0 - mouseCurY * 10.0) % h + h) % h;
            int pAlpha = 45 + (i % 3) * 28;
            int sz = 3 + (i % 3);
            g2.setColor(new Color(147, 197, 253, pAlpha));
            g2.fillOval((int) px, (int) py, sz, sz);
        }
    }

    private static void paintCircuitTrace(
            Graphics2D g2, int x0, int y0, int x1, int y1, int x2, int y2, double phase) {
        g2.setColor(new Color(96, 165, 250, 42));
        g2.setStroke(new BasicStroke(1.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g2.drawLine(x0, y0, x1, y1);
        g2.drawLine(x1, y1, x2, y2);
        g2.fillOval(x1 - 3, y1 - 3, 6, 6);
        g2.drawOval(x2 - 4, y2 - 4, 8, 8);

        double t = (phase % 3.2) / 3.2;
        double px;
        double py;
        if (t < 0.65) {
            double k = t / 0.65;
            px = x0 + (x1 - x0) * k;
            py = y0 + (y1 - y0) * k;
        } else {
            double k = (t - 0.65) / 0.35;
            px = x1 + (x2 - x1) * k;
            py = y1 + (y2 - y1) * k;
        }
        g2.setColor(new Color(56, 189, 248, 90));
        g2.fillOval((int) Math.round(px) - 5, (int) Math.round(py) - 5, 10, 10);
        g2.setColor(new Color(186, 230, 253, 210));
        g2.fillOval((int) Math.round(px) - 2, (int) Math.round(py) - 2, 5, 5);
    }

    private static void paintFloatingMiniCard(
            Graphics2D g2, double centerX, double centerY, double rotation, double scale) {
        Graphics2D cg = (Graphics2D) g2.create();
        cg.translate(centerX, centerY);
        cg.rotate(rotation);
        cg.scale(scale, scale);

        int cw = 128;
        int ch = 80;
        int x = -cw / 2;
        int y = -ch / 2;

        cg.setPaint(new GradientPaint(
                x, y, new Color(30, 64, 175, 58),
                x + cw, y + ch, new Color(56, 189, 248, 30)));
        cg.fillRoundRect(x, y, cw, ch, 12, 12);

        cg.setColor(new Color(147, 197, 253, 72));
        cg.setStroke(new BasicStroke(1.1f));
        cg.drawRoundRect(x, y, cw, ch, 12, 12);

        // Mini gold/amber chip
        cg.setColor(new Color(250, 204, 21, 130));
        cg.fillRoundRect(x + 12, y + 18, 20, 14, 4, 4);

        // Mini contactless waves
        cg.setColor(new Color(186, 230, 253, 125));
        cg.setStroke(new BasicStroke(1.3f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        for (int i = 0; i < 3; i++) {
            int r = 4 + i * 4;
            cg.draw(new Arc2D.Double(x + cw - 20 - r, y + 24 - r, r * 2, r * 2, -40, 80, Arc2D.OPEN));
        }

        // Subtle card text bars
        cg.setColor(new Color(255, 255, 255, 45));
        cg.fillRoundRect(x + 12, y + 48, 66, 6, 3, 3);
        cg.fillRoundRect(x + 12, y + 59, 44, 5, 3, 3);
        cg.dispose();
    }

    @Override
    protected void paintChildren(Graphics g) {
        if (introProgress >= 1.0) {
            super.paintChildren(g);
            return;
        }
        if (introProgress < SPIN_PHASE_END) {
            return;
        }
        double burst = (introProgress - SPIN_PHASE_END) / (1.0 - SPIN_PHASE_END);
        double eased = 1.0 - Math.pow(1.0 - burst, 3.0);
        float alpha = (float) Math.min(1.0, Math.max(0.0, eased));
        double scale = 0.88 + 0.12 * eased;

        Graphics2D g2 = (Graphics2D) g.create();
        g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        Composite oldComp = g2.getComposite();
        g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, alpha));

        double cx = getWidth() / 2.0;
        double cy = getHeight() / 2.0;
        g2.translate(cx, cy);
        g2.scale(scale, scale);
        g2.translate(-cx, -cy);

        super.paintChildren(g2);
        g2.setComposite(oldComp);
        g2.dispose();
    }

    private void paintSpinningCard(Graphics2D g2, int cx, int cy, double phase, float alpha) {
        Composite prev = g2.getComposite();
        g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, alpha));

        int w = 270;
        int h = 166;
        double angle = phase * 3.0 * Math.PI; // 1.5 full 360 spins -> finishes cleanly face-on
        double scaleX = Math.max(0.04, Math.abs(Math.cos(angle)));
        int bobY = (int) Math.round(Math.sin(phase * Math.PI * 2.0) * 6.0);
        boolean backFace = Math.cos(angle) < 0;

        int x = cx - w / 2;
        int y = cy - h / 2 + bobY;

        Graphics2D cg = (Graphics2D) g2.create();
        cg.translate(cx, 0);
        cg.scale(scaleX, 1.0);
        cg.translate(-cx, 0);

        cg.setColor(new Color(15, 23, 42, 42));
        cg.fillRoundRect(x + 3, y + 6, w, h, 20, 20);

        cg.setPaint(new GradientPaint(
                x, y, new Color(15, 23, 42),
                x + w, y + h, backFace ? new Color(30, 41, 59) : new Color(29, 78, 216)));
        cg.fillRoundRect(x, y, w, h, 20, 20);

        cg.setColor(new Color(147, 197, 253, 120));
        cg.setStroke(new BasicStroke(1.2f));
        cg.drawRoundRect(x, y, w, h, 20, 20);

        Font base = getFont() != null ? getFont() : UiTheme.resolveCrispFont(12);
        if (backFace) {
            cg.setColor(new Color(2, 6, 23));
            cg.fillRect(x + 1, y + 20, w - 2, 24);
            cg.setColor(new Color(241, 245, 249));
            cg.fillRoundRect(x + 16, y + 54, w - 90, 20, 4, 4);
            cg.setColor(Color.WHITE);
            cg.fillRoundRect(x + w - 58, y + 92, 42, 42, 6, 6);
            cg.setColor(new Color(147, 197, 253));
            cg.setFont(base.deriveFont(Font.BOLD, 10f));
            cg.drawString("JAVA CARD · AES-GCM / RSA", x + 16, y + 114);
        } else {
            cg.setColor(new Color(226, 232, 240));
            cg.setFont(base.deriveFont(Font.BOLD, 10f));
            cg.drawString("SMART EMPLOYEE CARD · NHÓM 11", x + 16, y + 22);

            // Gold chip
            cg.setPaint(new GradientPaint(x + 18, y + 40, new Color(253, 224, 71),
                    x + 54, y + 66, new Color(202, 138, 4)));
            cg.fillRoundRect(x + 18, y + 40, 36, 26, 6, 6);

            // Contactless NFC waves
            cg.setColor(new Color(147, 197, 253));
            cg.setStroke(new BasicStroke(1.8f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            for (int i = 0; i < 3; i++) {
                int r = 5 + i * 5;
                cg.draw(new Arc2D.Double(x + w - 34 - r, y + 24 - r, r * 2, r * 2, -40, 80, Arc2D.OPEN));
            }

            cg.setColor(Color.WHITE);
            cg.setFont(base.deriveFont(Font.BOLD, 15f));
            cg.drawString("SmartCard HR", x + 18, y + 110);
            cg.setColor(new Color(191, 219, 254));
            cg.setFont(base.deriveFont(Font.PLAIN, 11f));
            cg.drawString("Đang khởi tạo giao diện thẻ thông minh...", x + 18, y + 132);
        }

        cg.dispose();
        g2.setComposite(prev);
    }

    private static void paintRadialNfcBurst(Graphics2D g2, int cx, int cy, double burst) {
        double eased = 1.0 - Math.pow(1.0 - burst, 2.5);
        int ringCount = 3;
        for (int i = 0; i < ringCount; i++) {
            double local = Math.max(0.0, Math.min(1.0, eased * 1.25 - i * 0.14));
            if (local <= 0.0) {
                continue;
            }
            int radius = (int) Math.round(45 + local * 380);
            int alpha = (int) Math.round((1.0 - local) * 155.0);
            if (alpha <= 2) {
                continue;
            }
            g2.setColor(new Color(59, 130, 246, alpha));
            g2.setStroke(new BasicStroke((float) (3.0 - 2.0 * local)));
            g2.drawOval(cx - radius, cy - radius, radius * 2, radius * 2);
        }

        // Radial light particles expanding outward
        int particles = 16;
        int pAlpha = (int) Math.round(Math.max(0.0, 1.0 - eased) * 200.0);
        if (pAlpha > 2) {
            for (int i = 0; i < particles; i++) {
                double theta = (Math.PI * 2.0 * i) / particles + burst * 0.35;
                double dist = 50 + eased * 320;
                int px = (int) Math.round(cx + Math.cos(theta) * dist);
                int py = (int) Math.round(cy + Math.sin(theta) * dist);
                int size = (i % 2 == 0) ? 7 : 5;
                g2.setColor(i % 2 == 0
                        ? new Color(37, 99, 235, pAlpha)
                        : new Color(56, 189, 248, pAlpha));
                g2.fillOval(px - size / 2, py - size / 2, size, size);
            }
        }
    }

    private void paintIntroHint(Graphics2D g2, int cx, int y) {
        Font f = (getFont() != null ? getFont() : UiTheme.resolveCrispFont(12)).deriveFont(Font.PLAIN, 12f);
        g2.setFont(f);
        g2.setColor(new Color(191, 219, 254));
        String msg = "Nhấn chuột vào màn hình để bỏ qua hiệu ứng";
        FontMetrics fm = g2.getFontMetrics();
        g2.drawString(msg, cx - fm.stringWidth(msg) / 2, y);
    }

    private JPanel buildBrandPane() {
        JPanel brand = new JPanel(new BorderLayout(0, 18)) {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setPaint(new GradientPaint(
                        0, 0, new Color(15, 23, 42),
                        getWidth(), getHeight(), new Color(30, 58, 138)));
                g2.fillRoundRect(0, 0, getWidth(), getHeight(), 18, 18);
                g2.fillRect(getWidth() - 18, 0, 18, getHeight());

                g2.setColor(new Color(255, 255, 255, 16));
                g2.fillOval(-50, -40, 200, 200);
                g2.fillOval(getWidth() - 130, getHeight() - 130, 210, 210);

                // Stylized smart card emblem with subtle pulsing contactless waves
                int cx = 32;
                int cy = 32;
                g2.setColor(new Color(255, 255, 255, 28));
                g2.fillRoundRect(cx, cy, 88, 56, 12, 12);
                g2.setColor(new Color(255, 255, 255, 100));
                g2.setStroke(new BasicStroke(1.2f));
                g2.drawRoundRect(cx, cy, 88, 56, 12, 12);

                g2.setColor(new Color(250, 204, 21));
                g2.fillRoundRect(cx + 12, cy + 17, 22, 16, 4, 4);

                g2.setStroke(new BasicStroke(1.8f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                for (int i = 0; i < 3; i++) {
                    double wavePulse = 0.55 + 0.45 * Math.sin(emblemPhase - i * 0.8);
                    int alpha = (int) Math.round(wavePulse * 235);
                    g2.setColor(new Color(147, 197, 253, alpha));
                    int r = 4 + i * 4;
                    g2.draw(new Arc2D.Double(cx + 66 - r, cy + 25 - r, r * 2, r * 2, -40, 80, Arc2D.OPEN));
                }
                g2.dispose();
            }
        };
        brand.setOpaque(false);
        brand.setBorder(BorderFactory.createEmptyBorder(104, 28, 26, 22));

        JPanel titles = new JPanel(new BorderLayout(0, 6));
        titles.setOpaque(false);

        JLabel appTitle = new JLabel("SmartCard HR");
        appTitle.setFont(appTitle.getFont().deriveFont(Font.BOLD, 26f));
        appTitle.setForeground(Color.WHITE);

        JLabel appSub = new JLabel("<html>Hệ thống Thẻ Nhân Viên &amp;<br>Chấm Công Thông Minh</html>");
        appSub.setFont(appSub.getFont().deriveFont(Font.PLAIN, 13.5f));
        appSub.setForeground(new Color(191, 219, 254));

        titles.add(appTitle, BorderLayout.NORTH);
        titles.add(appSub, BorderLayout.SOUTH);
        brand.add(titles, BorderLayout.NORTH);

        JPanel features = new JPanel(new java.awt.GridLayout(3, 1, 0, 14));
        features.setOpaque(false);
        features.add(createFeatureRow("Xác thực thẻ Java Card", "Quản lý vòng đời thẻ & mã PIN an toàn"));
        features.add(createFeatureRow("Chấm công & Ra vào", "Theo dõi ca làm & phân quyền khu vực"));
        features.add(createFeatureRow("Bảo mật AES-GCM & RSA", "Chống giả mạo thẻ bằng chữ ký số"));

        JPanel featuresWrap = new JPanel(new BorderLayout());
        featuresWrap.setOpaque(false);
        featuresWrap.setBorder(BorderFactory.createEmptyBorder(6, 0, 0, 0));
        featuresWrap.add(features, BorderLayout.NORTH);
        brand.add(featuresWrap, BorderLayout.CENTER);

        JLabel footer = new JLabel("Nhóm 11 · Java Card Smart Card System");
        footer.setFont(footer.getFont().deriveFont(Font.PLAIN, 11.5f));
        footer.setForeground(new Color(148, 163, 184));
        brand.add(footer, BorderLayout.SOUTH);

        return brand;
    }

    private static JPanel createFeatureRow(String title, String desc) {
        JPanel row = new JPanel(new BorderLayout(10, 0));
        row.setOpaque(false);

        JLabel dot = new JLabel("●");
        dot.setForeground(new Color(96, 165, 250));
        dot.setFont(dot.getFont().deriveFont(11f));
        dot.setVerticalAlignment(SwingConstants.TOP);

        JPanel text = new JPanel(new java.awt.GridLayout(2, 1, 0, 2));
        text.setOpaque(false);
        JLabel t = new JLabel(title);
        t.setForeground(Color.WHITE);
        t.setFont(t.getFont().deriveFont(Font.BOLD, 13f));
        JLabel d = new JLabel(desc);
        d.setForeground(new Color(203, 213, 225));
        d.setFont(d.getFont().deriveFont(Font.PLAIN, 11.5f));
        text.add(t);
        text.add(d);

        row.add(dot, BorderLayout.WEST);
        row.add(text, BorderLayout.CENTER);
        return row;
    }

    private JPanel buildFormPane() {
        JPanel container = new JPanel(new BorderLayout(0, 16));
        container.setOpaque(false);
        container.setBorder(BorderFactory.createEmptyBorder(34, 38, 30, 38));

        JPanel header = new JPanel(new BorderLayout(0, 6));
        header.setOpaque(false);
        Font baseFont = headingLabel.getFont();
        headingLabel.setFont(baseFont.deriveFont(Font.BOLD, 21f));
        headingLabel.setForeground(UiTheme.TEXT_PRIMARY);
        subtitleLabel.setFont(baseFont.deriveFont(Font.PLAIN, 13f));
        subtitleLabel.setForeground(UiTheme.TEXT_SECONDARY);
        header.add(headingLabel, BorderLayout.NORTH);
        header.add(subtitleLabel, BorderLayout.SOUTH);

        JPanel form = new JPanel(new GridBagLayout());
        form.setOpaque(false);
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.gridx = 0;
        gbc.weightx = 1.0;
        gbc.fill = GridBagConstraints.HORIZONTAL;
        gbc.anchor = GridBagConstraints.WEST;

        JLabel userLabel = new JLabel("Tên tài khoản");
        userLabel.setFont(userLabel.getFont().deriveFont(Font.BOLD, 12.5f));
        userLabel.setForeground(UiTheme.TEXT_PRIMARY);

        JLabel passLabel = new JLabel("Mật khẩu");
        passLabel.setFont(passLabel.getFont().deriveFont(Font.BOLD, 12.5f));
        passLabel.setForeground(UiTheme.TEXT_PRIMARY);

        usernameField.setPreferredSize(new Dimension(280, 38));
        usernameField.putClientProperty("JTextField.placeholderText", "Nhập tên đăng nhập...");
        passwordField.setPreferredSize(new Dimension(280, 38));
        passwordField.putClientProperty("JTextField.placeholderText", "Nhập mật khẩu...");
        passwordField.putClientProperty("FlatLaf.style", "showRevealButton: true");

        gbc.gridy = 0;
        gbc.insets = new Insets(4, 0, 4, 0);
        form.add(userLabel, gbc);

        gbc.gridy = 1;
        gbc.insets = new Insets(0, 0, 12, 0);
        form.add(usernameField, gbc);

        gbc.gridy = 2;
        gbc.insets = new Insets(0, 0, 4, 0);
        form.add(passLabel, gbc);

        gbc.gridy = 3;
        gbc.insets = new Insets(0, 0, 18, 0);
        form.add(passwordField, gbc);

        UiTheme.stylePrimaryButton(submitButton);
        submitButton.setPreferredSize(new Dimension(280, 42));
        submitButton.setFont(submitButton.getFont().deriveFont(Font.BOLD, 14f));
        submitButton.addActionListener(e -> submit());
        usernameField.addActionListener(e -> passwordField.requestFocusInWindow());
        passwordField.addActionListener(e -> submit());

        gbc.gridy = 4;
        gbc.insets = new Insets(4, 0, 4, 0);
        form.add(submitButton, gbc);

        statusLabel.setOpaque(true);
        statusLabel.setFont(statusLabel.getFont().deriveFont(Font.PLAIN, 12.5f));

        container.add(header, BorderLayout.NORTH);
        container.add(form, BorderLayout.CENTER);
        container.add(statusLabel, BorderLayout.SOUTH);
        return container;
    }

    private void submit() {
        boolean setup = accounts.needsSetup();
        String user = usernameField.getText();
        char[] pass = passwordField.getPassword();
        try {
            if (setup) {
                accounts.setup(user, pass);
                refreshMode();
                UiTheme.setBanner(statusLabel, true, "Đã tạo quản trị viên thành công. Vui lòng đăng nhập.");
            } else if (accounts.login(user, pass)) {
                usernameField.setText("");
                onAuthenticated.run();
            } else {
                UiTheme.setBanner(statusLabel, false, "Sai tài khoản hoặc mật khẩu.");
            }
        } catch (Exception ex) {
            UiTheme.setBanner(statusLabel, false, ex.getMessage());
        } finally {
            Arrays.fill(pass, '\0');
            passwordField.setText("");
            revalidate();
            repaint();
        }
    }

    private static final class ReplayGlassButton extends JButton {
        private boolean hovered = false;

        ReplayGlassButton(String text) {
            super(text, UiTheme.createFlipIcon(new Color(191, 219, 254)));
            setIconTextGap(7);
            setFont(getFont().deriveFont(Font.BOLD, 12f));
            setForeground(new Color(191, 219, 254));
            setOpaque(false);
            setContentAreaFilled(false);
            setBorderPainted(false);
            setFocusPainted(false);
            setBorder(BorderFactory.createEmptyBorder(7, 16, 7, 16));
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            addMouseListener(new MouseAdapter() {
                @Override
                public void mouseEntered(MouseEvent e) {
                    hovered = true;
                    setForeground(Color.WHITE);
                    setIcon(UiTheme.createFlipIcon(Color.WHITE));
                    repaint();
                }

                @Override
                public void mouseExited(MouseEvent e) {
                    hovered = false;
                    setForeground(new Color(191, 219, 254));
                    setIcon(UiTheme.createFlipIcon(new Color(191, 219, 254)));
                    repaint();
                }
            });
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int w = getWidth();
            int h = getHeight();
            int arc = h - 1;
            g2.setColor(hovered ? new Color(37, 99, 235, 110) : new Color(15, 23, 42, 130));
            g2.fillRoundRect(0, 0, w - 1, h - 1, arc, arc);
            g2.setColor(hovered ? new Color(147, 197, 253, 185) : new Color(147, 197, 253, 95));
            g2.drawRoundRect(0, 0, w - 1, h - 1, arc, arc);
            g2.dispose();
            super.paintComponent(g);
        }
    }
}
