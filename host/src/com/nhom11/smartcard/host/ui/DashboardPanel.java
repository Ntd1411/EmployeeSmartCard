package com.nhom11.smartcard.host.ui;

import com.nhom11.smartcard.host.model.AccessAttemptLog;
import com.nhom11.smartcard.host.model.AccessDecision;
import com.nhom11.smartcard.host.model.AttendanceRecord;
import com.nhom11.smartcard.host.model.CardStatus;
import com.nhom11.smartcard.host.model.Employee;
import com.nhom11.smartcard.host.model.VirtualCard;
import com.nhom11.smartcard.host.provider.EmployeeProvider;
import com.nhom11.smartcard.host.provider.VirtualCardProvider;
import com.nhom11.smartcard.host.repository.AccessLogRepository;
import com.nhom11.smartcard.host.repository.AttendanceRepository;
import com.nhom11.smartcard.host.service.CardPhotoService;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridLayout;
import java.awt.RenderingHints;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.SortOrder;
import javax.swing.table.DefaultTableModel;

/**
 * Executive overview dashboard showing key metrics, featured employee smart card, and recent activity.
 */
public final class DashboardPanel extends JPanel {

    private final EmployeeProvider employeeProvider;
    private final VirtualCardProvider cardProvider;
    private final AttendanceRepository attendanceRepo;
    private final AccessLogRepository accessLogRepo;
    private final CardPhotoService photoService;
    private final Consumer<String> onNavigate;

    private final JLabel kpi1Value = new JLabel("0");
    private final JLabel kpi2Value = new JLabel("0");
    private final JLabel kpi3Value = new JLabel("0");
    private final JLabel kpi4Value = new JLabel("0");

    private final JLabel kpi1Sub = new JLabel("Nhân sự đang làm việc");
    private final JLabel kpi2Sub = new JLabel("Thẻ đang hoạt động / tổng số");
    private final JLabel kpi3Sub = new JLabel("Lượt vào/ra ca trong ngày");
    private final JLabel kpi4Sub = new JLabel("Lượt truy cập bị từ chối");

    private final JPanel kpiRow = new JPanel(new GridLayout(1, 4, 14, 0));
    private final DefaultTableModel activityModel = UiTheme.readOnlyTableModel(
            "Thời điểm", "Phân hệ", "Nhân viên / Thẻ", "Sự kiện", "Kết quả", "Chi tiết");
    private final SmartCardVisualPanel featuredCard = new SmartCardVisualPanel();
    private final JLabel featuredCardTitle = new JLabel("Thẻ nhân viên nổi bật");

    private final JButton navCardsBtn = new JButton("Quản lý Thẻ & Mã PIN");
    private final JButton navSecurityBtn = new JButton("Thiết bị JCSL & Bảo mật");
    private final JLabel quickSummaryPrimaryLabel = new JLabel("Hệ thống sẵn sàng");
    private final JLabel quickSummarySecondaryLabel = new JLabel("Chờ dữ liệu hoạt động");
    private final HealthBarChartPanel healthChart = new HealthBarChartPanel();

    private boolean adminScope = true;
    private String restrictedEmployeeId = null;

    public DashboardPanel(
            EmployeeProvider employeeProvider,
            VirtualCardProvider cardProvider,
            AttendanceRepository attendanceRepo,
            AccessLogRepository accessLogRepo,
            CardPhotoService photoService,
            Consumer<String> onNavigate) {
        this.employeeProvider = employeeProvider;
        this.cardProvider = cardProvider;
        this.attendanceRepo = attendanceRepo;
        this.accessLogRepo = accessLogRepo;
        this.photoService = photoService;
        this.onNavigate = onNavigate;

        setLayout(new BorderLayout(14, 14));
        setBackground(UiTheme.APP_BG);
        setBorder(BorderFactory.createEmptyBorder(16, 18, 16, 18));

        rebuildKpiCards();
        JPanel pageBody = new JPanel(new BorderLayout(0, 14));
        pageBody.setBackground(UiTheme.APP_BG);
        pageBody.add(kpiRow, BorderLayout.NORTH);
        pageBody.add(buildCenterContent(), BorderLayout.CENTER);
        add(UiTheme.wrapScrollablePage(pageBody), BorderLayout.CENTER);

        refreshData();
    }

    public void setScope(boolean admin, String employeeId) {
        this.adminScope = admin;
        this.restrictedEmployeeId = admin ? null : employeeId;
        featuredCardTitle.setText(admin ? "Thẻ nhân viên nổi bật" : "Thẻ nhân viên của tôi");
        navCardsBtn.setText(admin ? "Quản lý Thẻ & Mã PIN" : "Thẻ & Bảo mật của tôi");
        navSecurityBtn.setText(admin ? "Thiết bị JCSL & Bảo mật" : "Tài khoản & Hồ sơ");
        rebuildKpiCards();
        refreshData();
    }

    private void rebuildKpiCards() {
        kpiRow.removeAll();
        kpiRow.setOpaque(false);
        if (adminScope) {
            kpiRow.add(UiTheme.createKpiCard("TỔNG NHÂN VIÊN", kpi1Value, kpi1Sub.getText(), UiTheme.PRIMARY));
            kpiRow.add(UiTheme.createKpiCard("THẺ HOẠT ĐỘNG", kpi2Value, kpi2Sub.getText(), UiTheme.SUCCESS));
            kpiRow.add(UiTheme.createKpiCard("CHẤM CÔNG HÔM NAY", kpi3Value, kpi3Sub.getText(), new ColorTag().indigo));
            kpiRow.add(UiTheme.createKpiCard("CẢNH BÁO TỪ CHỐI", kpi4Value, kpi4Sub.getText(), UiTheme.DANGER));
        } else {
            kpiRow.add(UiTheme.createKpiCard("TRẠNG THÁI THẺ", kpi1Value, "Tình trạng thẻ cá nhân", UiTheme.PRIMARY));
            kpiRow.add(UiTheme.createKpiCard("CHẤM CÔNG HÔM NAY", kpi2Value, "Lượt vào/ra hôm nay", UiTheme.SUCCESS));
            kpiRow.add(UiTheme.createKpiCard("TỔNG LƯỢT CHẤM CÔNG", kpi3Value, "Lịch sử cá nhân", new ColorTag().indigo));
            kpiRow.add(UiTheme.createKpiCard("TRUY CẬP BỊ TỪ CHỐI", kpi4Value, "Sự kiện ra vào bị chặn", UiTheme.DANGER));
        }
        kpiRow.revalidate();
        kpiRow.repaint();
    }

    private static final class ColorTag {
        final java.awt.Color indigo = new java.awt.Color(99, 102, 241);
    }

    private JPanel buildCenterContent() {
        JPanel center = new JPanel(new BorderLayout(14, 0));
        center.setOpaque(false);

        JPanel activityCard = UiTheme.createCardPanel(new BorderLayout(0, 8));
        JTable table = new JTable(activityModel);
        UiTheme.styleTable(table);
        UiTheme.enableTableSorting(table, 0, SortOrder.DESCENDING, "Chi tiết");
        table.getColumnModel().getColumn(0).setPreferredWidth(135);
        table.getColumnModel().getColumn(1).setPreferredWidth(85);
        table.getColumnModel().getColumn(2).setPreferredWidth(145);
        table.getColumnModel().getColumn(3).setPreferredWidth(112);
        table.getColumnModel().getColumn(4).setPreferredWidth(104);
        table.getColumnModel().getColumn(5).setPreferredWidth(175);
        activityCard.add(
                UiTheme.createTableSectionHeader("Hoạt động gần đây", "Tổng hợp chấm công và kiểm soát ra vào mới nhất", table),
                BorderLayout.NORTH);
        activityCard.add(UiTheme.createTableScrollPane(table, 10, "Chưa có hoạt động gần đây"), BorderLayout.CENTER);
        activityCard.add(healthChart, BorderLayout.SOUTH);

        JPanel rightCol = new JPanel(new BorderLayout(0, 12));
        rightCol.setOpaque(false);
        rightCol.setPreferredSize(new Dimension(376, 500));

        JPanel cardPreviewWrapper = UiTheme.createCardPanel(new BorderLayout(0, 4));
        featuredCardTitle.setFont(featuredCardTitle.getFont().deriveFont(Font.BOLD, 15f));
        featuredCardTitle.setForeground(UiTheme.TEXT_PRIMARY);
        cardPreviewWrapper.add(UiTheme.createCardPreviewHeader(featuredCardTitle, featuredCard), BorderLayout.NORTH);
        cardPreviewWrapper.add(featuredCard, BorderLayout.CENTER);

        JPanel quickActionsCard = UiTheme.createCardPanel(new BorderLayout(0, 10));
        quickActionsCard.add(
                UiTheme.createSectionHeader("Thao tác nhanh", "Điều hướng nhanh tới các chức năng chính"),
                BorderLayout.NORTH);

        JPanel btnGrid = new JPanel(new GridLayout(4, 1, 0, 8));
        btnGrid.setOpaque(false);

        JButton navAttBtn = new JButton("Chấm công ngay (Vào / Ra ca)");
        UiTheme.styleSuccessButton(navAttBtn);
        navAttBtn.setPreferredSize(new Dimension(200, 38));
        navAttBtn.addActionListener(e -> onNavigate.accept("ATTENDANCE"));

        JButton navAccessBtn = new JButton("Kiểm soát ra vào khu vực");
        UiTheme.stylePrimaryButton(navAccessBtn);
        navAccessBtn.setPreferredSize(new Dimension(200, 38));
        navAccessBtn.addActionListener(e -> onNavigate.accept("ACCESS"));

        UiTheme.styleSecondaryButton(navCardsBtn);
        navCardsBtn.setPreferredSize(new Dimension(200, 38));
        navCardsBtn.addActionListener(e -> onNavigate.accept("PEOPLE_CARDS"));

        UiTheme.styleSecondaryButton(navSecurityBtn);
        navSecurityBtn.setPreferredSize(new Dimension(200, 38));
        navSecurityBtn.addActionListener(e -> onNavigate.accept(adminScope ? "SECURITY_DEVICE" : "ACCOUNT"));

        btnGrid.add(navAttBtn);
        btnGrid.add(navAccessBtn);
        btnGrid.add(navCardsBtn);
        btnGrid.add(navSecurityBtn);

        JPanel btnAnchor = new JPanel(new BorderLayout());
        btnAnchor.setOpaque(false);
        btnAnchor.add(btnGrid, BorderLayout.NORTH);
        quickActionsCard.add(btnAnchor, BorderLayout.CENTER);

        JPanel summaryWrap = new JPanel(new BorderLayout(0, 8));
        summaryWrap.setOpaque(false);
        summaryWrap.add(UiTheme.createDivider(), BorderLayout.NORTH);
        JPanel quickStatusSummary = new JPanel(new GridLayout(2, 1, 0, 3)) {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(UiTheme.ZEBRA_ROW);
                g2.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 9, 9);
                g2.setColor(UiTheme.CARD_BORDER);
                g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 9, 9);
                g2.dispose();
            }
        };
        quickStatusSummary.setOpaque(false);
        quickStatusSummary.setBorder(BorderFactory.createEmptyBorder(8, 11, 8, 11));
        quickSummaryPrimaryLabel.setFont(quickSummaryPrimaryLabel.getFont().deriveFont(Font.BOLD, 12f));
        quickSummaryPrimaryLabel.setForeground(UiTheme.TEXT_PRIMARY);
        quickSummarySecondaryLabel.setFont(quickSummarySecondaryLabel.getFont().deriveFont(Font.PLAIN, 11.5f));
        quickSummarySecondaryLabel.setForeground(UiTheme.TEXT_SECONDARY);
        quickStatusSummary.add(quickSummaryPrimaryLabel);
        quickStatusSummary.add(quickSummarySecondaryLabel);
        summaryWrap.add(quickStatusSummary, BorderLayout.CENTER);
        quickActionsCard.add(summaryWrap, BorderLayout.SOUTH);

        rightCol.add(cardPreviewWrapper, BorderLayout.NORTH);
        rightCol.add(quickActionsCard, BorderLayout.CENTER);

        center.add(activityCard, BorderLayout.CENTER);
        center.add(rightCol, BorderLayout.EAST);
        return center;
    }

    public void refreshData() {
        List<Employee> employees = employeeProvider.findAll();
        List<VirtualCard> cards = cardProvider.findAll();
        Map<String, Employee> empMap = new HashMap<>();
        for (Employee e : employees) {
            empMap.put(e.getEmployeeId(), e);
        }

        LocalDate today = LocalDate.now();
        List<AttendanceRecord> allAtt = attendanceRepo.findAll();
        List<AccessAttemptLog> allLogs = accessLogRepo.findAll();

        if (adminScope) {
            long activeEmployees = employees.stream().filter(Employee::isActive).count();
            long activeCards = cards.stream().filter(c -> c.getStatus() == CardStatus.ACTIVE).count();
            long todayAtt = allAtt.stream().filter(r -> r.getTimestamp().toLocalDate().equals(today)).count();
            long deniedLogs = allLogs.stream().filter(l -> l.getDecision() == AccessDecision.DENY).count();

            kpi1Value.setText(String.valueOf(employees.size()));
            kpi2Value.setText(activeCards + " / " + cards.size());
            kpi3Value.setText(String.valueOf(todayAtt));
            kpi4Value.setText(String.valueOf(deniedLogs));
            if (kpi1Sub != null) {
                kpi1Sub.setText(activeEmployees + " nhân viên đang hoạt động");
            }
        } else {
            VirtualCard myCard = findPreferredCard(cards, restrictedEmployeeId);
            long todayAtt = allAtt.stream()
                    .filter(r -> restrictedEmployeeId != null && restrictedEmployeeId.equals(r.getEmployeeId()))
                    .filter(r -> r.getTimestamp().toLocalDate().equals(today))
                    .count();
            long totalAtt = allAtt.stream()
                    .filter(r -> restrictedEmployeeId != null && restrictedEmployeeId.equals(r.getEmployeeId()))
                    .count();
            long deniedLogs = allLogs.stream()
                    .filter(l -> restrictedEmployeeId != null && restrictedEmployeeId.equals(l.getEmployeeId()))
                    .filter(l -> l.getDecision() == AccessDecision.DENY)
                    .count();

            kpi1Value.setText(myCard != null ? myCard.getStatus().name() : "Chưa có");
            kpi2Value.setText(String.valueOf(todayAtt));
            kpi3Value.setText(String.valueOf(totalAtt));
            kpi4Value.setText(String.valueOf(deniedLogs));
        }

        long allowCount = allLogs.stream()
                .filter(l -> adminScope || (restrictedEmployeeId != null && restrictedEmployeeId.equals(l.getEmployeeId())))
                .filter(l -> l.getDecision() == AccessDecision.ALLOW)
                .count();
        long denyCount = allLogs.stream()
                .filter(l -> adminScope || (restrictedEmployeeId != null && restrictedEmployeeId.equals(l.getEmployeeId())))
                .filter(l -> l.getDecision() == AccessDecision.DENY)
                .count();
        long activeCardCount = cards.stream().filter(c -> c.getStatus() == CardStatus.ACTIVE).count();
        long lockedCardCount = cards.stream().filter(c -> c.getStatus() == CardStatus.LOCKED).count();
        long revokedCardCount = cards.stream().filter(c -> c.getStatus() == CardStatus.REVOKED).count();
        healthChart.updateMetrics(allowCount, denyCount, activeCardCount, lockedCardCount, revokedCardCount);

        // Update featured smart card
        VirtualCard displayCard = adminScope
                ? findFirstActiveCard(cards)
                : findPreferredCard(cards, restrictedEmployeeId);
        Employee displayEmp = displayCard != null
                ? empMap.get(displayCard.getEmployeeId())
                : (restrictedEmployeeId != null ? empMap.get(restrictedEmployeeId) : null);
        featuredCard.setCard(displayEmp, displayCard, photoService);

        if (adminScope) {
            quickSummaryPrimaryLabel.setText(
                    "Thẻ hoạt động: " + activeCardCount + " · Tạm khóa: " + lockedCardCount + " · Thu hồi: " + revokedCardCount);
            long totalAccess = allowCount + denyCount;
            long allowPct = totalAccess > 0 ? Math.round((allowCount * 100.0) / totalAccess) : 100;
            quickSummarySecondaryLabel.setText(
                    "Tỷ lệ vào cửa hợp lệ: " + allowPct + "% (" + allowCount + "/" + totalAccess + " lượt)");
        } else if (displayCard != null) {
            quickSummaryPrimaryLabel.setText(
                    "Trạng thái thẻ: " + displayCard.getStatus().name()
                            + " · PIN: " + (displayCard.isPinVerified() ? "OK" : "Chưa")
                            + " · AES/RSA: " + (displayCard.isCryptoVerified() ? "OK" : "Chưa"));
            quickSummarySecondaryLabel.setText("Mã thẻ cá nhân: " + displayCard.getCardId());
        } else {
            quickSummaryPrimaryLabel.setText("Chưa có thẻ gắn với tài khoản");
            quickSummarySecondaryLabel.setText("Liên hệ Quản trị viên để cấp và gắn thẻ");
        }

        // Combine latest activities
        List<ActivityRow> rows = new ArrayList<>();
        for (AttendanceRecord rec : allAtt) {
            if (!adminScope && (restrictedEmployeeId == null || !restrictedEmployeeId.equals(rec.getEmployeeId()))) {
                continue;
            }
            Employee emp = empMap.get(rec.getEmployeeId());
            String who = (emp != null ? emp.getFullName() : rec.getEmployeeId()) + " (" + rec.getCardId() + ")";
            rows.add(new ActivityRow(
                    rec.getTimestamp(),
                    "Chấm công",
                    who,
                    rec.getEventType().name(),
                    "SUCCESS",
                    rec.getSource() + (rec.getNote().isEmpty() ? "" : " · " + rec.getNote())));
        }
        for (AccessAttemptLog log : allLogs) {
            if (!adminScope && (restrictedEmployeeId == null || !restrictedEmployeeId.equals(log.getEmployeeId()))) {
                continue;
            }
            Employee emp = log.getEmployeeId() != null ? empMap.get(log.getEmployeeId()) : null;
            String who = (emp != null ? emp.getFullName() : (log.getEmployeeId() != null ? log.getEmployeeId() : "-"))
                    + " (" + log.getCardId() + ")";
            rows.add(new ActivityRow(
                    log.getAttemptTime(),
                    "Ra vào cửa",
                    who,
                    log.getAreaId(),
                    log.getDecision().name(),
                    log.getReasonDetail()));
        }
        rows.sort(Comparator.comparing((ActivityRow r) -> r.time).reversed());

        activityModel.setRowCount(0);
        int limit = Math.min(25, rows.size());
        for (int i = 0; i < limit; i++) {
            ActivityRow r = rows.get(i);
            activityModel.addRow(new Object[] {
                    r.time.format(UiTheme.DATE_TIME_FMT),
                    r.module,
                    r.subject,
                    r.event,
                    r.outcome,
                    r.detail
            });
        }
    }

    private static VirtualCard findFirstActiveCard(List<VirtualCard> cards) {
        VirtualCard fallback = null;
        for (VirtualCard c : cards) {
            if (c.getStatus() == CardStatus.ACTIVE) {
                return c;
            }
            if (fallback == null) {
                fallback = c;
            }
        }
        return fallback;
    }

    private static VirtualCard findPreferredCard(List<VirtualCard> cards, String empId) {
        if (empId == null) {
            return null;
        }
        VirtualCard locked = null;
        VirtualCard revoked = null;
        for (VirtualCard c : cards) {
            if (!empId.equals(c.getEmployeeId())) {
                continue;
            }
            if (c.getStatus() == CardStatus.ACTIVE) {
                return c;
            }
            if (c.getStatus() == CardStatus.LOCKED && locked == null) {
                locked = c;
            } else if (revoked == null) {
                revoked = c;
            }
        }
        return locked != null ? locked : revoked;
    }

    private static final class ActivityRow {
        final LocalDateTime time;
        final String module;
        final String subject;
        final String event;
        final String outcome;
        final String detail;

        ActivityRow(LocalDateTime time, String module, String subject, String event, String outcome, String detail) {
            this.time = time;
            this.module = module;
            this.subject = subject;
            this.event = event;
            this.outcome = outcome;
            this.detail = detail;
        }
    }

    private static final class HealthBarChartPanel extends JPanel {
        private long allowCount;
        private long denyCount;
        private long activeCards;
        private long lockedCards;
        private long revokedCards;

        HealthBarChartPanel() {
            setOpaque(false);
            setPreferredSize(new Dimension(400, 68));
            setBorder(BorderFactory.createEmptyBorder(8, 0, 0, 0));
        }

        void updateMetrics(long allow, long deny, long active, long locked, long revoked) {
            this.allowCount = allow;
            this.denyCount = deny;
            this.activeCards = active;
            this.lockedCards = locked;
            this.revokedCards = revoked;
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

            int w = getWidth();
            int mid = w / 2 - 10;
            drawBarBlock(g2, 0, 8, mid,
                    "Tỉ lệ kiểm soát cửa (ALLOW / DENY)",
                    allowCount + " ALLOW · " + denyCount + " DENY",
                    new long[] { allowCount, denyCount },
                    new Color[] { UiTheme.SUCCESS, UiTheme.DANGER });

            drawBarBlock(g2, w / 2 + 10, 8, w - (w / 2 + 10),
                    "Phân bổ thẻ (ACTIVE / LOCKED / REVOKED)",
                    activeCards + " / " + lockedCards + " / " + revokedCards,
                    new long[] { activeCards, lockedCards, revokedCards },
                    new Color[] { UiTheme.PRIMARY, UiTheme.WARNING, UiTheme.DANGER });
            g2.dispose();
        }

        private void drawBarBlock(
                Graphics2D g2, int x, int y, int width,
                String title, String summary, long[] values, Color[] colors) {
            if (width <= 40) {
                return;
            }
            Font titleFont = UiTheme.resolveCrispFont(11).deriveFont(Font.BOLD);
            Font sumFont = UiTheme.resolveCrispFont(11);
            g2.setFont(titleFont);
            g2.setColor(UiTheme.TEXT_PRIMARY);
            g2.drawString(title, x, y + 12);

            g2.setFont(sumFont);
            FontMetrics fm = g2.getFontMetrics();
            g2.setColor(UiTheme.TEXT_SECONDARY);
            g2.drawString(summary, x + width - fm.stringWidth(summary), y + 12);

            int barY = y + 22;
            int barH = 12;
            g2.setColor(new Color(226, 232, 240));
            g2.fillRoundRect(x, barY, width, barH, barH, barH);

            long total = 0;
            for (long v : values) {
                total += Math.max(0L, v);
            }
            if (total <= 0) {
                return;
            }
            int curX = x;
            for (int i = 0; i < values.length; i++) {
                long v = Math.max(0L, values[i]);
                if (v == 0) {
                    continue;
                }
                int segW = (i == values.length - 1)
                        ? Math.max(0, (x + width) - curX)
                        : (int) Math.round((v / (double) total) * width);
                if (segW > 0) {
                    g2.setColor(colors[i]);
                    g2.fillRoundRect(curX, barY, segW, barH, barH, barH);
                    curX += segW;
                }
            }
        }
    }
}
