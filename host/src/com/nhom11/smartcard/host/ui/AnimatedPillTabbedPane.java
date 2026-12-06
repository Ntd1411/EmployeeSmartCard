package com.nhom11.smartcard.host.ui;

import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.JPanel;
import javax.swing.Timer;

/**
 * Modern animated pill-style tabbed container with smooth sliding active pill and hover transitions.
 */
public final class AnimatedPillTabbedPane extends JPanel {

    private static final int TRACK_H = 44;
    private static final int TRACK_PAD = 4;
    private static final int TAB_GAP = 6;
    private static final int ANIM_TICK_MS = 16;
    private static final double SLIDE_DURATION_MS = 220.0;

    private final List<TabEntry> entries = new ArrayList<>();
    private final List<Runnable> changeListeners = new ArrayList<>();
    private final CardLayout cardLayout = new CardLayout();
    private final JPanel contentPanel = new JPanel(cardLayout);
    private final PillTabBar tabBar = new PillTabBar();

    private int selectedIndex = -1;
    private int hoveredIndex = -1;
    private int cardCounter = 0;

    // Sliding active pill animation state
    private float pillX = TRACK_PAD;
    private float pillW = 0f;
    private float startPillX = TRACK_PAD;
    private float startPillW = 0f;
    private float targetPillX = TRACK_PAD;
    private float targetPillW = 0f;
    private long slideStartMs = 0L;
    private boolean sliding = false;

    private final Timer animTimer;

    public AnimatedPillTabbedPane() {
        setLayout(new BorderLayout(0, 10));
        setOpaque(false);

        JPanel topRow = new JPanel(new BorderLayout());
        topRow.setOpaque(false);
        topRow.setBorder(BorderFactory.createEmptyBorder(2, 2, 0, 2));
        topRow.add(tabBar, BorderLayout.WEST);

        contentPanel.setOpaque(false);
        add(topRow, BorderLayout.NORTH);
        add(contentPanel, BorderLayout.CENTER);

        animTimer = new Timer(ANIM_TICK_MS, e -> onAnimTick());
        animTimer.setRepeats(true);
    }

    public void addTab(String title, Component component) {
        String key = "tab-" + (cardCounter++);
        entries.add(new TabEntry(title, component, key));
        contentPanel.add(component, key);
        if (selectedIndex == -1) {
            selectedIndex = 0;
            cardLayout.show(contentPanel, key);
        }
        tabBar.recomputePreferredSize();
        snapPillToSelected();
        revalidate();
        repaint();
    }

    public void removeAllTabs() {
        entries.clear();
        contentPanel.removeAll();
        selectedIndex = -1;
        hoveredIndex = -1;
        sliding = false;
        pillW = 0f;
        tabBar.recomputePreferredSize();
        revalidate();
        repaint();
    }

    public int getTabCount() {
        return entries.size();
    }

    public int getSelectedIndex() {
        return selectedIndex;
    }

    public Component getSelectedComponent() {
        if (selectedIndex < 0 || selectedIndex >= entries.size()) {
            return null;
        }
        return entries.get(selectedIndex).component;
    }

    public int indexOfComponent(Component component) {
        for (int i = 0; i < entries.size(); i++) {
            if (entries.get(i).component == component) {
                return i;
            }
        }
        return -1;
    }

    public void setSelectedComponent(Component component) {
        int idx = indexOfComponent(component);
        if (idx >= 0) {
            setSelectedIndex(idx);
        }
    }

    public void setSelectedIndex(int idx) {
        if (idx < 0 || idx >= entries.size()) {
            return;
        }
        boolean changed = (this.selectedIndex != idx);
        this.selectedIndex = idx;
        TabEntry target = entries.get(idx);
        cardLayout.show(contentPanel, target.cardKey);

        Rectangle[] bounds = tabBar.computeTabBounds();
        if (idx < bounds.length) {
            if (pillW <= 1f || !isShowing()) {
                pillX = bounds[idx].x;
                pillW = bounds[idx].width;
                targetPillX = pillX;
                targetPillW = pillW;
                sliding = false;
            } else {
                startPillX = pillX;
                startPillW = pillW;
                targetPillX = bounds[idx].x;
                targetPillW = bounds[idx].width;
                slideStartMs = System.currentTimeMillis();
                sliding = true;
                ensureTimerRunning();
            }
        }
        tabBar.repaint();
        if (changed) {
            for (Runnable listener : changeListeners) {
                listener.run();
            }
        }
    }

    public void addChangeListener(Runnable listener) {
        if (listener != null) {
            changeListeners.add(listener);
        }
    }

    private void snapPillToSelected() {
        if (selectedIndex < 0 || selectedIndex >= entries.size()) {
            return;
        }
        Rectangle[] bounds = tabBar.computeTabBounds();
        if (selectedIndex < bounds.length) {
            pillX = bounds[selectedIndex].x;
            pillW = bounds[selectedIndex].width;
            targetPillX = pillX;
            targetPillW = pillW;
        }
    }

    private void ensureTimerRunning() {
        if (!animTimer.isRunning()) {
            animTimer.start();
        }
    }

    private void onAnimTick() {
        boolean needsMore = false;

        if (sliding) {
            double elapsed = System.currentTimeMillis() - slideStartMs;
            double t = Math.min(1.0, elapsed / SLIDE_DURATION_MS);
            double eased = 1.0 - Math.pow(1.0 - t, 3.0);
            pillX = (float) (startPillX + (targetPillX - startPillX) * eased);
            pillW = (float) (startPillW + (targetPillW - startPillW) * eased);
            if (t >= 1.0) {
                pillX = targetPillX;
                pillW = targetPillW;
                sliding = false;
            } else {
                needsMore = true;
            }
        }

        for (int i = 0; i < entries.size(); i++) {
            TabEntry entry = entries.get(i);
            float targetHover = (i == hoveredIndex && i != selectedIndex) ? 1.0f : 0.0f;
            float diff = targetHover - entry.hoverAlpha;
            if (Math.abs(diff) > 0.02f) {
                entry.hoverAlpha += diff * 0.25f;
                needsMore = true;
            } else {
                entry.hoverAlpha = targetHover;
            }
        }

        tabBar.repaint();
        if (!needsMore) {
            animTimer.stop();
        }
    }

    private final class PillTabBar extends JPanel {

        PillTabBar() {
            setOpaque(false);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            setPreferredSize(new Dimension(240, TRACK_H));

            MouseAdapter mouseHandler = new MouseAdapter() {
                @Override
                public void mouseMoved(MouseEvent e) {
                    updateHover(e.getPoint());
                }

                @Override
                public void mouseExited(MouseEvent e) {
                    if (hoveredIndex != -1) {
                        hoveredIndex = -1;
                        ensureTimerRunning();
                    }
                }

                @Override
                public void mousePressed(MouseEvent e) {
                    int idx = hitTest(e.getPoint());
                    if (idx >= 0) {
                        setSelectedIndex(idx);
                    }
                }
            };
            addMouseListener(mouseHandler);
            addMouseMotionListener(mouseHandler);
        }

        void recomputePreferredSize() {
            Rectangle[] bounds = computeTabBounds();
            int totalW = TRACK_PAD * 2;
            if (bounds.length > 0) {
                Rectangle last = bounds[bounds.length - 1];
                totalW = last.x + last.width + TRACK_PAD;
            }
            setPreferredSize(new Dimension(Math.max(120, totalW), TRACK_H));
        }

        Rectangle[] computeTabBounds() {
            Rectangle[] result = new Rectangle[entries.size()];
            Font font = getFont() != null ? getFont().deriveFont(Font.BOLD, 13f)
                    : UiTheme.resolveCrispFont(13).deriveFont(Font.BOLD);
            FontMetrics fm = getFontMetrics(font);
            int curX = TRACK_PAD;
            int itemH = TRACK_H - TRACK_PAD * 2;
            for (int i = 0; i < entries.size(); i++) {
                String title = entries.get(i).title;
                int w = fm.stringWidth(title) + 32;
                result[i] = new Rectangle(curX, TRACK_PAD, w, itemH);
                curX += w + TAB_GAP;
            }
            return result;
        }

        private int hitTest(Point pt) {
            Rectangle[] bounds = computeTabBounds();
            for (int i = 0; i < bounds.length; i++) {
                if (bounds[i].contains(pt)) {
                    return i;
                }
            }
            return -1;
        }

        private void updateHover(Point pt) {
            int nextHover = hitTest(pt);
            if (nextHover != hoveredIndex) {
                hoveredIndex = nextHover;
                ensureTimerRunning();
            }
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            if (entries.isEmpty()) {
                return;
            }
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

            Rectangle[] bounds = computeTabBounds();
            if (!sliding && selectedIndex >= 0 && selectedIndex < bounds.length) {
                pillX = bounds[selectedIndex].x;
                pillW = bounds[selectedIndex].width;
            }

            int trackW = getWidth();
            int trackH = getHeight();
            boolean dark = UiTheme.isDarkMode();
            g2.setColor(dark ? new Color(30, 41, 59) : new Color(226, 232, 240));
            g2.fillRoundRect(0, 0, trackW - 1, trackH - 1, 14, 14);
            g2.setColor(UiTheme.CARD_BORDER);
            g2.drawRoundRect(0, 0, trackW - 1, trackH - 1, 14, 14);

            // Hover pills for inactive tabs
            for (int i = 0; i < entries.size(); i++) {
                TabEntry entry = entries.get(i);
                if (i != selectedIndex && entry.hoverAlpha > 0.01f) {
                    Rectangle r = bounds[i];
                    int alpha = Math.min(255, Math.round(entry.hoverAlpha * 235f));
                    g2.setColor(dark ? new Color(51, 65, 85, alpha) : new Color(255, 255, 255, alpha));
                    g2.fillRoundRect(r.x, r.y, r.width, r.height, 10, 10);
                    g2.setColor(new Color(147, 197, 253, Math.round(entry.hoverAlpha * 160f)));
                    g2.drawRoundRect(r.x, r.y, r.width - 1, r.height - 1, 10, 10);
                }
            }

            // Sliding active gradient pill
            if (selectedIndex >= 0 && pillW > 1f) {
                int px = Math.round(pillX);
                int pw = Math.round(pillW);
                int py = TRACK_PAD;
                int ph = TRACK_H - TRACK_PAD * 2;
                g2.setColor(new Color(37, 99, 235, 45));
                g2.fillRoundRect(px, py + 2, pw, ph, 10, 10);
                g2.setPaint(new GradientPaint(
                        px, py, new Color(37, 99, 235),
                        px + pw, py + ph, new Color(59, 130, 246)));
                g2.fillRoundRect(px, py, pw, ph, 10, 10);
            }

            // Tab labels
            Font base = getFont() != null ? getFont() : UiTheme.resolveCrispFont(13);
            Font boldFont = base.deriveFont(Font.BOLD, 13f);
            g2.setFont(boldFont);
            FontMetrics fm = g2.getFontMetrics();

            for (int i = 0; i < entries.size(); i++) {
                Rectangle r = bounds[i];
                TabEntry entry = entries.get(i);
                if (i == selectedIndex) {
                    g2.setColor(Color.WHITE);
                } else {
                    Color targetHover = dark ? Color.WHITE : new Color(29, 78, 216);
                    g2.setColor(UiTheme.blendColor(UiTheme.TEXT_SECONDARY, targetHover, entry.hoverAlpha));
                }
                int tw = fm.stringWidth(entry.title);
                int tx = r.x + (r.width - tw) / 2;
                int ty = r.y + (r.height + fm.getAscent() - fm.getDescent()) / 2;
                g2.drawString(entry.title, tx, ty);
            }

            g2.dispose();
        }
    }

    private static final class TabEntry {
        final String title;
        final Component component;
        final String cardKey;
        float hoverAlpha = 0f;

        TabEntry(String title, Component component, String cardKey) {
            this.title = title;
            this.component = component;
            this.cardKey = cardKey;
        }
    }
}
