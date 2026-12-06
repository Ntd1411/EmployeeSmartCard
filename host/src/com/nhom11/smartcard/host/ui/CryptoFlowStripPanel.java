package com.nhom11.smartcard.host.ui;

import com.nhom11.smartcard.host.service.CardCryptoService;
import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.HierarchyEvent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.Timer;

/**
 * 4-stage visual cryptographic pipeline strip showing PIN -> DEK -> AES-128 -> RSA-1024 verification progress.
 */
final class CryptoFlowStripPanel extends JPanel {

    enum StageState {
        IDLE,
        RUNNING,
        OK,
        FAIL
    }

    private static final String[] TITLES = {
            "1. Xác thực PIN",
            "2. Mở khóa DEK",
            "3. Giải mã AES-128",
            "4. Ký RSA-1024"
    };

    private static final String[] SUBS = {
            "0x20 · VERIFY",
            "KEK -> Session Key",
            "CBC Hồ sơ · CTR Ảnh",
            "0x72 · Challenge"
    };

    private final StageState[] states = {
            StageState.IDLE, StageState.IDLE, StageState.IDLE, StageState.IDLE
    };
    private final StageState[] targetStates = {
            StageState.IDLE, StageState.IDLE, StageState.IDLE, StageState.IDLE
    };
    private final JLabel noteLabel;
    private Timer animTimer;
    private int animStep = 0;

    CryptoFlowStripPanel() {
        super(new BorderLayout(0, 4));
        setOpaque(false);
        setPreferredSize(new Dimension(520, 96));
        setMinimumSize(new Dimension(320, 90));

        JPanel canvas = new JPanel() {
            @Override
            protected void paintComponent(Graphics g) {
                super.paintComponent(g);
                paintPipeline((Graphics2D) g);
            }
        };
        canvas.setOpaque(false);
        canvas.setPreferredSize(new Dimension(520, 68));

        noteLabel = new JLabel("Chuỗi xác thực 4 bước: PIN -> KEK/DEK -> AES-128 -> RSA-1024 Challenge");
        noteLabel.setFont(UiTheme.resolveCrispFont(11.5f > 11 ? 11 : 11).deriveFont(Font.PLAIN, 11.5f));
        noteLabel.setForeground(UiTheme.TEXT_SECONDARY);

        add(canvas, BorderLayout.CENTER);
        add(noteLabel, BorderLayout.SOUTH);

        addHierarchyListener(e -> {
            if ((e.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) != 0 && !isShowing() && animTimer != null) {
                animTimer.stop();
            }
        });
    }

    void reset() {
        stopTimer();
        for (int i = 0; i < 4; i++) {
            states[i] = StageState.IDLE;
            targetStates[i] = StageState.IDLE;
        }
        noteLabel.setForeground(UiTheme.TEXT_SECONDARY);
        noteLabel.setText("Chuỗi xác thực 4 bước: PIN -> KEK/DEK -> AES-128 -> RSA-1024 Challenge");
        repaint();
    }

    void setStageStates(StageState s0, StageState s1, StageState s2, StageState s3, String footerNote) {
        stopTimer();
        states[0] = s0;
        states[1] = s1;
        states[2] = s2;
        states[3] = s3;
        System.arraycopy(states, 0, targetStates, 0, 4);
        updateFooter(footerNote);
        repaint();
    }

    void animateFromResult(CardCryptoService.CryptoVerificationResult res) {
        if (res == null) {
            reset();
            return;
        }
        StageState s0;
        StageState s1;
        StageState s2;
        StageState s3;
        if (res.isSuccess()) {
            s0 = StageState.OK;
            s1 = StageState.OK;
            s2 = StageState.OK;
            s3 = StageState.OK;
        } else if (res.isForgeryDetected()) {
            String msg = res.getMessage() == null ? "" : res.getMessage().toLowerCase(java.util.Locale.ROOT);
            s0 = StageState.OK;
            s1 = StageState.OK;
            if (msg.contains("aes") || msg.contains("gcm") || msg.contains("tráo") || msg.contains("bản mã")) {
                s2 = StageState.FAIL;
                s3 = StageState.IDLE;
            } else {
                s2 = StageState.OK;
                s3 = StageState.FAIL;
            }
        } else {
            s0 = StageState.FAIL;
            s1 = StageState.IDLE;
            s2 = StageState.IDLE;
            s3 = StageState.IDLE;
        }

        targetStates[0] = s0;
        targetStates[1] = s1;
        targetStates[2] = s2;
        targetStates[3] = s3;

        String summary = res.isSuccess()
                ? "Hoàn tất 4/4 bước (" + (res.isVerifiedOnChip() ? "trực tiếp trên chip JCSL" : "thẻ ảo nội bộ") + "): PIN, DEK, AES-128 và RSA khớp."
                : "Phát hiện lỗi ở chuỗi xác thực: " + (res.getMessage() == null ? "Kiểm tra lại thẻ." : res.getMessage());
        updateFooter(summary);

        if (!isShowing()) {
            System.arraycopy(targetStates, 0, states, 0, 4);
            repaint();
            return;
        }

        stopTimer();
        for (int i = 0; i < 4; i++) {
            states[i] = StageState.IDLE;
        }
        animStep = 0;
        states[0] = StageState.RUNNING;
        repaint();

        animTimer = new Timer(95, e -> {
            if (!isShowing()) {
                stopTimer();
                System.arraycopy(targetStates, 0, states, 0, 4);
                return;
            }
            if (animStep < 4) {
                states[animStep] = targetStates[animStep];
                animStep++;
                if (animStep < 4 && targetStates[animStep] != StageState.IDLE) {
                    states[animStep] = StageState.RUNNING;
                }
                repaint();
            } else {
                stopTimer();
            }
        });
        animTimer.setRepeats(true);
        animTimer.start();
    }

    private void updateFooter(String footerNote) {
        boolean anyFail = false;
        boolean allOk = true;
        for (StageState st : targetStates) {
            if (st == StageState.FAIL) {
                anyFail = true;
            }
            if (st != StageState.OK) {
                allOk = false;
            }
        }
        if (anyFail) {
            noteLabel.setForeground(UiTheme.DANGER);
        } else if (allOk) {
            noteLabel.setForeground(UiTheme.SUCCESS);
        } else {
            noteLabel.setForeground(UiTheme.TEXT_SECONDARY);
        }
        if (footerNote != null && !footerNote.isBlank()) {
            noteLabel.setText(footerNote);
        }
    }

    private void stopTimer() {
        if (animTimer != null) {
            animTimer.stop();
        }
    }

    private void paintPipeline(Graphics2D g2Raw) {
        Graphics2D g2 = (Graphics2D) g2Raw.create();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

        int w = getWidth();
        int h = 64;
        int gap = 16;
        int nodeW = Math.max(76, (w - gap * 3 - 4) / 4);
        int nodeH = h - 4;
        int startX = 2;
        int y = 2;

        Font titleFont = UiTheme.resolveCrispFont(12).deriveFont(Font.BOLD, 12f);
        Font subFont = UiTheme.resolveCrispFont(11).deriveFont(Font.PLAIN, 10.5f);

        for (int i = 0; i < 4; i++) {
            int x = startX + i * (nodeW + gap);
            StageState st = states[i];

            Color fill;
            Color border;
            Color fg;
            Color badgeColor;
            String badgeText;
            switch (st) {
                case OK -> {
                    fill = UiTheme.COLOR_ALLOW_BG;
                    border = UiTheme.SUCCESS;
                    fg = UiTheme.COLOR_ALLOW_FG;
                    badgeColor = UiTheme.SUCCESS;
                    badgeText = "OK";
                }
                case FAIL -> {
                    fill = UiTheme.COLOR_DENY_BG;
                    border = UiTheme.DANGER;
                    fg = UiTheme.COLOR_DENY_FG;
                    badgeColor = UiTheme.DANGER;
                    badgeText = "FAIL";
                }
                case RUNNING -> {
                    fill = UiTheme.COLOR_INFO_BG;
                    border = UiTheme.PRIMARY;
                    fg = UiTheme.COLOR_INFO_FG;
                    badgeColor = UiTheme.PRIMARY;
                    badgeText = "...";
                }
                default -> {
                    fill = UiTheme.ZEBRA_ROW;
                    border = UiTheme.CARD_BORDER;
                    fg = UiTheme.TEXT_SECONDARY;
                    badgeColor = UiTheme.TEXT_SECONDARY;
                    badgeText = "--";
                }
            }

            if (i < 3) {
                int ax1 = x + nodeW + 2;
                int ax2 = x + nodeW + gap - 2;
                int ay = y + nodeH / 2;
                Color lineCol = st == StageState.OK ? UiTheme.SUCCESS
                        : (st == StageState.FAIL ? UiTheme.DANGER : UiTheme.CARD_BORDER);
                g2.setColor(lineCol);
                g2.setStroke(new BasicStroke(2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g2.drawLine(ax1, ay, ax2, ay);
                g2.drawLine(ax2 - 4, ay - 4, ax2, ay);
                g2.drawLine(ax2 - 4, ay + 4, ax2, ay);
            }

            g2.setColor(fill);
            g2.fillRoundRect(x, y, nodeW, nodeH, 12, 12);
            g2.setColor(border);
            g2.setStroke(new BasicStroke(st == StageState.IDLE ? 1.1f : 1.7f));
            g2.drawRoundRect(x, y, nodeW, nodeH, 12, 12);

            g2.setColor(badgeColor);
            g2.fillRoundRect(x + 8, y + 8, 32, 16, 8, 8);
            g2.setFont(subFont.deriveFont(Font.BOLD, 9.5f));
            FontMetrics bfm = g2.getFontMetrics();
            int bw = bfm.stringWidth(badgeText);
            g2.setColor(Color.WHITE);
            g2.drawString(badgeText, x + 8 + (32 - bw) / 2, y + 19);

            g2.setFont(titleFont);
            g2.setColor(st == StageState.IDLE ? UiTheme.TEXT_PRIMARY : fg);
            String title = clipToWidth(TITLES[i], g2.getFontMetrics(), nodeW - 16);
            g2.drawString(title, x + 8, y + 39);

            g2.setFont(subFont);
            g2.setColor(st == StageState.IDLE ? UiTheme.TEXT_SECONDARY : fg);
            String sub = clipToWidth(SUBS[i], g2.getFontMetrics(), nodeW - 16);
            g2.drawString(sub, x + 8, y + 53);
        }

        g2.dispose();
    }

    private static String clipToWidth(String text, FontMetrics fm, int maxW) {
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
