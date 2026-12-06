package com.nhom11.smartcard.host.ui;

import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Window;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.HierarchyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JLayeredPane;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import javax.swing.Timer;

/**
 * Non-blocking slide/fade toast notifications stacked in the bottom-right corner of the active window.
 */
final class ToastManager {

    enum Type {
        SUCCESS,
        ERROR,
        WARNING,
        INFO
    }

    private static final int TOAST_WIDTH = 340;
    private static final int MARGIN = 18;
    private static final int GAP = 10;
    private static final int MAX_VISIBLE = 4;
    private static final long AUTO_HIDE_MS = 3200L;

    private static final List<ToastCard> ACTIVE_TOASTS = new ArrayList<>();
    private static JFrame installedFrame;
    private static JPanel containerLayer;

    private ToastManager() {
    }

    static void install(JFrame frame) {
        if (frame == null) {
            return;
        }
        installedFrame = frame;
        JLayeredPane layered = frame.getLayeredPane();
        if (layered == null) {
            return;
        }
        if (containerLayer != null && containerLayer.getParent() != null) {
            containerLayer.getParent().remove(containerLayer);
        }
        containerLayer = new JPanel(null);
        containerLayer.setOpaque(false);
        containerLayer.setBounds(0, 0, Math.max(1, layered.getWidth()), Math.max(1, layered.getHeight()));
        layered.add(containerLayer, JLayeredPane.POPUP_LAYER);

        frame.addComponentListener(new ComponentAdapter() {
            @Override
            public void componentResized(ComponentEvent e) {
                syncContainerBounds();
                relayoutToasts();
            }
        });
    }

    static void show(Component anchor, Type type, String title, String message) {
        Runnable task = () -> showOnEdt(anchor, type == null ? Type.INFO : type, title, message);
        if (SwingUtilities.isEventDispatchThread()) {
            task.run();
        } else {
            SwingUtilities.invokeLater(task);
        }
    }

    private static void showOnEdt(Component anchor, Type type, String title, String message) {
        JFrame targetFrame = resolveFrame(anchor);
        if (targetFrame == null || !targetFrame.isShowing()) {
            return;
        }
        if (installedFrame != targetFrame || containerLayer == null || containerLayer.getParent() == null) {
            install(targetFrame);
        }
        if (containerLayer == null) {
            return;
        }
        syncContainerBounds();

        while (ACTIVE_TOASTS.size() >= MAX_VISIBLE) {
            ToastCard oldest = ACTIVE_TOASTS.remove(0);
            oldest.stopImmediately();
            containerLayer.remove(oldest);
        }

        ToastCard card = new ToastCard(type, title, message);
        ACTIVE_TOASTS.add(card);
        containerLayer.add(card);
        relayoutToasts();
        card.startLifecycle(() -> {
            ACTIVE_TOASTS.remove(card);
            containerLayer.remove(card);
            relayoutToasts();
            containerLayer.repaint();
        });
    }

    private static JFrame resolveFrame(Component anchor) {
        if (anchor != null) {
            Window w = SwingUtilities.getWindowAncestor(anchor);
            if (w instanceof JFrame f) {
                return f;
            }
        }
        return installedFrame;
    }

    private static void syncContainerBounds() {
        if (installedFrame == null || containerLayer == null) {
            return;
        }
        JLayeredPane layered = installedFrame.getLayeredPane();
        if (layered != null) {
            containerLayer.setBounds(0, 0, Math.max(1, layered.getWidth()), Math.max(1, layered.getHeight()));
        }
    }

    private static void relayoutToasts() {
        if (containerLayer == null) {
            return;
        }
        int areaW = containerLayer.getWidth();
        int areaH = containerLayer.getHeight();
        int yCursor = areaH - MARGIN;
        for (int i = ACTIVE_TOASTS.size() - 1; i >= 0; i--) {
            ToastCard card = ACTIVE_TOASTS.get(i);
            Dimension pref = card.getPreferredSize();
            int h = Math.max(64, pref.height);
            yCursor -= h;
            int x = Math.max(MARGIN, areaW - TOAST_WIDTH - MARGIN);
            card.setTargetY(yCursor);
            card.setBounds(x, yCursor + Math.round(card.slideOffset), TOAST_WIDTH, h);
            yCursor -= GAP;
        }
        containerLayer.revalidate();
        containerLayer.repaint();
    }

    private static final class ToastCard extends JPanel {

        private final Type type;
        private float alpha = 0f;
        private float slideOffset = 18f;
        private float progress = 1f;
        private boolean closing = false;
        private int targetY = 0;
        private long openedAtMs = 0L;
        private Timer animTimer;
        private Runnable onDone;

        ToastCard(Type type, String title, String message) {
            super(new BorderLayout(10, 4));
            this.type = type;
            setOpaque(false);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            setBorder(BorderFactory.createEmptyBorder(11, 16, 13, 14));

            String safeTitle = title == null ? "" : title.trim();
            String safeMsg = message == null ? "" : message.trim();

            JPanel textStack = new JPanel(new BorderLayout(0, 2));
            textStack.setOpaque(false);

            JLabel titleLbl = new JLabel(safeTitle.isEmpty() ? defaultTitle(type) : safeTitle);
            titleLbl.setFont(UiTheme.resolveCrispFont(13).deriveFont(Font.BOLD));
            titleLbl.setForeground(UiTheme.TEXT_PRIMARY);
            textStack.add(titleLbl, BorderLayout.NORTH);

            if (!safeMsg.isEmpty()) {
                JLabel msgLbl = new JLabel("<html><div style='width:250px;'>"
                        + escapeHtml(safeMsg) + "</div></html>");
                msgLbl.setFont(UiTheme.resolveCrispFont(12));
                msgLbl.setForeground(UiTheme.TEXT_SECONDARY);
                textStack.add(msgLbl, BorderLayout.CENTER);
            }

            JLabel closeHint = new JLabel("x");
            closeHint.setFont(UiTheme.resolveCrispFont(12).deriveFont(Font.BOLD));
            closeHint.setForeground(UiTheme.TEXT_SECONDARY);
            closeHint.setBorder(BorderFactory.createEmptyBorder(0, 4, 0, 0));

            add(textStack, BorderLayout.CENTER);
            add(closeHint, BorderLayout.EAST);

            addMouseListener(new MouseAdapter() {
                @Override
                public void mouseClicked(MouseEvent e) {
                    beginClose();
                }
            });

            addHierarchyListener(e -> {
                if ((e.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) != 0 && !isShowing()) {
                    stopImmediately();
                }
            });
        }

        void setTargetY(int targetY) {
            this.targetY = targetY;
        }

        void startLifecycle(Runnable onDone) {
            this.onDone = onDone;
            this.openedAtMs = System.currentTimeMillis();
            animTimer = new Timer(16, e -> tick());
            animTimer.setRepeats(true);
            animTimer.start();
        }

        void beginClose() {
            closing = true;
        }

        void stopImmediately() {
            if (animTimer != null) {
                animTimer.stop();
            }
        }

        private void tick() {
            if (!isShowing()) {
                stopImmediately();
                return;
            }
            if (!closing) {
                alpha = Math.min(1f, alpha + 0.14f);
                slideOffset = slideOffset * 0.72f;
                if (slideOffset < 0.5f) {
                    slideOffset = 0f;
                }
                long elapsed = System.currentTimeMillis() - openedAtMs;
                progress = Math.max(0f, 1f - (elapsed / (float) AUTO_HIDE_MS));
                if (elapsed >= AUTO_HIDE_MS) {
                    closing = true;
                }
            } else {
                alpha = Math.max(0f, alpha - 0.12f);
                slideOffset += 1.6f;
                if (alpha <= 0.02f) {
                    stopImmediately();
                    if (onDone != null) {
                        onDone.run();
                    }
                    return;
                }
            }
            setLocation(getX(), targetY + Math.round(slideOffset));
            repaint();
        }

        @Override
        public Dimension getPreferredSize() {
            Dimension d = super.getPreferredSize();
            return new Dimension(TOAST_WIDTH, Math.max(62, d.height));
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, Math.max(0.05f, alpha)));

            int w = getWidth();
            int h = getHeight();
            Color accent = accentFor(type);

            g2.setColor(new Color(15, 23, 42, UiTheme.isDarkMode() ? 110 : 32));
            g2.fillRoundRect(2, 3, w - 4, h - 4, 14, 14);

            g2.setColor(UiTheme.CARD_BG);
            g2.fillRoundRect(0, 0, w - 2, h - 2, 14, 14);

            g2.setColor(UiTheme.CARD_BORDER);
            g2.setStroke(new BasicStroke(1f));
            g2.drawRoundRect(0, 0, w - 2, h - 2, 14, 14);

            g2.setColor(accent);
            g2.fillRoundRect(0, 8, 5, Math.max(14, h - 18), 4, 4);

            int barW = Math.max(0, Math.round((w - 24) * progress));
            if (barW > 0) {
                g2.setColor(new Color(accent.getRed(), accent.getGreen(), accent.getBlue(), 160));
                g2.fillRoundRect(12, h - 6, barW, 3, 3, 3);
            }

            g2.dispose();
        }

        private static Color accentFor(Type type) {
            return switch (type) {
                case SUCCESS -> UiTheme.SUCCESS;
                case ERROR -> UiTheme.DANGER;
                case WARNING -> UiTheme.WARNING;
                case INFO -> UiTheme.PRIMARY;
            };
        }

        private static String defaultTitle(Type type) {
            return switch (type) {
                case SUCCESS -> "Thành công";
                case ERROR -> "Có lỗi xảy ra";
                case WARNING -> "Cảnh báo";
                case INFO -> "Thông báo";
            };
        }

        private static String escapeHtml(String s) {
            return s.replace("&", "&amp;")
                    .replace("<", "&lt;")
                    .replace(">", "&gt;");
        }
    }
}
