package com.nhom11.smartcard.host.ui;

import com.nhom11.smartcard.host.db.SqliteAccessLogRepository;
import com.nhom11.smartcard.host.db.SqliteAccessPolicyProvider;
import com.nhom11.smartcard.host.db.SqliteAttendanceRepository;
import com.nhom11.smartcard.host.db.SqliteCardSecurityRepository;
import com.nhom11.smartcard.host.db.SqliteDatabase;
import com.nhom11.smartcard.host.db.SqliteEmployeeProvider;
import com.nhom11.smartcard.host.db.SqliteOrganizationRepository;
import com.nhom11.smartcard.host.db.SqliteVirtualCardProvider;
import com.nhom11.smartcard.host.model.Employee;
import com.nhom11.smartcard.host.model.VirtualCard;
import com.nhom11.smartcard.host.provider.ApduSimulatorCardGateway;
import com.nhom11.smartcard.host.provider.CardGateway;
import com.nhom11.smartcard.host.provider.InMemoryAccessPolicyProvider;
import com.nhom11.smartcard.host.provider.InMemoryEmployeeProvider;
import com.nhom11.smartcard.host.provider.InMemoryVirtualCardProvider;
import com.nhom11.smartcard.host.provider.MockSeedDataFactory;
import com.nhom11.smartcard.host.provider.SwitchableCardGateway;
import com.nhom11.smartcard.host.provider.VirtualStoreCardGateway;
import com.nhom11.smartcard.host.repository.FileAttendanceRepository;
import com.nhom11.smartcard.host.service.AccessControlService;
import com.nhom11.smartcard.host.service.AccountService;
import com.nhom11.smartcard.host.service.AttendanceReportService;
import com.nhom11.smartcard.host.service.AttendanceService;
import com.nhom11.smartcard.host.service.AttendanceStatisticsService;
import com.nhom11.smartcard.host.service.CardCryptoService;
import com.nhom11.smartcard.host.service.CardIssuanceService;
import com.nhom11.smartcard.host.service.CardLifecycleService;
import com.nhom11.smartcard.host.service.CardPhotoService;
import com.nhom11.smartcard.host.service.CardPinService;
import com.nhom11.smartcard.host.service.EmployeeManagementService;
import com.nhom11.smartcard.host.service.ShiftPairingService;
import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Composite;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GraphicsEnvironment;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.awt.RenderingHints;
import java.awt.event.HierarchyEvent;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.awt.geom.Arc2D;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.Icon;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JTextField;
import javax.swing.KeyStroke;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.Timer;
import javax.swing.UIManager;

/**
 * Entry point for the standalone host application with modern Enterprise Sidebar UI and live jcsl integration.
 */
public class MainApp {

    private static final String NAV_DASHBOARD = "DASHBOARD";
    private static final String NAV_ATTENDANCE = "ATTENDANCE";
    private static final String NAV_ACCESS = "ACCESS";
    private static final String NAV_PEOPLE_CARDS = "PEOPLE_CARDS";
    private static final String NAV_SECURITY_DEVICE = "SECURITY_DEVICE";
    private static final String NAV_ACCOUNT = "ACCOUNT";

    public static void main(String[] args) {
        configureLinuxDisplayDefaults();
        SwingUtilities.invokeLater(() -> {
            installLookAndFeel();
            new MainApp().showWindow();
        });
    }

    private static void configureLinuxDisplayDefaults() {
        String osName = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        if (!osName.contains("linux")) {
            return;
        }
        if (System.getProperty("awt.useSystemAAFontSettings") == null) {
            System.setProperty("awt.useSystemAAFontSettings", "lcd");
        }
        if (System.getProperty("swing.aatext") == null) {
            System.setProperty("swing.aatext", "true");
        }
        boolean isWayland = System.getenv("WAYLAND_DISPLAY") != null
                || "wayland".equalsIgnoreCase(System.getenv("XDG_SESSION_TYPE"));
        if (isWayland && System.getProperty("sun.java2d.uiScale") == null) {
            System.setProperty("sun.java2d.uiScale", "2");
        }
    }

    private static void installLookAndFeel() {
        try {
            UIManager.setLookAndFeel("com.formdev.flatlaf.FlatLightLaf");
            UiTheme.installModernDefaults();
            return;
        } catch (Exception ignored) {
            // Fall back to system/Nimbus look and feel if FlatLaf is unavailable.
        }
        try {
            String systemLaf = UIManager.getSystemLookAndFeelClassName();
            if (systemLaf != null && systemLaf.contains("GTKLookAndFeel")) {
                for (UIManager.LookAndFeelInfo info : UIManager.getInstalledLookAndFeels()) {
                    if ("Nimbus".equals(info.getName())) {
                        UIManager.setLookAndFeel(info.getClassName());
                        applyNimbusLinuxFont();
                        return;
                    }
                }
            }
            UIManager.setLookAndFeel(systemLaf);
        } catch (Exception ignored) {
            // Fall back to default Swing look and feel.
        }
    }

    private static void applyNimbusLinuxFont() {
        String[] families = GraphicsEnvironment.getLocalGraphicsEnvironment().getAvailableFontFamilyNames();
        for (String family : families) {
            if ("Noto Sans".equals(family)) {
                Font current = UIManager.getFont("defaultFont");
                int size = current != null ? current.getSize() : 12;
                UIManager.put("defaultFont", new Font("Noto Sans", Font.PLAIN, size));
                return;
            }
        }
    }

    private void showWindow() {
        Path dataDir = Files.isDirectory(Path.of("host"))
                ? Path.of("host", "data")
                : Path.of("data");

        SqliteDatabase db;
        SqliteEmployeeProvider employeeProvider;
        SqliteVirtualCardProvider cardProvider;
        SqliteCardSecurityRepository securityRepository;
        SqliteAttendanceRepository attendanceRepo;
        SqliteAccessLogRepository accessLogRepo;
        SqliteAccessPolicyProvider policyProvider;
        SqliteOrganizationRepository orgRepo;
        AccountService accountService;
        CardLifecycleService lifecycle;
        CardPhotoService cardPhotoService;
        CardIssuanceService cardIssuanceService;
        CardPinService cardPinService;
        CardCryptoService cardCryptoService;
        VirtualStoreCardGateway virtualGateway;
        ApduSimulatorCardGateway apduGateway;
        SwitchableCardGateway switchableGateway;
        try {
            db = new SqliteDatabase(dataDir.resolve("smartcard.db"));
            employeeProvider = new SqliteEmployeeProvider(db);
            cardProvider = new SqliteVirtualCardProvider(db);
            securityRepository = new SqliteCardSecurityRepository(db);
            attendanceRepo = new SqliteAttendanceRepository(db);
            accessLogRepo = new SqliteAccessLogRepository(db);

            InMemoryAccessPolicyProvider seedPolicyProvider = new InMemoryAccessPolicyProvider();
            if (employeeProvider.findAll().isEmpty()) {
                InMemoryEmployeeProvider tmpEmp = new InMemoryEmployeeProvider();
                InMemoryVirtualCardProvider tmpCards = new InMemoryVirtualCardProvider();
                FileAttendanceRepository tmpAtt = new FileAttendanceRepository();
                MockSeedDataFactory.populateDemoData(
                        tmpEmp, tmpCards, seedPolicyProvider, tmpAtt, null, LocalDate.now());
                for (Employee e : tmpEmp.findAll()) {
                    employeeProvider.save(e);
                }
                for (VirtualCard vc : tmpCards.findAll()) {
                    cardProvider.save(vc);
                }
                if (attendanceRepo.findAll().isEmpty()) {
                    for (var rec : tmpAtt.findAll()) {
                        attendanceRepo.save(rec);
                    }
                }
            }

            virtualGateway = new VirtualStoreCardGateway(cardProvider);
            virtualGateway.syncFromRecords(attendanceRepo.findAll());
            apduGateway = new ApduSimulatorCardGateway(cardProvider);
            switchableGateway = new SwitchableCardGateway(virtualGateway);

            accountService = new AccountService(db);
            lifecycle = new CardLifecycleService(cardProvider, accountService::requireAdmin);
            policyProvider = new SqliteAccessPolicyProvider(
                    db, employeeProvider, seedPolicyProvider, accountService::requireAdmin);
            orgRepo = new SqliteOrganizationRepository(db, accountService::requireAdmin);
            cardPhotoService = new CardPhotoService(
                    cardProvider, accountService::requireAdmin, apduGateway);
            cardIssuanceService = new CardIssuanceService(
                    employeeProvider, cardProvider, securityRepository, cardPhotoService,
                    apduGateway, accountService::requireAdmin);
            cardIssuanceService.ensureSeedSecurityProfiles("1234".toCharArray());
            cardPinService = new CardPinService(
                    cardProvider, securityRepository, employeeProvider, apduGateway, accountService::requireAdmin);
            cardCryptoService = new CardCryptoService(
                    cardProvider, securityRepository, employeeProvider, apduGateway, accountService::requireAdmin);
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(null,
                    "Không thể khởi tạo hoặc tải CSDL SQLite. Hãy kiểm tra: " + ex.getMessage(),
                    "Lỗi CSDL SQLite", JOptionPane.ERROR_MESSAGE);
            return;
        }

        AttendanceService attendanceService = new AttendanceService(
                employeeProvider, cardProvider, attendanceRepo, switchableGateway);
        ShiftPairingService shiftPairingService = new ShiftPairingService(attendanceRepo);
        AttendanceStatisticsService statisticsService = new AttendanceStatisticsService(
                employeeProvider, attendanceRepo, shiftPairingService);
        EmployeeManagementService employeeManagementService = new EmployeeManagementService(
                employeeProvider, cardProvider, accountService::requireAdmin);
        AttendanceReportService attendanceReportService = new AttendanceReportService(
                employeeProvider, attendanceRepo, shiftPairingService, statisticsService);
        AccessControlService accessControlService = new AccessControlService(
                employeeProvider, cardProvider, policyProvider, accessLogRepo, switchableGateway);

        JCheckBox securityCheck = new JCheckBox("Bật kiểm tra bảo mật thẻ (PIN + AES + RSA)", true);
        securityCheck.setOpaque(false);

        ApduMonitorPanel apduMonitorPanel = new ApduMonitorPanel(apduGateway::clearApduHistory);
        apduGateway.addApduListener(entry -> SwingUtilities.invokeLater(() -> apduMonitorPanel.appendEntry(entry)));

        JLabel chipStatusSummaryLabel = new JLabel("Chế độ Thẻ ảo nội bộ — chưa kết nối chip JCSL.");
        chipStatusSummaryLabel.setFont(chipStatusSummaryLabel.getFont().deriveFont(12f));
        chipStatusSummaryLabel.setForeground(UiTheme.TEXT_SECONDARY);

        HeaderStatusPill deviceStatusPill = new HeaderStatusPill();
        deviceStatusPill.setToolTipText("Nhấn để mở cấu hình kết nối Java Card Simulator (jcsl)");

        JLabel modeBadge = new DeviceModePill("Chế độ: Thẻ ảo nội bộ");
        modeBadge.setFont(modeBadge.getFont().deriveFont(Font.BOLD, 12.5f));
        modeBadge.setForeground(UiTheme.COLOR_NEUTRAL_FG);

        javax.swing.JTextArea apduTraceArea = new javax.swing.JTextArea(12, 80);
        apduTraceArea.setEditable(false);
        apduTraceArea.setLineWrap(true);
        apduTraceArea.setWrapStyleWord(true);
        apduTraceArea.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        apduTraceArea.setBackground(new Color(15, 23, 42));
        apduTraceArea.setForeground(new Color(56, 189, 248));
        apduTraceArea.setCaretColor(new Color(56, 189, 248));
        apduTraceArea.setBorder(BorderFactory.createEmptyBorder(4, 2, 4, 2));

        final String[] lastTraceLine = { "" };
        java.util.function.Consumer<String> appendApduTrace = line -> {
            if (line == null || line.isBlank() || line.equals(lastTraceLine[0])) {
                return;
            }
            lastTraceLine[0] = line;
            String ts = java.time.LocalTime.now().format(java.time.format.DateTimeFormatter.ofPattern("HH:mm:ss"));
            if (apduTraceArea.getLineCount() > 200) {
                try {
                    int endOfFirst = apduTraceArea.getLineEndOffset(50);
                    apduTraceArea.replaceRange("", 0, endOfFirst);
                } catch (Exception ignored) {
                    // keep existing buffer
                }
            }
            if (apduTraceArea.getDocument().getLength() > 0) {
                apduTraceArea.append("\n");
            }
            apduTraceArea.append("[" + ts + "] " + line);
            apduTraceArea.setCaretPosition(apduTraceArea.getDocument().getLength());
        };
        appendApduTrace.accept("> [VIRTUAL] Đang chạy chế độ Thẻ ảo nội bộ.");

        JLabel apduFooterLabel = new JLabel("Đang chạy chế độ Thẻ ảo nội bộ.");
        apduFooterLabel.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 11));
        apduFooterLabel.setForeground(UiTheme.TEXT_SECONDARY);

        Runnable updateSimulatorTrace = () -> {
            if (apduGateway.isConnected()) {
                String summary = apduGateway.getLastApduSummary();
                appendApduTrace.accept("> " + summary);
                apduFooterLabel.setText(summary);
            } else {
                String msg = "Đang chạy chế độ Thẻ ảo nội bộ.";
                appendApduTrace.accept("> [VIRTUAL] " + msg);
                apduFooterLabel.setText(msg);
            }
        };

        JFrame frame = new JFrame("Nhóm 11 — Hệ thống Thẻ Nhân viên Thông minh");
        frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        frame.setSize(1280, 780);
        frame.setMinimumSize(new Dimension(1040, 660));
        frame.setLocationRelativeTo(null);
        CardLayout rootLayout = new CardLayout();
        JPanel rootContainer = new JPanel(rootLayout);
        frame.setContentPane(rootContainer);
        ToastManager.install(frame);
        frame.addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                apduGateway.disconnect();
            }
        });

        final Runnable[] refreshAllTabsRef = new Runnable[1];
        final EmployeeManagementPanel[] employeePanelRef = new EmployeeManagementPanel[1];
        final CardManagementPanel[] cardPanelRef = new CardManagementPanel[1];
        final SecuritySimulationPanel[] securityPanelRef = new SecuritySimulationPanel[1];
        final UserCardPortalPanel[] userCardPortalRef = new UserCardPortalPanel[1];
        final AccountPanel[] accountPanelRef = new AccountPanel[1];
        final DashboardPanel[] dashboardPanelRef = new DashboardPanel[1];

        AttendancePanel attendancePanel = new AttendancePanel(
                employeeProvider, cardProvider, attendanceService,
                securityCheck::isSelected,
                () -> {
                    updateSimulatorTrace.run();
                    if (dashboardPanelRef[0] != null) {
                        dashboardPanelRef[0].refreshData();
                    }
                },
                cardPhotoService);
        ShiftCalculationPanel shiftPanel = new ShiftCalculationPanel(
                employeeProvider, shiftPairingService);
        AttendanceReportPanel reportPanel = new AttendanceReportPanel(
                employeeProvider, attendanceReportService);
        StatisticsPanel statsPanel = new StatisticsPanel(
                employeeProvider, statisticsService);

        employeePanelRef[0] = new EmployeeManagementPanel(
                employeeManagementService,
                cardProvider,
                cardPhotoService,
                updateSimulatorTrace,
                () -> {
                    if (refreshAllTabsRef[0] != null) {
                        refreshAllTabsRef[0].run();
                    }
                    if (accountPanelRef[0] != null) {
                        accountPanelRef[0].refresh();
                    }
                },
                empId -> {
                    cardIssuanceService.findPreferredCardForEmployee(empId)
                            .filter(c -> c.getStatus() == com.nhom11.smartcard.host.model.CardStatus.ACTIVE)
                            .ifPresent(card -> {
                                int choice = JOptionPane.showConfirmDialog(
                                        frame,
                                        "Hồ sơ nhân viên " + empId + " đã thay đổi.\n"
                                                + "Bạn có muốn mã hóa AES và đồng bộ ngay lên thẻ " + card.getCardId() + " không?",
                                        "Đồng bộ hồ sơ lên thẻ",
                                        JOptionPane.YES_NO_OPTION,
                                        JOptionPane.QUESTION_MESSAGE);
                                if (choice == JOptionPane.YES_OPTION) {
                                    JPasswordField syncPinField = new JPasswordField(12);
                                    JPanel p = new JPanel(new GridLayout(0, 1, 4, 4));
                                    p.add(new JLabel("Nhập mã PIN thẻ " + card.getCardId() + " để mã hóa lại hồ sơ:"));
                                    p.add(syncPinField);
                                    int ok = JOptionPane.showConfirmDialog(
                                            frame, p, "Xác thực PIN đồng bộ thẻ",
                                            JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
                                    if (ok == JOptionPane.OK_OPTION) {
                                        char[] syncPin = syncPinField.getPassword();
                                        try {
                                            CardCryptoService.CryptoVerificationResult syncRes =
                                                    cardCryptoService.syncCardProfileWithEmployee(card.getCardId(), syncPin);
                                            updateSimulatorTrace.run();
                                            if (refreshAllTabsRef[0] != null) {
                                                refreshAllTabsRef[0].run();
                                            }
                                            JOptionPane.showMessageDialog(
                                                    frame,
                                                    syncRes.getMessage(),
                                                    syncRes.isSuccess() ? "Đồng bộ thẻ thành công" : "Đồng bộ thẻ thất bại",
                                                    syncRes.isSuccess() ? JOptionPane.INFORMATION_MESSAGE : JOptionPane.WARNING_MESSAGE);
                                        } finally {
                                            Arrays.fill(syncPin, '\0');
                                        }
                                    }
                                }
                            });
                },
                orgRepo::listDepartments,
                orgRepo::listPositions);

        OrganizationPanel organizationPanel = new OrganizationPanel(
                orgRepo,
                () -> {
                    if (refreshAllTabsRef[0] != null) {
                        refreshAllTabsRef[0].run();
                    }
                });

        AccessSimulationPanel accessPanel = new AccessSimulationPanel(
                employeeProvider, cardProvider, policyProvider, accessControlService,
                securityCheck::isSelected,
                () -> {
                    attendancePanel.refreshData();
                    if (cardPanelRef[0] != null) {
                        cardPanelRef[0].refreshData();
                    }
                    if (securityPanelRef[0] != null) {
                        securityPanelRef[0].refreshData();
                    }
                    if (dashboardPanelRef[0] != null) {
                        dashboardPanelRef[0].refreshData();
                    }
                },
                apduGateway,
                updateSimulatorTrace,
                lifecycle,
                accountService::requireAdmin,
                cardPhotoService);

        cardPanelRef[0] = new CardManagementPanel(
                employeeProvider,
                cardIssuanceService,
                cardPinService,
                lifecycle,
                cardPhotoService,
                apduGateway,
                updateSimulatorTrace,
                () -> {
                    if (refreshAllTabsRef[0] != null) {
                        refreshAllTabsRef[0].run();
                    }
                    if (accountPanelRef[0] != null) {
                        accountPanelRef[0].refresh();
                    }
                });

        securityPanelRef[0] = new SecuritySimulationPanel(
                employeeProvider,
                cardProvider,
                cardCryptoService,
                () -> {
                    updateSimulatorTrace.run();
                    if (refreshAllTabsRef[0] != null) {
                        refreshAllTabsRef[0].run();
                    }
                });

        userCardPortalRef[0] = new UserCardPortalPanel(
                employeeProvider,
                cardProvider,
                cardIssuanceService,
                cardPinService,
                cardCryptoService,
                cardPhotoService,
                updateSimulatorTrace,
                () -> {
                    updateSimulatorTrace.run();
                    if (refreshAllTabsRef[0] != null) {
                        refreshAllTabsRef[0].run();
                    }
                    if (accountPanelRef[0] != null) {
                        accountPanelRef[0].refresh();
                    }
                });

        final AccessPolicyPanel[] policyPanels = new AccessPolicyPanel[2];
        Runnable afterPolicyChange = () -> {
            accessPanel.refreshData();
            if (policyPanels[0] != null) policyPanels[0].refreshData();
            if (policyPanels[1] != null) policyPanels[1].refreshData();
        };
        AccessPolicyPanel rulesPolicyPanel = new AccessPolicyPanel(
                policyProvider, employeeProvider, afterPolicyChange, AccessPolicyPanel.Mode.RULES_ONLY,
                orgRepo::listDepartments, orgRepo::listPositions);
        AccessPolicyPanel grantsPolicyPanel = new AccessPolicyPanel(
                policyProvider, employeeProvider, afterPolicyChange, AccessPolicyPanel.Mode.GRANTS_ONLY,
                orgRepo::listDepartments, orgRepo::listPositions);
        policyPanels[0] = rulesPolicyPanel;
        policyPanels[1] = grantsPolicyPanel;

        Runnable refreshAllTabs = () -> {
            if (dashboardPanelRef[0] != null) dashboardPanelRef[0].refreshData();
            attendancePanel.refreshData();
            shiftPanel.refreshData();
            reportPanel.refreshData();
            statsPanel.refreshData();
            accessPanel.refreshData();
            employeePanelRef[0].refreshData();
            cardPanelRef[0].refreshData();
            organizationPanel.refreshData();
            securityPanelRef[0].refreshData();
            if (userCardPortalRef[0] != null) userCardPortalRef[0].refreshData();
            rulesPolicyPanel.refreshData();
            grantsPolicyPanel.refreshData();
        };
        refreshAllTabsRef[0] = refreshAllTabs;

        AnimatedPillTabbedPane attendanceTabs = createSubTabbedPane();
        AnimatedPillTabbedPane accessTabs = createSubTabbedPane();
        AnimatedPillTabbedPane peopleCardsTabs = createSubTabbedPane();
        AnimatedPillTabbedPane securityDeviceTabs = createSubTabbedPane();

        JLabel pageTitleLabel = new JLabel("Tổng quan hệ thống");
        pageTitleLabel.setFont(pageTitleLabel.getFont().deriveFont(Font.BOLD, 18.5f));
        pageTitleLabel.setForeground(UiTheme.TEXT_PRIMARY);
        JLabel pageSubtitleLabel = new JLabel("Theo dõi trạng thái thẻ, chấm công và an ninh ra vào theo thời gian thực");
        pageSubtitleLabel.setFont(pageSubtitleLabel.getFont().deriveFont(12f));
        pageSubtitleLabel.setForeground(UiTheme.TEXT_SECONDARY);
        HeaderIconBadge headerIconBadge = new HeaderIconBadge(NAV_DASHBOARD);

        FadeCardHost contentHost = new FadeCardHost();
        contentHost.setBackground(UiTheme.APP_BG);

        Map<String, SidebarNavButton> navButtons = new LinkedHashMap<>();
        Map<String, Component> navStruts = new LinkedHashMap<>();
        final String[] activeNavKey = { NAV_DASHBOARD };

        Runnable[] navigateHolder = new Runnable[1];
        java.util.function.Consumer<String> selectNav = rawKey -> {
            boolean admin = accountService.isAdmin();
            String key = (!admin && NAV_SECURITY_DEVICE.equals(rawKey)) ? NAV_PEOPLE_CARDS : rawKey;
            activeNavKey[0] = key;
            contentHost.showCard(key);
            updateNavButtonStyles(navButtons, key);
            updatePageHeader(key, admin, pageTitleLabel, pageSubtitleLabel);
            headerIconBadge.setNavKey(key);
            if (NAV_DASHBOARD.equals(key) && dashboardPanelRef[0] != null) {
                dashboardPanelRef[0].refreshData();
            } else if (NAV_ATTENDANCE.equals(key)) {
                attendancePanel.refreshData();
                shiftPanel.refreshData();
                reportPanel.refreshData();
                statsPanel.refreshData();
            } else if (NAV_ACCESS.equals(key)) {
                accessPanel.refreshData();
                rulesPolicyPanel.refreshData();
                grantsPolicyPanel.refreshData();
            } else if (NAV_PEOPLE_CARDS.equals(key)) {
                if (admin) {
                    employeePanelRef[0].refreshData();
                    cardPanelRef[0].refreshData();
                    organizationPanel.refreshData();
                } else if (userCardPortalRef[0] != null) {
                    userCardPortalRef[0].refreshData();
                }
            } else if (NAV_SECURITY_DEVICE.equals(key)) {
                securityPanelRef[0].refreshData();
            } else if (NAV_ACCOUNT.equals(key) && accountPanelRef[0] != null) {
                accountPanelRef[0].refresh();
            }
        };

        dashboardPanelRef[0] = new DashboardPanel(
                employeeProvider, cardProvider, attendanceRepo, accessLogRepo, cardPhotoService, selectNav);

        java.util.function.Supplier<String> resolveFocusedCardId = () -> {
            String selected = null;
            String key = activeNavKey[0];
            if (NAV_ATTENDANCE.equals(key)) {
                selected = attendancePanel.getSelectedCardId();
            } else if (NAV_ACCESS.equals(key)) {
                selected = accessPanel.getSelectedCardId();
            } else if (NAV_PEOPLE_CARDS.equals(key)) {
                selected = accountService.isAdmin()
                        ? cardPanelRef[0].getSelectedCardId()
                        : (userCardPortalRef[0] != null ? userCardPortalRef[0].getSelectedCardId() : null);
            }
            return selected != null ? selected : "CARD-001";
        };

        // JCSL & System controls (housed cleanly in the Security & Device section)
        JTextField hostField = new JTextField("127.0.0.1", 12);
        JTextField portField = new JTextField("9025", 6);
        JPasswordField pinField = new JPasswordField("1234", 8);

        JButton deployBtn = new JButton("Cài các thẻ lên jcsl");
        JButton connectBtn = new JButton("Kết nối jcsl");
        JButton verifyPinBtn = new JButton("Verify PIN");
        JButton readChipBtn = new JButton("Đọc trạng thái jcsl");
        JButton disconnectBtn = new JButton("Ngắt kết nối");
        ChipEepromMapPanel chipEepromMapPanel = new ChipEepromMapPanel();
        UiTheme.stylePrimaryButton(deployBtn);
        UiTheme.styleSuccessButton(connectBtn);
        UiTheme.styleSecondaryButton(verifyPinBtn);
        UiTheme.styleSecondaryButton(readChipBtn);
        UiTheme.styleDangerButton(disconnectBtn);
        verifyPinBtn.setEnabled(false);
        readChipBtn.setEnabled(false);
        disconnectBtn.setEnabled(false);

        Runnable refreshEepromMap = () -> {
            if (!apduGateway.isConnected()) {
                chipEepromMapPanel.clearUsage();
                return;
            }
            String targetCardId = resolveFocusedCardId.get();
            try {
                ApduSimulatorCardGateway.CardChipStatus chipStatus = apduGateway.readCardStatus(targetCardId);
                int profileBytes = chipStatus.isChipProfileReady()
                        ? apduGateway.readChipRawCiphertextProfile(targetCardId).map(b -> b.length).orElse(49)
                        : 0;
                int photoBytes = cardPhotoService.loadHostPhoto(targetCardId).map(b -> b.length).orElse(0);
                chipEepromMapPanel.updateUsage(
                        true,
                        profileBytes,
                        photoBytes,
                        chipStatus.getPunchCounter(),
                        chipStatus.isRsaInitialized(),
                        "Thẻ " + targetCardId + " (" + apduGateway.getActiveAidHex() + ")");
            } catch (Exception ignored) {
                chipEepromMapPanel.clearUsage();
            }
        };

        Runnable setConnectedPill = () -> {
            String modeSuffix = apduGateway.isMultiCardMode() ? "Nhiều thẻ" : "1 thẻ";
            String hostPort = hostField.getText().trim() + ":" + portField.getText().trim();
            deviceStatusPill.setConnected(true, "Simulator JCSL (" + modeSuffix + ")");
            ((DeviceModePill) modeBadge).setState(true,
                    "Simulator jcsl — " + modeSuffix + " (" + hostPort + ")");
        };

        Runnable setVirtualPill = () -> {
            deviceStatusPill.setConnected(false, "Thẻ ảo nội bộ");
            ((DeviceModePill) modeBadge).setState(false, "Thẻ ảo nội bộ");
        };

        deployBtn.addActionListener(e -> {
            if (!accountService.isAdmin()) { JOptionPane.showMessageDialog(frame, "Cần đăng nhập quản trị."); return; }
            String host = hostField.getText().trim();
            int port;
            try {
                port = Integer.parseInt(portField.getText().trim());
            } catch (NumberFormatException ex) {
                JOptionPane.showMessageDialog(frame, "Cổng port không hợp lệ.", "Lỗi cài thẻ jcsl",
                        JOptionPane.ERROR_MESSAGE);
                return;
            }
            char[] pinChars = pinField.getPassword();
            deployBtn.setEnabled(false);
            connectBtn.setEnabled(false);
            hostField.setEnabled(false);
            portField.setEnabled(false);
            pinField.setEnabled(false);
            verifyPinBtn.setEnabled(false);
            readChipBtn.setEnabled(false);
            disconnectBtn.setEnabled(false);
            modeBadge.setText("Đang cài các thẻ lên jcsl...");
            modeBadge.setForeground(UiTheme.COLOR_NEUTRAL_FG);

            new SwingWorker<DeployOutcome, Void>() {
                @Override
                protected DeployOutcome doInBackground() {
                    try {
                        int count = apduGateway.deployMultiCards(
                                host,
                                port,
                                ApduSimulatorCardGateway.DEFAULT_DEPLOY_TIMEOUT_MS,
                                cardProvider.findAll(),
                                pinChars);
                        if (pinChars != null && pinChars.length > 0) {
                            for (VirtualCard vc : cardProvider.findAll()) {
                                if (vc.getStatus() == com.nhom11.smartcard.host.model.CardStatus.ACTIVE) {
                                    apduGateway.readRsaPublicKey(vc.getCardId()).ifPresent(pubKey ->
                                            securityRepository.findProfile(vc.getCardId()).ifPresent(prof -> {
                                                prof.setRsaPublicKeyB64(
                                                        com.nhom11.smartcard.host.crypto.RsaCardAuthenticator.encodePublicKey(pubKey));
                                                securityRepository.saveProfile(prof);
                                            }));
                                    cardCryptoService.pushProfileToChipIfConnected(vc.getCardId(), pinChars);
                                }
                            }
                            apduGateway.verifyPin("CARD-001", pinChars);
                        }
                        return new DeployOutcome(true, count, null);
                    } catch (Exception ex) {
                        return new DeployOutcome(false, 0, ex.getMessage());
                    } finally {
                        Arrays.fill(pinChars, '\0');
                    }
                }

                @Override
                protected void done() {
                    DeployOutcome outcome;
                    try {
                        outcome = get();
                    } catch (Exception ex) {
                        outcome = new DeployOutcome(false, 0, ex.getMessage());
                    }
                    pinField.setEnabled(true);
                    if (outcome.deployed) {
                        switchableGateway.useDelegate(apduGateway);
                        deployBtn.setEnabled(accountService.isAdmin());
                        connectBtn.setEnabled(false);
                        hostField.setEnabled(false);
                        portField.setEnabled(false);
                        verifyPinBtn.setEnabled(true);
                        readChipBtn.setEnabled(true);
                        disconnectBtn.setEnabled(true);
                        setConnectedPill.run();
                        updateSimulatorTrace.run();
                        refreshEepromMap.run();
                        chipStatusSummaryLabel.setText("Đã cài " + outcome.count
                                + " thẻ độc lập trên JCSL · RSA-1024 & AES-128 đã sẵn sàng trên chip.");
                        chipStatusSummaryLabel.setForeground(UiTheme.COLOR_ALLOW_FG);
                        ToastManager.show(frame, ToastManager.Type.SUCCESS,
                                "Cài " + outcome.count + " thẻ lên JCSL thành công",
                                "RSA-1024 & AES-128 đã sẵn sàng trên chip Simulator.");
                    } else {
                        switchableGateway.useDelegate(virtualGateway);
                        deployBtn.setEnabled(accountService.isAdmin());
                        connectBtn.setEnabled(true);
                        hostField.setEnabled(true);
                        portField.setEnabled(true);
                        verifyPinBtn.setEnabled(false);
                        readChipBtn.setEnabled(false);
                        disconnectBtn.setEnabled(false);
                        setVirtualPill.run();
                        updateSimulatorTrace.run();
                        chipEepromMapPanel.clearUsage();
                        ToastManager.show(frame, ToastManager.Type.ERROR,
                                "Không cài được các thẻ lên JCSL",
                                outcome.errorMessage);
                    }
                }
            }.execute();
        });

        connectBtn.addActionListener(e -> {
            String host = hostField.getText().trim();
            int port;
            try {
                port = Integer.parseInt(portField.getText().trim());
            } catch (NumberFormatException ex) {
                JOptionPane.showMessageDialog(frame, "Cổng port không hợp lệ.", "Lỗi kết nối jcsl",
                        JOptionPane.ERROR_MESSAGE);
                return;
            }
            char[] pinChars = pinField.getPassword();
            deployBtn.setEnabled(false);
            connectBtn.setEnabled(false);
            hostField.setEnabled(false);
            portField.setEnabled(false);
            pinField.setEnabled(false);
            verifyPinBtn.setEnabled(false);
            readChipBtn.setEnabled(false);
            disconnectBtn.setEnabled(false);
            modeBadge.setText("Đang kết nối tới jcsl...");
            modeBadge.setForeground(UiTheme.COLOR_NEUTRAL_FG);

            new SwingWorker<ConnectOutcome, Void>() {
                @Override
                protected ConnectOutcome doInBackground() {
                    try {
                        apduGateway.connect(host, port);
                        CardGateway.CardGatewayResult pinRes = null;
                        if (pinChars.length > 0) {
                            pinRes = apduGateway.verifyPin(pinChars);
                        }
                        return new ConnectOutcome(true, pinRes, null);
                    } catch (Exception ex) {
                        return new ConnectOutcome(false, null, ex.getMessage());
                    } finally {
                        Arrays.fill(pinChars, '\0');
                    }
                }

                @Override
                protected void done() {
                    ConnectOutcome outcome;
                    try {
                        outcome = get();
                    } catch (Exception ex) {
                        outcome = new ConnectOutcome(false, null, ex.getMessage());
                    }
                    pinField.setEnabled(true);
                    deployBtn.setEnabled(accountService.isAdmin());
                    if (outcome.connected) {
                        switchableGateway.useDelegate(apduGateway);
                        connectBtn.setEnabled(false);
                        hostField.setEnabled(false);
                        portField.setEnabled(false);
                        verifyPinBtn.setEnabled(true);
                        readChipBtn.setEnabled(true);
                        disconnectBtn.setEnabled(true);
                        setConnectedPill.run();
                        updateSimulatorTrace.run();
                        refreshEepromMap.run();
                        chipStatusSummaryLabel.setText("Đã kết nối tới Simulator JCSL ("
                                + hostField.getText().trim() + ":" + portField.getText().trim()
                                + ") · Nhấn 'Đọc trạng thái jcsl' để xem thông số chip.");
                        chipStatusSummaryLabel.setForeground(UiTheme.COLOR_ALLOW_FG);
                        if (outcome.pinResult != null && !outcome.pinResult.isSuccess()) {
                            ToastManager.show(frame, ToastManager.Type.WARNING,
                                    "Kết nối thành công — Cảnh báo PIN trên JCSL",
                                    outcome.pinResult.getMessage() + " (có thể thử lại ở Verify PIN)");
                        } else {
                            ToastManager.show(frame, ToastManager.Type.SUCCESS,
                                    "Đã kết nối Simulator JCSL",
                                    hostField.getText().trim() + ":" + portField.getText().trim());
                        }
                    } else {
                        switchableGateway.useDelegate(virtualGateway);
                        connectBtn.setEnabled(true);
                        hostField.setEnabled(true);
                        portField.setEnabled(true);
                        verifyPinBtn.setEnabled(false);
                        readChipBtn.setEnabled(false);
                        disconnectBtn.setEnabled(false);
                        setVirtualPill.run();
                        updateSimulatorTrace.run();
                        chipEepromMapPanel.clearUsage();
                        ToastManager.show(frame, ToastManager.Type.ERROR,
                                "Không kết nối được Simulator JCSL",
                                outcome.errorMessage);
                    }
                }
            }.execute();
        });

        verifyPinBtn.addActionListener(e -> {
            String targetCardId = resolveFocusedCardId.get();
            char[] pinChars = pinField.getPassword();
            try {
                CardPinService.PinActionResult res = cardPinService.verifyPin(targetCardId, pinChars);
                refreshAllTabs.run();
                updateSimulatorTrace.run();
                refreshEepromMap.run();
                ToastManager.show(
                        frame,
                        res.isSuccess() ? ToastManager.Type.SUCCESS : ToastManager.Type.WARNING,
                        res.isSuccess()
                                ? "Verify PIN thành công (" + targetCardId + ")"
                                : "Verify PIN thất bại (" + targetCardId + ")",
                        res.getMessage());
            } finally {
                Arrays.fill(pinChars, '\0');
            }
        });

        readChipBtn.addActionListener(e -> {
            String targetCardId = resolveFocusedCardId.get();
            try {
                ApduSimulatorCardGateway.CardChipStatus status = apduGateway.readCardStatus(targetCardId);
                ApduSimulatorCardGateway.LastCardAttendance last = apduGateway.readLastAttendance(targetCardId);
                updateSimulatorTrace.run();
                String inlineSummary = "Thẻ " + targetCardId + " (" + apduGateway.getActiveAidHex() + "): "
                        + status.getStatus()
                        + " | PIN: " + (status.isPinValidated() ? "Đã xác thực" : "Chưa")
                        + " (" + status.getPinTriesRemaining() + "/3)"
                        + " | RSA chip: " + (status.isRsaInitialized() ? "Sẵn sàng" : "Chưa")
                        + " | AES chip: " + (status.isChipProfileReady() ? "Đã mã hóa" : "Trống")
                        + " | Lượt quẹt: " + status.getPunchCounter();
                chipStatusSummaryLabel.setText(inlineSummary);
                chipStatusSummaryLabel.setForeground(UiTheme.COLOR_INFO_FG);
                int profileBytes = status.isChipProfileReady()
                        ? apduGateway.readChipRawCiphertextProfile(targetCardId).map(b -> b.length).orElse(49)
                        : 0;
                int photoBytes = status.isPinValidated()
                        ? apduGateway.readCardPhoto(targetCardId).map(b -> b.length).orElse(0)
                        : cardPhotoService.loadHostPhoto(targetCardId).map(b -> b.length).orElse(0);
                chipEepromMapPanel.updateUsage(
                        true,
                        profileBytes,
                        photoBytes,
                        status.getPunchCounter(),
                        status.isRsaInitialized(),
                        "Thẻ " + targetCardId + " · " + (status.isShiftOpen() ? "Ca đang mở" : "Ca đang đóng")
                                + (last.getEventType().isPresent()
                                        ? " · Gần nhất: " + last.getEventType().get()
                                        : ""));
                ToastManager.show(frame, ToastManager.Type.INFO,
                        "Đã đọc trạng thái chip " + targetCardId,
                        inlineSummary);
            } catch (Exception ex) {
                updateSimulatorTrace.run();
                ToastManager.show(frame, ToastManager.Type.ERROR,
                        "Lỗi đọc trạng thái JCSL",
                        ex.getMessage());
            }
        });

        disconnectBtn.addActionListener(e -> {
            apduGateway.disconnect();
            switchableGateway.useDelegate(virtualGateway);
            deployBtn.setEnabled(accountService.isAdmin());
            connectBtn.setEnabled(true);
            hostField.setEnabled(true);
            portField.setEnabled(true);
            verifyPinBtn.setEnabled(false);
            readChipBtn.setEnabled(false);
            disconnectBtn.setEnabled(false);
            setVirtualPill.run();
            updateSimulatorTrace.run();
            chipEepromMapPanel.clearUsage();
            chipStatusSummaryLabel.setText("Chế độ Thẻ ảo nội bộ — chưa kết nối chip JCSL.");
            chipStatusSummaryLabel.setForeground(UiTheme.TEXT_SECONDARY);
            ToastManager.show(frame, ToastManager.Type.INFO,
                    "Đã ngắt kết nối JCSL",
                    "Hệ thống chuyển về chế độ Thẻ ảo nội bộ.");
        });

        JButton resetSeedBtn = new JButton("Nạp lại dữ liệu mẫu");
        UiTheme.styleWarningButton(resetSeedBtn);
        resetSeedBtn.addActionListener(e -> {
            if (!accountService.isAdmin()) { JOptionPane.showMessageDialog(frame, "Cần đăng nhập quản trị."); return; }
            int confirm = JOptionPane.showConfirmDialog(
                    frame,
                    "Khôi phục dữ liệu chấm công và nhật ký về mẫu? Quy tắc và quyền tạm đã lưu sẽ được giữ nguyên.",
                    "Xác nhận nạp dữ liệu mẫu",
                    JOptionPane.YES_NO_OPTION);
            if (confirm == JOptionPane.YES_OPTION) {
                accessLogRepo.clear();
                attendanceRepo.clear();
                InMemoryEmployeeProvider tmpEmp = new InMemoryEmployeeProvider();
                InMemoryVirtualCardProvider tmpCards = new InMemoryVirtualCardProvider();
                FileAttendanceRepository tmpAtt = new FileAttendanceRepository();
                MockSeedDataFactory.populateDemoData(
                        tmpEmp, tmpCards, new InMemoryAccessPolicyProvider(),
                        tmpAtt, null, LocalDate.now());
                for (Employee emp : tmpEmp.findAll()) {
                    employeeProvider.save(emp);
                }
                for (VirtualCard vc : tmpCards.findAll()) {
                    cardProvider.findByCardId(vc.getCardId()).ifPresentOrElse(
                            existing -> { },
                            () -> cardProvider.save(vc));
                }
                for (var rec : tmpAtt.findAll()) {
                    attendanceRepo.save(rec);
                }
                virtualGateway.syncFromRecords(attendanceRepo.findAll());
                lifecycle.applySavedStates();
                cardIssuanceService.ensureSeedSecurityProfiles("1234".toCharArray());
                refreshAllTabs.run();
            }
        });

        JPanel deviceSystemPanel = buildDeviceSystemPanel(
                hostField, portField, pinField,
                deployBtn, connectBtn, verifyPinBtn, readChipBtn, disconnectBtn,
                securityCheck, resetSeedBtn, modeBadge, apduTraceArea,
                chipStatusSummaryLabel, chipEepromMapPanel, apduMonitorPanel, db.getDbFile().toString());

        deviceStatusPill.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (accountService.isAdmin()) {
                    selectNav.accept(NAV_SECURITY_DEVICE);
                    int idx = securityDeviceTabs.indexOfComponent(deviceSystemPanel);
                    if (idx >= 0) {
                        securityDeviceTabs.setSelectedIndex(idx);
                    }
                } else {
                    JOptionPane.showMessageDialog(frame,
                            deviceStatusPill.getStatusText() + "\n" + apduFooterLabel.getText(),
                            "Trạng thái thiết bị thẻ",
                            JOptionPane.INFORMATION_MESSAGE);
                }
            }
        });

        // Build sidebar
        HeaderRolePill headerRoleBadge = new HeaderRolePill();

        SidebarUserCard sidebarUserCard = new SidebarUserCard();
        JPanel sidebar = buildSidebar(navButtons, navStruts, selectNav, sidebarUserCard);

        // Top header bar with Quick Search (Ctrl+K) + Light/Dark Mode toggle
        JButton quickSearchBtn = new JButton("Tìm nhanh  Ctrl+K");
        UiTheme.styleSecondaryButton(quickSearchBtn);
        quickSearchBtn.setFont(quickSearchBtn.getFont().deriveFont(Font.BOLD, 11.5f));
        quickSearchBtn.setToolTipText("Mở bảng tìm kiếm nhanh nhân viên, thẻ và thao tác (Ctrl+K)");

        JButton themeToggleBtn = new JButton("Chế độ Tối");
        UiTheme.styleSecondaryButton(themeToggleBtn);
        themeToggleBtn.setFont(themeToggleBtn.getFont().deriveFont(Font.BOLD, 11.5f));
        themeToggleBtn.setToolTipText("Chuyển đổi giao diện Sáng / Tối");
        themeToggleBtn.addActionListener(e -> {
            boolean nextDark = !UiTheme.isDarkMode();
            UiTheme.applyDarkMode(nextDark, frame);
            themeToggleBtn.setText(nextDark ? "Chế độ Sáng" : "Chế độ Tối");
            // Keep dark sidebar & terminal colors intact after Look&Feel tree update
            sidebar.setBackground(UiTheme.SIDEBAR_BG);
            updateNavButtonStyles(navButtons, activeNavKey[0]);
            apduTraceArea.setBackground(new Color(15, 23, 42));
            apduTraceArea.setForeground(new Color(56, 189, 248));
            ToastManager.show(
                    frame,
                    ToastManager.Type.INFO,
                    nextDark ? "Đã chuyển sang Giao diện Tối" : "Đã chuyển sang Giao diện Sáng",
                    "Bảng màu và thành phần giao diện đã được đồng bộ.");
        });

        HeaderBarPanel headerBar = new HeaderBarPanel(
                headerIconBadge,
                pageTitleLabel,
                pageSubtitleLabel,
                quickSearchBtn,
                themeToggleBtn,
                deviceStatusPill,
                headerRoleBadge);

        // Bottom status footer
        JPanel footerBar = new JPanel(new BorderLayout(12, 0));
        footerBar.setBackground(UiTheme.CARD_BG);
        footerBar.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(1, 0, 0, 0, UiTheme.CARD_BORDER),
                BorderFactory.createEmptyBorder(6, 16, 6, 16)));
        JPanel footerLeft = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        footerLeft.setOpaque(false);
        footerLeft.add(new FooterTagPill("APDU"));
        footerLeft.add(apduFooterLabel);
        FooterDbPill dbBadge = new FooterDbPill("SQLite · " + db.getDbFile().getFileName());
        footerBar.add(footerLeft, BorderLayout.CENTER);
        footerBar.add(dbBadge, BorderLayout.EAST);

        JPanel mainArea = new JPanel(new BorderLayout());
        mainArea.setBackground(UiTheme.APP_BG);
        mainArea.add(headerBar, BorderLayout.NORTH);
        mainArea.add(contentHost, BorderLayout.CENTER);
        mainArea.add(footerBar, BorderLayout.SOUTH);

        JPanel workspacePanel = new JPanel(new BorderLayout());
        workspacePanel.add(sidebar, BorderLayout.WEST);
        workspacePanel.add(mainArea, BorderLayout.CENTER);

        final LoginPanel[] loginPanelRef = new LoginPanel[1];

        final boolean[] autoProbingJcsl = { false };
        Runnable autoProbeJcsl = () -> {
            if (!accountService.isAdmin() || apduGateway.isConnected() || autoProbingJcsl[0]) {
                return;
            }
            String host = hostField.getText().trim();
            int port;
            try {
                port = Integer.parseInt(portField.getText().trim());
            } catch (NumberFormatException ex) {
                return;
            }
            autoProbingJcsl[0] = true;
            char[] pinChars = pinField.getPassword();
            apduFooterLabel.setText("Đang kiểm tra cổng JCSL " + host + ":" + port + "...");
            new SwingWorker<ConnectOutcome, Void>() {
                @Override
                protected ConnectOutcome doInBackground() {
                    try {
                        try (java.net.Socket probe = new java.net.Socket()) {
                            probe.connect(new java.net.InetSocketAddress(host, port), 1200);
                        }
                        apduGateway.connect(host, port);
                        CardGateway.CardGatewayResult pinRes = null;
                        if (pinChars.length > 0) {
                            pinRes = apduGateway.verifyPin(pinChars);
                        }
                        return new ConnectOutcome(true, pinRes, null);
                    } catch (Exception ex) {
                        return new ConnectOutcome(false, null, ex.getMessage());
                    } finally {
                        Arrays.fill(pinChars, '\0');
                    }
                }

                @Override
                protected void done() {
                    autoProbingJcsl[0] = false;
                    ConnectOutcome outcome;
                    try {
                        outcome = get();
                    } catch (Exception ex) {
                        outcome = new ConnectOutcome(false, null, ex.getMessage());
                    }
                    if (outcome.connected && accountService.isAdmin()) {
                        switchableGateway.useDelegate(apduGateway);
                        deployBtn.setEnabled(false);
                        connectBtn.setEnabled(false);
                        hostField.setEnabled(false);
                        portField.setEnabled(false);
                        verifyPinBtn.setEnabled(true);
                        readChipBtn.setEnabled(true);
                        disconnectBtn.setEnabled(true);
                        setConnectedPill.run();
                        updateSimulatorTrace.run();
                    } else {
                        switchableGateway.useDelegate(virtualGateway);
                        setVirtualPill.run();
                        String msg = "JCSL chưa sẵn sàng (" + host + ":" + port + ") — đang dùng Thẻ ảo nội bộ.";
                        appendApduTrace.accept("> [VIRTUAL] " + msg);
                        apduFooterLabel.setText(msg);
                    }
                }
            }.execute();
        };

        Runnable applySessionView = () -> {
            String currentUser = accountService.currentUser();
            if (currentUser == null) {
                frame.setTitle("Nhóm 11 — Đăng nhập Hệ thống Thẻ Nhân viên");
                accessPanel.setScope(false, null);
                attendancePanel.setScope(false, null);
                shiftPanel.setScope(false, null);
                reportPanel.setScope(false, null);
                employeePanelRef[0].setScope(false);
                cardPanelRef[0].setScope(false, null);
                securityPanelRef[0].setScope(false, null);
                dashboardPanelRef[0].setScope(false, null);
                resetSeedBtn.setVisible(false);
                resetSeedBtn.setEnabled(false);
                securityCheck.setVisible(false);
                securityCheck.setEnabled(false);
                securityCheck.setSelected(true);
                deployBtn.setVisible(false);
                deployBtn.setEnabled(false);
                if (loginPanelRef[0] != null) {
                    loginPanelRef[0].refreshMode();
                }
                rootLayout.show(rootContainer, "AUTH");
                return;
            }

            boolean admin = accountService.isAdmin();
            String currentEmpId = accountService.currentEmployeeId();
            if (admin) {
                frame.setTitle("SmartCard HR — Quản trị hệ thống (" + currentUser + ")");
            } else {
                frame.setTitle("SmartCard HR — Nhân viên (" + currentUser + ")");
            }
            headerRoleBadge.setSessionUser(currentUser, admin);
            sidebarUserCard.setSessionUser(currentUser, admin);

            dashboardPanelRef[0].setScope(admin, currentEmpId);
            attendancePanel.setScope(admin, currentEmpId);
            shiftPanel.setScope(admin, currentEmpId);
            reportPanel.setScope(admin, currentEmpId);
            accessPanel.setScope(admin, currentEmpId);
            employeePanelRef[0].setScope(admin);
            cardPanelRef[0].setScope(admin, currentEmpId);
            securityPanelRef[0].setScope(admin, currentEmpId);
            if (userCardPortalRef[0] != null) {
                userCardPortalRef[0].setEmployeeScope(currentEmpId);
            }

            // Configure role-tailored sidebar labels, visibility, and theme
            applySidebarRoleLayout(navButtons, navStruts, admin);

            resetSeedBtn.setVisible(admin);
            resetSeedBtn.setEnabled(admin);
            securityCheck.setVisible(admin);
            securityCheck.setEnabled(admin);
            if (!admin) {
                securityCheck.setSelected(true);
            }
            deployBtn.setVisible(admin);
            deployBtn.setEnabled(admin && !apduGateway.isConnected());

            rebuildSubTabs(attendanceTabs, new TabItem[] {
                    new TabItem("Chấm công (Vào / Ra)", attendancePanel, true),
                    new TabItem("Tính giờ làm", shiftPanel, true),
                    new TabItem("Lịch sử & Báo cáo", reportPanel, true),
                    new TabItem("Thống kê tổng hợp", statsPanel, admin)
            });

            rebuildSubTabs(accessTabs, new TabItem[] {
                    new TabItem("Kiểm tra qua cửa", accessPanel, true),
                    new TabItem("Quy tắc cố định", rulesPolicyPanel, admin),
                    new TabItem("Ngoại lệ & Quyền tạm", grantsPolicyPanel, admin)
            });

            rebuildSubTabs(peopleCardsTabs, new TabItem[] {
                    new TabItem("Hồ sơ nhân viên", employeePanelRef[0], admin),
                    new TabItem("Quản lý Thẻ & PIN", cardPanelRef[0], true),
                    new TabItem("Phòng ban & Chức vụ", organizationPanel, admin)
            });

            rebuildSubTabs(securityDeviceTabs, new TabItem[] {
                    new TabItem("Xác thực AES / RSA", securityPanelRef[0], true),
                    new TabItem("Thiết bị JCSL & Hệ thống", deviceSystemPanel, admin)
            });

            contentHost.removeAll();
            contentHost.add(dashboardPanelRef[0], NAV_DASHBOARD);
            contentHost.add(attendanceTabs, NAV_ATTENDANCE);
            if (admin) {
                contentHost.add(accessTabs, NAV_ACCESS);
                contentHost.add(peopleCardsTabs, NAV_PEOPLE_CARDS);
                contentHost.add(securityDeviceTabs, NAV_SECURITY_DEVICE);
            } else {
                contentHost.add(accessPanel, NAV_ACCESS);
                contentHost.add(userCardPortalRef[0], NAV_PEOPLE_CARDS);
            }
            contentHost.add(accountPanelRef[0], NAV_ACCOUNT);

            refreshAllTabs.run();
            if (accountPanelRef[0] != null) {
                accountPanelRef[0].refresh();
            }
            selectNav.accept(NAV_DASHBOARD);
            rootLayout.show(rootContainer, "WORKSPACE");
            if (admin) {
                autoProbeJcsl.run();
            }
        };

        sidebarUserCard.onLogout(() -> {
            accountService.logout();
            applySessionView.run();
        });

        Runnable openCommandPalette = () -> {
            if (accountService.currentUser() == null) {
                return;
            }
            boolean admin = accountService.isAdmin();
            String empScope = accountService.currentEmployeeId();
            List<CommandPaletteDialog.PaletteItem> items = new ArrayList<>();

            items.add(new CommandPaletteDialog.PaletteItem("Điều hướng",
                    admin ? "Tổng quan hệ thống" : "Trang chủ cá nhân",
                    "Chuyển tới màn hình chính và KPI", UiTheme.PRIMARY,
                    () -> selectNav.accept(NAV_DASHBOARD)));
            items.add(new CommandPaletteDialog.PaletteItem("Điều hướng",
                    admin ? "Chấm công & Báo cáo" : "Chấm công của tôi",
                    "Mở quẹt thẻ vào/ra và lịch sử công", UiTheme.PRIMARY,
                    () -> selectNav.accept(NAV_ATTENDANCE)));
            items.add(new CommandPaletteDialog.PaletteItem("Điều hướng",
                    admin ? "Kiểm soát ra vào & Sơ đồ cửa" : "Ra vào khu vực",
                    "Mở mô phỏng cửa từ và FloorPlanPanel", UiTheme.PRIMARY,
                    () -> selectNav.accept(NAV_ACCESS)));
            items.add(new CommandPaletteDialog.PaletteItem("Điều hướng",
                    admin ? "Nhân sự & Thẻ thông minh" : "Thẻ & Bảo mật của tôi",
                    "Quản lý hồ sơ nhân viên, thẻ và mã PIN", UiTheme.PRIMARY,
                    () -> selectNav.accept(NAV_PEOPLE_CARDS)));
            if (admin) {
                items.add(new CommandPaletteDialog.PaletteItem("Điều hướng",
                        "Bảo mật AES/RSA & Thiết bị JCSL",
                        "Kiểm tra mật mã chip, EEPROM và APDU Monitor", UiTheme.PRIMARY,
                        () -> selectNav.accept(NAV_SECURITY_DEVICE)));
                items.add(new CommandPaletteDialog.PaletteItem("Tác vụ",
                        "Mở Simulator JCSL & Bản đồ EEPROM",
                        "Chuyển thẳng tới tab cấu hình chip JCSL", new Color(124, 58, 237),
                        () -> {
                            selectNav.accept(NAV_SECURITY_DEVICE);
                            int idx = securityDeviceTabs.indexOfComponent(deviceSystemPanel);
                            if (idx >= 0) {
                                securityDeviceTabs.setSelectedIndex(idx);
                            }
                        }));
            }
            items.add(new CommandPaletteDialog.PaletteItem("Điều hướng",
                    admin ? "Tài khoản" : "Tài khoản & Hồ sơ",
                    "Xem hồ sơ đăng nhập và đổi mật khẩu", UiTheme.PRIMARY,
                    () -> selectNav.accept(NAV_ACCOUNT)));

            items.add(new CommandPaletteDialog.PaletteItem("Giao diện",
                    UiTheme.isDarkMode() ? "Chuyển sang Chế độ Sáng (Light)" : "Chuyển sang Chế độ Tối (Dark)",
                    "Đổi chủ đề FlatLaf toàn ứng dụng ngay lập tức", new Color(217, 119, 6),
                    themeToggleBtn::doClick));
            items.add(new CommandPaletteDialog.PaletteItem("Tác vụ",
                    "Làm mới toàn bộ dữ liệu",
                    "Đồng bộ lại bảng biểu, thẻ và log từ SQLite", UiTheme.SUCCESS,
                    () -> {
                        refreshAllTabs.run();
                        ToastManager.show(frame, ToastManager.Type.SUCCESS,
                                "Đã làm mới dữ liệu", "Tất cả màn hình đã được đồng bộ.");
                    }));
            items.add(new CommandPaletteDialog.PaletteItem("Hệ thống",
                    "Đăng xuất phiên làm việc",
                    "Quay lại màn hình đăng nhập SmartCard", UiTheme.DANGER,
                    () -> {
                        accountService.logout();
                        applySessionView.run();
                    }));

            for (Employee emp : employeeProvider.findAll()) {
                if (!admin && (empScope == null || !empScope.equals(emp.getEmployeeId()))) {
                    continue;
                }
                items.add(new CommandPaletteDialog.PaletteItem("Nhân viên",
                        emp.getEmployeeId() + " — " + emp.getFullName(),
                        emp.getDepartment() + " · " + emp.getPosition(),
                        new Color(13, 148, 136),
                        () -> selectNav.accept(NAV_PEOPLE_CARDS)));
            }

            for (VirtualCard vc : cardProvider.findAll()) {
                if (!admin && (empScope == null || !empScope.equals(vc.getEmployeeId()))) {
                    continue;
                }
                items.add(new CommandPaletteDialog.PaletteItem("Thẻ thông minh",
                        vc.getCardId() + " [" + vc.getStatus() + "]",
                        "Chủ thẻ: " + vc.getEmployeeId() + " · PIN tries còn: "
                                + cardPinService.getTriesRemaining(vc.getCardId()) + "/3",
                        new Color(37, 99, 235),
                        () -> selectNav.accept(NAV_PEOPLE_CARDS)));
            }

            CommandPaletteDialog.open(frame, items);
        };

        quickSearchBtn.addActionListener(e -> openCommandPalette.run());
        frame.getRootPane().registerKeyboardAction(
                e -> openCommandPalette.run(),
                KeyStroke.getKeyStroke(KeyEvent.VK_K, InputEvent.CTRL_DOWN_MASK),
                JComponent.WHEN_IN_FOCUSED_WINDOW);

        accountPanelRef[0] = new AccountPanel(
                accountService, employeeProvider, cardProvider, cardPhotoService, updateSimulatorTrace, applySessionView);
        loginPanelRef[0] = new LoginPanel(
                accountService,
                employeeProvider,
                cardProvider,
                cardPinService,
                cardCryptoService,
                applySessionView,
                updateSimulatorTrace);

        attendanceTabs.addChangeListener(() -> {
            Component c = attendanceTabs.getSelectedComponent();
            if (c == attendancePanel) attendancePanel.refreshData();
            else if (c == shiftPanel) shiftPanel.refreshData();
            else if (c == reportPanel) reportPanel.refreshData();
            else if (c == statsPanel) statsPanel.refreshData();
        });
        accessTabs.addChangeListener(() -> {
            Component c = accessTabs.getSelectedComponent();
            if (c == accessPanel) accessPanel.refreshData();
            else if (c == rulesPolicyPanel) rulesPolicyPanel.refreshData();
            else if (c == grantsPolicyPanel) grantsPolicyPanel.refreshData();
        });
        peopleCardsTabs.addChangeListener(() -> {
            Component c = peopleCardsTabs.getSelectedComponent();
            if (c == employeePanelRef[0]) employeePanelRef[0].refreshData();
            else if (c == cardPanelRef[0]) cardPanelRef[0].refreshData();
        });
        securityDeviceTabs.addChangeListener(() -> {
            Component c = securityDeviceTabs.getSelectedComponent();
            if (c == securityPanelRef[0]) securityPanelRef[0].refreshData();
        });

        rootContainer.add(loginPanelRef[0], "AUTH");
        rootContainer.add(workspacePanel, "WORKSPACE");
        applySessionView.run();
        frame.setVisible(true);
    }

    private static AnimatedPillTabbedPane createSubTabbedPane() {
        AnimatedPillTabbedPane pane = new AnimatedPillTabbedPane();
        pane.setBorder(BorderFactory.createEmptyBorder(10, 14, 10, 14));
        return pane;
    }

    private static void rebuildSubTabs(AnimatedPillTabbedPane pane, TabItem[] items) {
        Component prev = pane.getSelectedComponent();
        pane.removeAllTabs();
        for (TabItem item : items) {
            if (item.visible) {
                pane.addTab(item.title, item.component);
            }
        }
        if (prev != null && pane.indexOfComponent(prev) >= 0) {
            pane.setSelectedComponent(prev);
        } else if (pane.getTabCount() > 0) {
            pane.setSelectedIndex(0);
        }
    }

    private JPanel buildSidebar(
            Map<String, SidebarNavButton> navButtons,
            Map<String, Component> navStruts,
            java.util.function.Consumer<String> onSelect,
            SidebarUserCard userCard) {
        JPanel sidebar = new JPanel(new BorderLayout());
        sidebar.setBackground(UiTheme.SIDEBAR_BG);
        sidebar.putClientProperty("uiKeepDarkSurface", Boolean.TRUE);
        sidebar.setPreferredSize(new Dimension(238, 700));
        sidebar.setBorder(BorderFactory.createEmptyBorder(18, 14, 16, 14));

        JPanel brandBox = new JPanel(new BorderLayout(11, 0));
        brandBox.setOpaque(false);
        brandBox.setBorder(BorderFactory.createEmptyBorder(0, 4, 20, 4));
        JPanel brandText = new JPanel(new BorderLayout(0, 2));
        brandText.setOpaque(false);
        JLabel brandTitle = new JLabel("SmartCard HR");
        brandTitle.setFont(brandTitle.getFont().deriveFont(Font.BOLD, 18.5f));
        brandTitle.setForeground(Color.WHITE);
        JLabel brandSub = new JLabel("Nhóm 11 · Java Card");
        brandSub.setFont(brandSub.getFont().deriveFont(11.5f));
        brandSub.setForeground(new Color(148, 163, 184));
        brandText.add(brandTitle, BorderLayout.NORTH);
        brandText.add(brandSub, BorderLayout.SOUTH);
        SidebarBrandLogo brandLogo = new SidebarBrandLogo();
        JPanel brandLogoWrap = new JPanel(new FlowLayout(FlowLayout.CENTER, 0, 0));
        brandLogoWrap.setOpaque(false);
        brandLogoWrap.add(brandLogo);
        brandBox.add(brandLogoWrap, BorderLayout.WEST);
        brandBox.add(brandText, BorderLayout.CENTER);

        JPanel menuList = new JPanel();
        menuList.setLayout(new BoxLayout(menuList, BoxLayout.Y_AXIS));
        menuList.setOpaque(false);

        addNavButton(menuList, navButtons, navStruts, NAV_DASHBOARD, "Tổng quan", onSelect);
        addNavButton(menuList, navButtons, navStruts, NAV_ATTENDANCE, "Chấm công & Báo cáo", onSelect);
        addNavButton(menuList, navButtons, navStruts, NAV_ACCESS, "Kiểm soát ra vào", onSelect);
        addNavButton(menuList, navButtons, navStruts, NAV_PEOPLE_CARDS, "Nhân sự & Thẻ", onSelect);
        addNavButton(menuList, navButtons, navStruts, NAV_SECURITY_DEVICE, "Bảo mật & Thiết bị", onSelect);
        addNavButton(menuList, navButtons, navStruts, NAV_ACCOUNT, "Tài khoản", onSelect);

        final boolean[] collapsed = { false };
        SidebarCollapseButton collapseBtn = new SidebarCollapseButton();
        collapseBtn.addActionListener(e -> {
            collapsed[0] = !collapsed[0];
            boolean c = collapsed[0];
            collapseBtn.setCollapsed(c);
            sidebar.setPreferredSize(new Dimension(c ? 78 : 238, 700));
            sidebar.setBorder(BorderFactory.createEmptyBorder(18, c ? 10 : 14, 16, c ? 10 : 14));
            brandText.setVisible(!c);
            brandBox.removeAll();
            if (c) {
                brandBox.setBorder(BorderFactory.createEmptyBorder(0, 0, 18, 0));
                brandBox.add(brandLogoWrap, BorderLayout.CENTER);
            } else {
                brandBox.setBorder(BorderFactory.createEmptyBorder(0, 4, 20, 4));
                brandBox.add(brandLogoWrap, BorderLayout.WEST);
                brandBox.add(brandText, BorderLayout.CENTER);
            }
            for (SidebarNavButton btn : navButtons.values()) {
                btn.setCollapsed(c);
            }
            userCard.setCollapsed(c);
            sidebar.revalidate();
            sidebar.repaint();
            if (sidebar.getParent() != null) {
                sidebar.getParent().revalidate();
                sidebar.getParent().repaint();
            }
        });

        JPanel bottomStack = new JPanel(new BorderLayout(0, 8));
        bottomStack.setOpaque(false);
        bottomStack.add(collapseBtn, BorderLayout.NORTH);
        bottomStack.add(userCard, BorderLayout.SOUTH);

        sidebar.add(brandBox, BorderLayout.NORTH);
        sidebar.add(menuList, BorderLayout.CENTER);
        sidebar.add(bottomStack, BorderLayout.SOUTH);
        return sidebar;
    }

    private static void addNavButton(
            JPanel container,
            Map<String, SidebarNavButton> navButtons,
            Map<String, Component> navStruts,
            String key,
            String label,
            java.util.function.Consumer<String> onSelect) {
        SidebarNavButton btn = new SidebarNavButton(key, label);
        btn.addActionListener(e -> onSelect.accept(key));
        navButtons.put(key, btn);
        Component strut = Box.createVerticalStrut(6);
        navStruts.put(key, strut);
        container.add(btn);
        container.add(strut);
    }

    private static void applySidebarRoleLayout(
            Map<String, SidebarNavButton> navButtons,
            Map<String, Component> navStruts,
            boolean admin) {
        for (SidebarNavButton btn : navButtons.values()) {
            btn.setUserTheme(!admin);
        }
        setNavItem(navButtons, navStruts, NAV_DASHBOARD, admin ? "Tổng quan" : "Trang chủ", true);
        setNavItem(navButtons, navStruts, NAV_ATTENDANCE, admin ? "Chấm công & Báo cáo" : "Chấm công của tôi", true);
        setNavItem(navButtons, navStruts, NAV_ACCESS, admin ? "Kiểm soát ra vào" : "Ra vào khu vực", true);
        setNavItem(navButtons, navStruts, NAV_PEOPLE_CARDS, admin ? "Nhân sự & Thẻ" : "Thẻ & Bảo mật của tôi", true);
        setNavItem(navButtons, navStruts, NAV_SECURITY_DEVICE, "Bảo mật & Thiết bị", admin);
        setNavItem(navButtons, navStruts, NAV_ACCOUNT, admin ? "Tài khoản" : "Tài khoản & Hồ sơ", true);
    }

    private static void setNavItem(
            Map<String, SidebarNavButton> navButtons,
            Map<String, Component> navStruts,
            String key,
            String label,
            boolean visible) {
        SidebarNavButton btn = navButtons.get(key);
        if (btn != null) {
            btn.setText(label);
            btn.setVisible(visible);
        }
        Component strut = navStruts.get(key);
        if (strut != null) {
            strut.setVisible(visible);
        }
    }

    private static void updateNavButtonStyles(Map<String, SidebarNavButton> navButtons, String activeKey) {
        for (Map.Entry<String, SidebarNavButton> entry : navButtons.entrySet()) {
            entry.getValue().setActive(entry.getKey().equals(activeKey));
        }
    }

    static final class SidebarNavButton extends JButton {
        private final String navKey;
        private final String fullLabel;
        private boolean active = false;
        private boolean collapsed = false;
        private boolean userTheme = false;
        private float hoverProgress = 0f;
        private boolean hovering = false;
        private final Timer hoverTimer;

        SidebarNavButton(String navKey, String label) {
            super(label, new SidebarIcon(navKey, UiTheme.SIDEBAR_TEXT));
            this.navKey = navKey;
            this.fullLabel = label;
            setIconTextGap(11);
            setHorizontalAlignment(SwingConstants.LEFT);
            setMaximumSize(new Dimension(Integer.MAX_VALUE, 42));
            setPreferredSize(new Dimension(210, 42));
            setFont(getFont().deriveFont(Font.BOLD, 13f));
            setForeground(UiTheme.SIDEBAR_TEXT);
            setOpaque(false);
            setContentAreaFilled(false);
            setBorderPainted(false);
            setFocusPainted(false);
            setBorder(BorderFactory.createEmptyBorder(8, 14, 8, 12));
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));

            hoverTimer = new Timer(16, e -> {
                float target = hovering ? 1f : 0f;
                float diff = target - hoverProgress;
                if (Math.abs(diff) <= 0.04f) {
                    hoverProgress = target;
                    ((Timer) e.getSource()).stop();
                } else {
                    hoverProgress += diff * 0.25f;
                }
                repaint();
            });
            hoverTimer.setRepeats(true);

            addMouseListener(new MouseAdapter() {
                @Override
                public void mouseEntered(MouseEvent e) {
                    hovering = true;
                    if (!hoverTimer.isRunning()) hoverTimer.start();
                }

                @Override
                public void mouseExited(MouseEvent e) {
                    hovering = false;
                    if (!hoverTimer.isRunning()) hoverTimer.start();
                }
            });
        }

        void setUserTheme(boolean userTheme) {
            this.userTheme = userTheme;
            repaint();
        }

        @Override
        public void updateUI() {
            super.updateUI();
            setForeground(active ? Color.WHITE : UiTheme.SIDEBAR_TEXT);
            setOpaque(false);
            setContentAreaFilled(false);
            setBorderPainted(false);
        }

        void setActive(boolean active) {
            this.active = active;
            setIcon(new SidebarIcon(navKey, active ? Color.WHITE : UiTheme.SIDEBAR_TEXT));
            setForeground(active ? Color.WHITE : UiTheme.SIDEBAR_TEXT);
            repaint();
        }

        void setCollapsed(boolean collapsed) {
            this.collapsed = collapsed;
            if (collapsed) {
                setText("");
                setIconTextGap(0);
                setHorizontalAlignment(SwingConstants.CENTER);
                setPreferredSize(new Dimension(54, 42));
                setBorder(BorderFactory.createEmptyBorder(8, 0, 8, 0));
                setToolTipText(fullLabel);
            } else {
                setText(fullLabel);
                setIconTextGap(11);
                setHorizontalAlignment(SwingConstants.LEFT);
                setPreferredSize(new Dimension(210, 42));
                setBorder(BorderFactory.createEmptyBorder(8, 14, 8, 12));
                setToolTipText(null);
            }
            revalidate();
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int w = getWidth();
            int h = getHeight();

            if (active) {
                if (userTheme) {
                    g2.setPaint(new GradientPaint(0, 0, new Color(15, 118, 110), w, h, new Color(5, 150, 105)));
                    g2.fillRoundRect(0, 0, w, h, 11, 11);
                    g2.setColor(new Color(110, 231, 183));
                } else {
                    g2.setPaint(new GradientPaint(0, 0, new Color(30, 58, 138), w, h, new Color(37, 99, 235)));
                    g2.fillRoundRect(0, 0, w, h, 11, 11);
                    g2.setColor(new Color(147, 197, 253));
                }
                g2.fillRoundRect(2, 8, 3, h - 16, 3, 3);
            } else if (hoverProgress > 0.01f) {
                int alpha = Math.min(255, Math.round(hoverProgress * 220f));
                g2.setColor(new Color(30, 41, 59, alpha));
                g2.fillRoundRect(0, 0, w, h, 11, 11);
            }
            g2.dispose();
            super.paintComponent(g);
        }
    }

    static final class SidebarCollapseButton extends JButton {
        private boolean collapsed = false;
        private boolean hovering = false;

        SidebarCollapseButton() {
            setOpaque(false);
            setContentAreaFilled(false);
            setBorderPainted(false);
            setFocusPainted(false);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            setPreferredSize(new Dimension(210, 30));
            setToolTipText("Thu gọn thanh điều hướng");
            addMouseListener(new MouseAdapter() {
                @Override
                public void mouseEntered(MouseEvent e) {
                    hovering = true;
                    repaint();
                }

                @Override
                public void mouseExited(MouseEvent e) {
                    hovering = false;
                    repaint();
                }
            });
        }

        void setCollapsed(boolean collapsed) {
            this.collapsed = collapsed;
            setPreferredSize(new Dimension(collapsed ? 54 : 210, 30));
            setToolTipText(collapsed ? "Mở rộng thanh điều hướng" : "Thu gọn thanh điều hướng");
            revalidate();
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int w = getWidth();
            int h = getHeight();

            g2.setColor(hovering ? new Color(30, 41, 59, 230) : new Color(30, 41, 59, 120));
            g2.fillRoundRect(0, 0, w - 1, h - 1, 9, 9);
            g2.setColor(hovering ? new Color(148, 163, 184, 120) : new Color(148, 163, 184, 48));
            g2.drawRoundRect(0, 0, w - 1, h - 1, 9, 9);

            // Double chevron icon (« when expanded, » when collapsed)
            int cx = w / 2;
            int cy = h / 2;
            g2.setColor(hovering ? Color.WHITE : UiTheme.SIDEBAR_TEXT);
            g2.setStroke(new BasicStroke(1.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            if (!collapsed) {
                // « pointing left
                g2.drawLine(cx - 1, cy - 4, cx - 5, cy);
                g2.drawLine(cx - 5, cy, cx - 1, cy + 4);
                g2.drawLine(cx + 5, cy - 4, cx + 1, cy);
                g2.drawLine(cx + 1, cy, cx + 5, cy + 4);
            } else {
                // » pointing right
                g2.drawLine(cx - 5, cy - 4, cx - 1, cy);
                g2.drawLine(cx - 1, cy, cx - 5, cy + 4);
                g2.drawLine(cx + 1, cy - 4, cx + 5, cy);
                g2.drawLine(cx + 5, cy, cx + 1, cy + 4);
            }
            g2.dispose();
        }
    }

    static final class SidebarUserCard extends JPanel {
        private String username = "-";
        private boolean admin = false;
        private final JLabel nameLabel = new JLabel("-");
        private final RolePillBadge rolePill = new RolePillBadge();
        private final AvatarBadge avatarBadge = new AvatarBadge();
        private final LogoutPillButton logoutBtn = new LogoutPillButton();
        private final JPanel topRow = new JPanel(new BorderLayout(10, 0));
        private final JPanel textStack = new JPanel();
        private final JPanel avatarCenterWrap = new JPanel(new FlowLayout(FlowLayout.CENTER, 0, 0));

        SidebarUserCard() {
            setLayout(new BorderLayout(0, 12));
            setOpaque(false);
            setBorder(BorderFactory.createEmptyBorder(14, 14, 12, 14));

            topRow.setOpaque(false);
            avatarCenterWrap.setOpaque(false);
            avatarCenterWrap.add(avatarBadge);
            topRow.add(avatarCenterWrap, BorderLayout.WEST);

            textStack.setLayout(new BoxLayout(textStack, BoxLayout.Y_AXIS));
            textStack.setOpaque(false);

            nameLabel.setFont(nameLabel.getFont().deriveFont(Font.BOLD, 13.5f));
            nameLabel.setForeground(Color.WHITE);
            nameLabel.setAlignmentX(Component.LEFT_ALIGNMENT);
            rolePill.setAlignmentX(Component.LEFT_ALIGNMENT);

            textStack.add(nameLabel);
            textStack.add(Box.createVerticalStrut(4));
            textStack.add(rolePill);

            topRow.add(textStack, BorderLayout.CENTER);
            add(topRow, BorderLayout.NORTH);
            add(logoutBtn, BorderLayout.SOUTH);
        }

        void setCollapsed(boolean collapsed) {
            textStack.setVisible(!collapsed);
            topRow.removeAll();
            if (collapsed) {
                setBorder(BorderFactory.createEmptyBorder(10, 8, 10, 8));
                topRow.add(avatarCenterWrap, BorderLayout.CENTER);
                avatarBadge.setToolTipText(username + (admin ? " (Quản trị viên)" : " (Nhân viên)"));
            } else {
                setBorder(BorderFactory.createEmptyBorder(14, 14, 12, 14));
                topRow.add(avatarCenterWrap, BorderLayout.WEST);
                topRow.add(textStack, BorderLayout.CENTER);
                avatarBadge.setToolTipText(null);
            }
            logoutBtn.setCollapsed(collapsed);
            revalidate();
            repaint();
        }

        void setSessionUser(String username, boolean admin) {
            this.username = (username == null || username.isBlank()) ? "Guest" : username.trim();
            this.admin = admin;
            nameLabel.setText(this.username);
            avatarBadge.update(this.username, admin);
            rolePill.update(admin);
            if (!textStack.isVisible()) {
                avatarBadge.setToolTipText(this.username + (admin ? " (Quản trị viên)" : " (Nhân viên)"));
            }
            repaint();
        }

        void onLogout(Runnable action) {
            for (var l : logoutBtn.getActionListeners()) {
                logoutBtn.removeActionListener(l);
            }
            logoutBtn.addActionListener(e -> action.run());
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int w = getWidth();
            int h = getHeight();

            g2.setColor(new Color(2, 6, 23, 85));
            g2.fillRoundRect(1, 3, w - 2, h - 3, 16, 16);

            g2.setPaint(new GradientPaint(0, 0, new Color(30, 41, 59), 0, h, new Color(21, 30, 48)));
            g2.fillRoundRect(0, 0, w - 1, h - 2, 16, 16);

            g2.setColor(new Color(255, 255, 255, 24));
            g2.drawLine(14, 1, w - 15, 1);

            g2.setColor(new Color(148, 163, 184, 58));
            g2.drawRoundRect(0, 0, w - 1, h - 2, 16, 16);
            g2.dispose();
        }

        private static final class AvatarBadge extends JPanel {
            private String initials = "AD";
            private boolean isAdmin = true;

            AvatarBadge() {
                setOpaque(false);
                setPreferredSize(new Dimension(40, 40));
            }

            void update(String username, boolean admin) {
                this.isAdmin = admin;
                String clean = username.replaceAll("[^A-Za-z0-9]", "");
                if (clean.length() >= 2) {
                    initials = clean.substring(0, 2).toUpperCase(Locale.ROOT);
                } else if (!clean.isEmpty()) {
                    initials = clean.toUpperCase(Locale.ROOT);
                } else {
                    initials = admin ? "AD" : "NV";
                }
                repaint();
            }

            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

                Color c1 = isAdmin ? new Color(37, 99, 235) : new Color(13, 148, 136);
                Color c2 = isAdmin ? new Color(99, 102, 241) : new Color(16, 185, 129);
                g2.setPaint(new GradientPaint(0, 0, c1, 38, 38, c2));
                g2.fillOval(1, 1, 36, 36);

                g2.setColor(new Color(255, 255, 255, 70));
                g2.drawOval(1, 1, 36, 36);

                g2.setColor(Color.WHITE);
                Font f = (getFont() != null ? getFont() : UiTheme.resolveCrispFont(13)).deriveFont(Font.BOLD, 13.5f);
                g2.setFont(f);
                FontMetrics fm = g2.getFontMetrics();
                int tx = 19 - fm.stringWidth(initials) / 2;
                int ty = 19 + (fm.getAscent() - fm.getDescent()) / 2;
                g2.drawString(initials, tx, ty);

                // Admin golden key badge; regular employees show no corner badge
                if (isAdmin) {
                    g2.setColor(new Color(21, 30, 48));
                    g2.fillOval(23, 23, 16, 16);
                    g2.setColor(new Color(250, 204, 21, 170));
                    g2.setStroke(new BasicStroke(1f));
                    g2.drawOval(23, 23, 15, 15);

                    // Crisp vector golden key inside badge
                    g2.setColor(new Color(250, 204, 21));
                    g2.setStroke(new BasicStroke(1.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                    g2.drawOval(26, 28, 4, 4);
                    g2.drawLine(30, 30, 36, 30);
                    g2.drawLine(34, 30, 34, 33);
                    g2.drawLine(36, 30, 36, 32);
                }
                g2.dispose();
            }
        }

        private static final class RolePillBadge extends JPanel {
            private String text = "Quản trị viên";
            private boolean isAdmin = true;

            RolePillBadge() {
                setOpaque(false);
                setPreferredSize(new Dimension(112, 20));
                setMaximumSize(new Dimension(130, 20));
            }

            void update(boolean admin) {
                this.isAdmin = admin;
                this.text = admin ? "Quản trị viên" : "Nhân viên";
                repaint();
            }

            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

                Font f = (getFont() != null ? getFont() : UiTheme.resolveCrispFont(11)).deriveFont(Font.BOLD, 10.5f);
                g2.setFont(f);
                FontMetrics fm = g2.getFontMetrics();
                int pw = fm.stringWidth(text) + 16;
                int ph = 18;

                if (isAdmin) {
                    g2.setColor(new Color(37, 99, 235, 65));
                    g2.fillRoundRect(0, 1, pw, ph, ph, ph);
                    g2.setColor(new Color(96, 165, 250, 130));
                    g2.drawRoundRect(0, 1, pw - 1, ph - 1, ph, ph);
                    g2.setColor(new Color(191, 219, 254));
                } else {
                    g2.setColor(new Color(16, 185, 129, 45));
                    g2.fillRoundRect(0, 1, pw, ph, ph, ph);
                    g2.setColor(new Color(52, 211, 153, 120));
                    g2.drawRoundRect(0, 1, pw - 1, ph - 1, ph, ph);
                    g2.setColor(new Color(167, 243, 208));
                }
                g2.drawString(text, 8, 1 + (ph + fm.getAscent() - fm.getDescent()) / 2);
                g2.dispose();
            }
        }

        private static final class LogoutPillButton extends JButton {
            private float hover = 0f;
            private boolean hovering = false;
            private final Timer timer;

            LogoutPillButton() {
                super("Đăng xuất", new ExitIcon());
                setIconTextGap(8);
                setFont(getFont().deriveFont(Font.BOLD, 12.5f));
                setForeground(new Color(252, 165, 165));
                setPreferredSize(new Dimension(180, 34));
                setOpaque(false);
                setContentAreaFilled(false);
                setBorderPainted(false);
                setFocusPainted(false);
                setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
                setToolTipText("Đăng xuất");

                timer = new Timer(16, e -> {
                    float target = hovering ? 1f : 0f;
                    float diff = target - hover;
                    if (Math.abs(diff) <= 0.05f) {
                        hover = target;
                        ((Timer) e.getSource()).stop();
                    } else {
                        hover += diff * 0.25f;
                    }
                    setForeground(hover > 0.5f ? Color.WHITE : new Color(252, 165, 165));
                    repaint();
                });
                timer.setRepeats(true);

                addMouseListener(new MouseAdapter() {
                    @Override
                    public void mouseEntered(MouseEvent e) {
                        hovering = true;
                        if (!timer.isRunning()) timer.start();
                    }

                    @Override
                    public void mouseExited(MouseEvent e) {
                        hovering = false;
                        if (!timer.isRunning()) timer.start();
                    }
                });
            }

            void setCollapsed(boolean collapsed) {
                if (collapsed) {
                    setText("");
                    setIconTextGap(0);
                    setPreferredSize(new Dimension(42, 34));
                } else {
                    setText("Đăng xuất");
                    setIconTextGap(8);
                    setPreferredSize(new Dimension(180, 34));
                }
                revalidate();
                repaint();
            }

            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                int w = getWidth();
                int h = getHeight();

                int r = Math.round(52 + (220 - 52) * hover);
                int gr = Math.round(31 + (38 - 31) * hover);
                int b = Math.round(42 + (38 - 42) * hover);
                g2.setColor(new Color(r, gr, b, Math.round(180 + 75 * hover)));
                g2.fillRoundRect(0, 0, w - 1, h - 1, 10, 10);

                g2.setColor(new Color(248, 113, 113, Math.round(80 + 120 * hover)));
                g2.drawRoundRect(0, 0, w - 1, h - 1, 10, 10);
                g2.dispose();
                super.paintComponent(g);
            }

            private static final class ExitIcon implements Icon {
                @Override
                public int getIconWidth() { return 14; }
                @Override
                public int getIconHeight() { return 14; }

                @Override
                public void paintIcon(Component c, Graphics g, int x, int y) {
                    Graphics2D g2 = (Graphics2D) g.create();
                    g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                    g2.setColor(c.getForeground());
                    g2.setStroke(new BasicStroke(1.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                    g2.drawLine(x + 6, y + 2, x + 2, y + 2);
                    g2.drawLine(x + 2, y + 2, x + 2, y + 12);
                    g2.drawLine(x + 2, y + 12, x + 6, y + 12);
                    g2.drawLine(x + 6, y + 7, x + 12, y + 7);
                    g2.drawLine(x + 10, y + 4, x + 13, y + 7);
                    g2.drawLine(x + 10, y + 10, x + 13, y + 7);
                    g2.dispose();
                }
            }
        }
    }

    static final class HeaderBarPanel extends JPanel {
        HeaderBarPanel(
                HeaderIconBadge iconBadge,
                JLabel titleLabel,
                JLabel subtitleLabel,
                JButton quickSearchBtn,
                JButton themeToggleBtn,
                HeaderStatusPill statusPill,
                HeaderRolePill rolePill) {
            setLayout(new BorderLayout(14, 0));
            setOpaque(false);
            setBorder(BorderFactory.createEmptyBorder(12, 20, 12, 20));

            JPanel leftWrap = new JPanel(new GridBagLayout());
            leftWrap.setOpaque(false);
            GridBagConstraints lg = new GridBagConstraints();
            lg.gridx = 0;
            lg.gridy = 0;
            lg.anchor = GridBagConstraints.CENTER;
            lg.insets = new Insets(0, 0, 0, 12);
            leftWrap.add(iconBadge, lg);

            JPanel titleStack = new JPanel(new GridLayout(2, 1, 0, 2));
            titleStack.setOpaque(false);
            titleStack.add(titleLabel);
            titleStack.add(subtitleLabel);
            lg.gridx = 1;
            lg.weightx = 1.0;
            lg.fill = GridBagConstraints.HORIZONTAL;
            lg.insets = new Insets(0, 0, 0, 0);
            leftWrap.add(titleStack, lg);

            JPanel rightWrap = new JPanel(new GridBagLayout());
            rightWrap.setOpaque(false);
            GridBagConstraints rg = new GridBagConstraints();
            rg.gridy = 0;
            rg.anchor = GridBagConstraints.CENTER;
            rg.gridx = 0;
            rg.insets = new Insets(0, 0, 0, 8);
            rightWrap.add(quickSearchBtn, rg);
            rg.gridx = 1;
            rg.insets = new Insets(0, 0, 0, 10);
            rightWrap.add(themeToggleBtn, rg);
            rg.gridx = 2;
            rg.insets = new Insets(0, 0, 0, 10);
            rightWrap.add(statusPill, rg);
            rg.gridx = 3;
            rg.insets = new Insets(0, 0, 0, 0);
            rightWrap.add(rolePill, rg);

            add(leftWrap, BorderLayout.CENTER);
            add(rightWrap, BorderLayout.EAST);
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            int w = getWidth();
            int h = getHeight();
            Color top = UiTheme.isDarkMode() ? UiTheme.CARD_BG : Color.WHITE;
            Color bottom = UiTheme.isDarkMode() ? UiTheme.APP_BG : new Color(248, 250, 252);
            g2.setPaint(new GradientPaint(0, 0, top, 0, h, bottom));
            g2.fillRect(0, 0, w, h);
            g2.setColor(UiTheme.CARD_BORDER);
            g2.drawLine(0, h - 1, w, h - 1);
            g2.dispose();
        }
    }

    static final class HeaderIconBadge extends JPanel {
        private String navKey;

        HeaderIconBadge(String navKey) {
            this.navKey = navKey;
            setOpaque(false);
            setPreferredSize(new Dimension(40, 40));
            setMinimumSize(new Dimension(40, 40));
        }

        void setNavKey(String navKey) {
            this.navKey = navKey;
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int w = getWidth();
            int h = getHeight();
            boolean dark = UiTheme.isDarkMode();
            if (dark) {
                g2.setPaint(new GradientPaint(0, 0, new Color(30, 58, 138), w, h, new Color(30, 41, 59)));
            } else {
                g2.setPaint(new GradientPaint(0, 0, new Color(239, 246, 255), w, h, new Color(219, 234, 254)));
            }
            g2.fillRoundRect(0, 0, w - 1, h - 1, 12, 12);
            g2.setColor(dark ? new Color(59, 130, 246) : new Color(191, 219, 254));
            g2.drawRoundRect(0, 0, w - 1, h - 1, 12, 12);
            new SidebarIcon(navKey, dark ? new Color(147, 197, 253) : UiTheme.PRIMARY).paintIcon(
                    this, g2, (w - 16) / 2, (h - 16) / 2);
            g2.dispose();
        }
    }

    static final class HeaderStatusPill extends JPanel {
        private boolean connected = false;
        private String statusText = "Thẻ ảo nội bộ";
        private boolean hovering = false;
        private float hoverProgress = 0f;
        private final Timer hoverTimer;

        HeaderStatusPill() {
            setOpaque(false);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            updatePreferredSize();

            hoverTimer = new Timer(16, e -> {
                float target = hovering ? 1f : 0f;
                float diff = target - hoverProgress;
                if (Math.abs(diff) <= 0.05f) {
                    hoverProgress = target;
                    ((Timer) e.getSource()).stop();
                } else {
                    hoverProgress += diff * 0.25f;
                }
                repaint();
            });
            hoverTimer.setRepeats(true);

            addMouseListener(new MouseAdapter() {
                @Override
                public void mouseEntered(MouseEvent e) {
                    hovering = true;
                    if (!hoverTimer.isRunning()) hoverTimer.start();
                }

                @Override
                public void mouseExited(MouseEvent e) {
                    hovering = false;
                    if (!hoverTimer.isRunning()) hoverTimer.start();
                }
            });
        }

        void setConnected(boolean connected, String text) {
            this.connected = connected;
            this.statusText = text;
            updatePreferredSize();
            revalidate();
            repaint();
        }

        String getStatusText() {
            return statusText;
        }

        private void updatePreferredSize() {
            Font f = UiTheme.resolveCrispFont(12).deriveFont(Font.BOLD);
            FontMetrics fm = getFontMetrics(f);
            int w = 14 + 14 + fm.stringWidth(statusText) + 18 + 12;
            setPreferredSize(new Dimension(Math.max(138, w), 34));
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            int w = getWidth();
            int h = getHeight();
            int arc = h - 1;

            boolean dark = UiTheme.isDarkMode();
            Color baseBg = connected
                    ? UiTheme.COLOR_ALLOW_BG
                    : (dark ? UiTheme.ZEBRA_ROW : new Color(248, 250, 252));
            Color hoverBg = connected
                    ? (dark ? new Color(22, 101, 52) : new Color(209, 250, 229))
                    : (dark ? new Color(51, 65, 85) : new Color(239, 246, 255));
            Color bg = blend(baseBg, hoverBg, hoverProgress);

            Color baseBorder = connected
                    ? (dark ? UiTheme.SUCCESS : new Color(110, 231, 183))
                    : UiTheme.CARD_BORDER;
            Color hoverBorder = connected
                    ? new Color(16, 185, 129)
                    : (dark ? new Color(96, 165, 250) : new Color(147, 197, 253));
            Color border = blend(baseBorder, hoverBorder, hoverProgress);

            g2.setColor(bg);
            g2.fillRoundRect(0, 0, w - 1, h - 1, arc, arc);
            g2.setColor(border);
            g2.drawRoundRect(0, 0, w - 1, h - 1, arc, arc);

            // Live status dot with soft halo
            int dotCx = 16;
            int dotCy = h / 2;
            Color dotHalo = connected ? new Color(34, 197, 94, 65) : new Color(148, 163, 184, 55);
            Color dotCore = connected ? new Color(22, 163, 74) : UiTheme.TEXT_SECONDARY;
            g2.setColor(dotHalo);
            g2.fillOval(dotCx - 6, dotCy - 6, 12, 12);
            g2.setColor(dotCore);
            g2.fillOval(dotCx - 3, dotCy - 3, 6, 6);

            Font f = (getFont() != null ? getFont() : UiTheme.resolveCrispFont(12)).deriveFont(Font.BOLD, 12f);
            g2.setFont(f);
            FontMetrics fm = g2.getFontMetrics();
            Color labelCol = connected ? UiTheme.COLOR_ALLOW_FG : UiTheme.TEXT_PRIMARY;
            g2.setColor(labelCol);
            int ty = (h + fm.getAscent() - fm.getDescent()) / 2;
            g2.drawString(statusText, 28, ty);

            // Subtle chevron on right
            int cx = w - 14;
            g2.setStroke(new BasicStroke(1.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g2.setColor(new Color(labelCol.getRed(), labelCol.getGreen(), labelCol.getBlue(), 180));
            g2.drawLine(cx - 2, dotCy - 3, cx + 1, dotCy);
            g2.drawLine(cx + 1, dotCy, cx - 2, dotCy + 3);
            g2.dispose();
        }
    }

    static final class HeaderRolePill extends JPanel {
        private boolean admin = true;
        private String label = "ADMIN";
        private String initials = "AD";

        HeaderRolePill() {
            setOpaque(false);
            updatePreferredSize();
        }

        void setSessionUser(String username, boolean admin) {
            this.admin = admin;
            String user = (username == null || username.isBlank()) ? "Guest" : username.trim();
            this.label = (admin ? "ADMIN · " : "USER · ") + user;
            String clean = user.replaceAll("[^A-Za-z0-9]", "");
            if (clean.length() >= 2) {
                this.initials = clean.substring(0, 2).toUpperCase(Locale.ROOT);
            } else if (!clean.isEmpty()) {
                this.initials = clean.toUpperCase(Locale.ROOT);
            } else {
                this.initials = admin ? "AD" : "NV";
            }
            updatePreferredSize();
            revalidate();
            repaint();
        }

        private void updatePreferredSize() {
            Font f = UiTheme.resolveCrispFont(12).deriveFont(Font.BOLD);
            FontMetrics fm = getFontMetrics(f);
            int w = 6 + 24 + 8 + fm.stringWidth(label) + 14;
            setPreferredSize(new Dimension(Math.max(120, w), 34));
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            int w = getWidth();
            int h = getHeight();
            int arc = h - 1;

            if (admin) {
                if (UiTheme.isDarkMode()) {
                    g2.setPaint(new GradientPaint(0, 0, new Color(30, 58, 138), w, h, new Color(30, 64, 175)));
                } else {
                    g2.setPaint(new GradientPaint(0, 0, new Color(239, 246, 255), w, h, new Color(219, 234, 254)));
                }
            } else {
                g2.setColor(UiTheme.ZEBRA_ROW);
            }
            g2.fillRoundRect(0, 0, w - 1, h - 1, arc, arc);
            g2.setColor(admin ? new Color(147, 197, 253) : UiTheme.CARD_BORDER);
            g2.drawRoundRect(0, 0, w - 1, h - 1, arc, arc);

            // Mini circular avatar
            int av = 24;
            int avX = 5;
            int avY = (h - av) / 2;
            Color c1 = admin ? new Color(37, 99, 235) : new Color(71, 85, 105);
            Color c2 = admin ? new Color(99, 102, 241) : new Color(100, 116, 139);
            g2.setPaint(new GradientPaint(avX, avY, c1, avX + av, avY + av, c2));
            g2.fillOval(avX, avY, av, av);

            Font af = (getFont() != null ? getFont() : UiTheme.resolveCrispFont(10)).deriveFont(Font.BOLD, 10f);
            g2.setFont(af);
            FontMetrics afm = g2.getFontMetrics();
            g2.setColor(Color.WHITE);
            g2.drawString(initials, avX + (av - afm.stringWidth(initials)) / 2,
                    avY + (av + afm.getAscent() - afm.getDescent()) / 2);

            Font lf = (getFont() != null ? getFont() : UiTheme.resolveCrispFont(12)).deriveFont(Font.BOLD, 12f);
            g2.setFont(lf);
            FontMetrics lfm = g2.getFontMetrics();
            g2.setColor(admin ? (UiTheme.isDarkMode() ? new Color(219, 234, 254) : new Color(30, 64, 175)) : UiTheme.TEXT_PRIMARY);
            g2.drawString(label, avX + av + 8, (h + lfm.getAscent() - lfm.getDescent()) / 2);
            g2.dispose();
        }
    }

    private static Color blend(Color a, Color b, float t) {
        float k = Math.max(0f, Math.min(1f, t));
        return new Color(
                Math.round(a.getRed() + (b.getRed() - a.getRed()) * k),
                Math.round(a.getGreen() + (b.getGreen() - a.getGreen()) * k),
                Math.round(a.getBlue() + (b.getBlue() - a.getBlue()) * k));
    }

    private static final class SidebarIcon implements Icon {
        private final String key;
        private final Color color;

        SidebarIcon(String key, Color color) {
            this.key = key;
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
            g2.setStroke(new BasicStroke(1.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));

            switch (key) {
                case NAV_DASHBOARD:
                    g2.drawRoundRect(x + 1, y + 1, 6, 6, 2, 2);
                    g2.drawRoundRect(x + 9, y + 1, 6, 6, 2, 2);
                    g2.drawRoundRect(x + 1, y + 9, 6, 6, 2, 2);
                    g2.drawRoundRect(x + 9, y + 9, 6, 6, 2, 2);
                    break;
                case NAV_ATTENDANCE:
                    g2.drawOval(x + 1, y + 1, 14, 14);
                    g2.drawLine(x + 8, y + 4, x + 8, y + 8);
                    g2.drawLine(x + 8, y + 8, x + 11, y + 10);
                    break;
                case NAV_ACCESS:
                    g2.drawRoundRect(x + 3, y + 7, 10, 8, 2, 2);
                    g2.drawArc(x + 5, y + 2, 6, 9, 0, 180);
                    break;
                case NAV_PEOPLE_CARDS:
                    g2.drawRoundRect(x + 1, y + 3, 14, 10, 2, 2);
                    g2.drawOval(x + 4, y + 6, 3, 3);
                    g2.drawLine(x + 9, y + 7, x + 13, y + 7);
                    g2.drawLine(x + 9, y + 10, x + 12, y + 10);
                    break;
                case NAV_SECURITY_DEVICE:
                    g2.drawPolygon(
                            new int[] { x + 8, x + 14, x + 14, x + 8, x + 2, x + 2 },
                            new int[] { y + 1, y + 4, y + 9, y + 15, y + 9, y + 4 },
                            6);
                    g2.drawLine(x + 6, y + 8, x + 8, y + 10);
                    g2.drawLine(x + 8, y + 10, x + 11, y + 6);
                    break;
                default:
                    g2.drawOval(x + 5, y + 2, 6, 6);
                    g2.drawArc(x + 2, y + 9, 12, 8, 0, 180);
                    break;
            }
            g2.dispose();
        }
    }

    private static void updatePageHeader(String key, boolean admin, JLabel title, JLabel subtitle) {
        switch (key) {
            case NAV_DASHBOARD:
                title.setText(admin ? "Tổng quan hệ thống" : "Trang chủ Nhân viên");
                subtitle.setText(admin
                        ? "Bức tranh tổng thể về nhân sự, thẻ thông minh, chấm công và an ninh ra vào"
                        : "Theo dõi trạng thái thẻ cá nhân, lượt chấm công và hoạt động ra vào của bạn");
                break;
            case NAV_ATTENDANCE:
                title.setText(admin ? "Chấm công & Báo cáo" : "Chấm công của tôi");
                subtitle.setText(admin
                        ? "Ghi nhận vào/ra ca, tính giờ làm việc, tra cứu lịch sử và thống kê"
                        : "Chấm công vào/ra ca bằng thẻ cá nhân, xem giờ làm và lịch sử cá nhân");
                break;
            case NAV_ACCESS:
                title.setText(admin ? "Kiểm soát ra vào khu vực" : "Ra vào khu vực");
                subtitle.setText(admin
                        ? "Mô phỏng quẹt thẻ qua cửa và quản lý quy tắc / quyền tạm thời"
                        : "Kiểm tra quyền ra vào khu vực bằng thẻ cá nhân và xem nhật ký quẹt cửa");
                break;
            case NAV_PEOPLE_CARDS:
                title.setText(admin ? "Nhân sự & Thẻ thông minh" : "Thẻ & Bảo mật của tôi");
                subtitle.setText(admin
                        ? "Quản lý hồ sơ nhân viên, cấp phát thẻ, trạng thái và mã PIN"
                        : "Xem thẻ 3D cá nhân, xác thực/đổi PIN và kiểm tra toàn vẹn AES-128 / RSA");
                break;
            case NAV_SECURITY_DEVICE:
                title.setText("Bảo mật & Thiết bị JCSL");
                subtitle.setText("Xác thực AES-128 / RSA-1024 trực tiếp trên Chip, Live APDU Monitor và kết nối JCSL");
                break;
            case NAV_ACCOUNT:
                title.setText(admin ? "Tài khoản & Phiên đăng nhập" : "Tài khoản & Hồ sơ cá nhân");
                subtitle.setText(admin
                        ? "Thông tin cá nhân, đổi mật khẩu và quản lý tài khoản hệ thống"
                        : "Xem hồ sơ nhân viên, ảnh thẻ cá nhân, đổi mật khẩu và đăng xuất");
                break;
            default:
                break;
        }
    }

    private JPanel buildDeviceSystemPanel(
            JTextField hostField,
            JTextField portField,
            JPasswordField pinField,
            JButton deployBtn,
            JButton connectBtn,
            JButton verifyPinBtn,
            JButton readChipBtn,
            JButton disconnectBtn,
            JCheckBox securityCheck,
            JButton resetSeedBtn,
            JLabel modeBadge,
            javax.swing.JTextArea apduTraceArea,
            JLabel chipStatusSummaryLabel,
            ChipEepromMapPanel chipEepromMapPanel,
            ApduMonitorPanel apduMonitorPanel,
            String dbFilePath) {
        JPanel wrapper = new JPanel(new BorderLayout(14, 14));
        wrapper.setBackground(UiTheme.APP_BG);
        wrapper.setBorder(BorderFactory.createEmptyBorder(14, 14, 14, 14));

        JPanel stack = new JPanel();
        stack.setLayout(new BoxLayout(stack, BoxLayout.Y_AXIS));
        stack.setOpaque(false);

        JPanel jcslCard = UiTheme.createCardPanel(new BorderLayout(0, 12));
        jcslCard.add(UiTheme.createSectionHeader(
                "Kết nối trực tiếp Java Card Simulator (jcsl)",
                "Cài đặt gói applet, kết nối socket tới simulator và kiểm tra lệnh APDU trên chip"), BorderLayout.NORTH);

        JPanel jcslForm = new JPanel(new GridBagLayout());
        jcslForm.setOpaque(false);
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(6, 6, 6, 10);
        gbc.anchor = GridBagConstraints.WEST;

        UiTheme.styleField(hostField, 130);
        UiTheme.styleField(portField, 80);
        UiTheme.styleField(pinField, 100);

        gbc.gridx = 0; gbc.gridy = 0;
        jcslForm.add(new JLabel("Host:"), gbc);
        gbc.gridx = 1;
        jcslForm.add(hostField, gbc);
        gbc.gridx = 2;
        jcslForm.add(new JLabel("Port:"), gbc);
        gbc.gridx = 3;
        jcslForm.add(portField, gbc);
        gbc.gridx = 4;
        jcslForm.add(new JLabel("PIN thẻ:"), gbc);
        gbc.gridx = 5;
        jcslForm.add(pinField, gbc);
        gbc.gridx = 6; gbc.weightx = 1.0;
        jcslForm.add(modeBadge, gbc);

        JPanel jcslActions = new JPanel(UiTheme.createWrapLayout(FlowLayout.LEFT, 8, 6));
        jcslActions.setOpaque(false);
        jcslActions.add(deployBtn);
        jcslActions.add(connectBtn);
        jcslActions.add(verifyPinBtn);
        jcslActions.add(readChipBtn);
        jcslActions.add(disconnectBtn);

        gbc.gridx = 0; gbc.gridy = 1; gbc.gridwidth = 7; gbc.weightx = 1.0; gbc.fill = GridBagConstraints.HORIZONTAL;
        jcslForm.add(jcslActions, gbc);

        gbc.gridy = 2;
        jcslForm.add(createApduTerminalBox(apduTraceArea), gbc);

        gbc.gridy = 3;
        jcslForm.add(chipStatusSummaryLabel, gbc);

        gbc.gridy = 4;
        jcslForm.add(chipEepromMapPanel, gbc);

        jcslCard.add(jcslForm, BorderLayout.CENTER);

        JPanel sysCard = UiTheme.createCardPanel(new BorderLayout(0, 10));
        sysCard.add(UiTheme.createSectionHeader(
                "Cấu hình bảo mật & Dữ liệu hệ thống",
                "Tùy chọn kiểm tra bảo mật trên chip và quản lý cơ sở dữ liệu SQLite cục bộ"), BorderLayout.NORTH);

        JPanel sysBody = new JPanel(new FlowLayout(FlowLayout.LEFT, 16, 4));
        sysBody.setOpaque(false);
        sysBody.add(securityCheck);

        JLabel dbInfo = new JLabel("SQLite: " + dbFilePath);
        dbInfo.setForeground(UiTheme.TEXT_SECONDARY);
        sysBody.add(dbInfo);
        sysBody.add(resetSeedBtn);

        sysCard.add(sysBody, BorderLayout.CENTER);

        stack.add(jcslCard);
        stack.add(Box.createVerticalStrut(12));
        stack.add(sysCard);

        stack.add(Box.createVerticalStrut(12));
        stack.add(apduMonitorPanel);
        wrapper.add(UiTheme.wrapScrollablePage(stack), BorderLayout.CENTER);
        return wrapper;
    }

    private static JPanel createApduTerminalBox(javax.swing.JTextArea traceArea) {
        JPanel term = new JPanel(new BorderLayout(0, 6)) {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                int w = getWidth();
                int h = getHeight();
                g2.setColor(new Color(15, 23, 42));
                g2.fillRoundRect(0, 0, w - 1, h - 1, 12, 12);
                g2.setColor(new Color(30, 41, 59));
                g2.drawRoundRect(0, 0, w - 1, h - 1, 12, 12);
                g2.dispose();
            }
        };
        term.setOpaque(false);
        term.putClientProperty("uiKeepDarkSurface", Boolean.TRUE);
        term.setBorder(BorderFactory.createEmptyBorder(9, 14, 10, 14));

        JPanel head = new JPanel(new BorderLayout(8, 0));
        head.setOpaque(false);
        JPanel dots = new JPanel(new FlowLayout(FlowLayout.LEFT, 5, 2)) {
            @Override
            public Dimension getPreferredSize() {
                return new Dimension(46, 14);
            }

            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(new Color(239, 68, 68));
                g2.fillOval(0, 3, 8, 8);
                g2.setColor(new Color(245, 158, 11));
                g2.fillOval(13, 3, 8, 8);
                g2.setColor(new Color(34, 197, 94));
                g2.fillOval(26, 3, 8, 8);
                g2.dispose();
            }
        };
        dots.setOpaque(false);

        JLabel title = new JLabel("APDU TERMINAL TRACE (Lịch sử lệnh giao tiếp chip / thẻ ảo)");
        title.setFont(title.getFont().deriveFont(Font.BOLD, 10.5f));
        title.setForeground(new Color(148, 163, 184));

        JButton clearBtn = new JButton("Xóa log");
        clearBtn.setFont(clearBtn.getFont().deriveFont(Font.BOLD, 10.5f));
        clearBtn.setFocusPainted(false);
        clearBtn.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        clearBtn.putClientProperty("FlatLaf.style",
                "background: #1E293B; foreground: #CBD5E1; borderColor: #334155; hoverBackground: #334155; margin: 2,8,2,8");
        clearBtn.addActionListener(e -> traceArea.setText(""));

        head.add(dots, BorderLayout.WEST);
        head.add(title, BorderLayout.CENTER);
        head.add(clearBtn, BorderLayout.EAST);

        javax.swing.JScrollPane sp = new javax.swing.JScrollPane(traceArea);
        sp.setBorder(BorderFactory.createEmptyBorder());
        sp.getViewport().setBackground(new Color(15, 23, 42));
        sp.setPreferredSize(new Dimension(600, 220));
        sp.getVerticalScrollBar().setUnitIncrement(16);

        term.add(head, BorderLayout.NORTH);
        term.add(sp, BorderLayout.CENTER);
        return term;
    }

    private static final class SidebarBrandLogo extends JPanel {
        SidebarBrandLogo() {
            setOpaque(false);
            setPreferredSize(new Dimension(38, 38));
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setPaint(new GradientPaint(0, 0, new Color(37, 99, 235), 38, 38, new Color(56, 189, 248)));
            g2.fillRoundRect(1, 1, 35, 35, 10, 10);
            g2.setColor(new Color(186, 230, 253, 140));
            g2.drawRoundRect(1, 1, 35, 35, 10, 10);

            // Mini EMV chip
            g2.setColor(new Color(250, 204, 21));
            g2.fillRoundRect(6, 13, 12, 9, 3, 3);

            // Contactless NFC arcs
            g2.setColor(Color.WHITE);
            g2.setStroke(new BasicStroke(1.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g2.draw(new Arc2D.Double(20, 13, 8, 10, -45, 90, Arc2D.OPEN));
            g2.draw(new Arc2D.Double(22, 11, 11, 14, -45, 90, Arc2D.OPEN));
            g2.dispose();
        }
    }

    private static final class FadeCardHost extends JPanel {
        private final CardLayout cardLayout = new CardLayout();
        private String currentKey;
        private float fadeAlpha = 0f;
        private long fadeStartMs = 0L;
        private final Timer fadeTimer;

        FadeCardHost() {
            setLayout(cardLayout);
            fadeTimer = new Timer(16, e -> {
                if (!isShowing()) {
                    fadeAlpha = 0f;
                    ((Timer) e.getSource()).stop();
                    return;
                }
                double elapsed = System.currentTimeMillis() - fadeStartMs;
                double t = Math.min(1.0, elapsed / 140.0);
                fadeAlpha = (float) (0.52 * (1.0 - t));
                if (t >= 1.0) {
                    fadeAlpha = 0f;
                    ((Timer) e.getSource()).stop();
                }
                repaint();
            });
            fadeTimer.setRepeats(true);

            addHierarchyListener(e -> {
                if ((e.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) != 0 && !isShowing()) {
                    fadeAlpha = 0f;
                    fadeTimer.stop();
                }
            });
        }

        void showCard(String key) {
            boolean changed = currentKey == null || !currentKey.equals(key);
            currentKey = key;
            cardLayout.show(this, key);
            if (changed && isShowing()) {
                fadeStartMs = System.currentTimeMillis();
                fadeAlpha = 0.52f;
                if (!fadeTimer.isRunning()) {
                    fadeTimer.start();
                }
            }
            revalidate();
            repaint();
        }

        @Override
        public void paint(Graphics g) {
            super.paint(g);
            if (fadeAlpha > 0.01f) {
                Graphics2D g2 = (Graphics2D) g.create();
                Composite prev = g2.getComposite();
                g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, fadeAlpha));
                g2.setColor(UiTheme.APP_BG);
                g2.fillRect(0, 0, getWidth(), getHeight());
                g2.setComposite(prev);
                g2.dispose();
            }
        }
    }

    private static final class DeviceModePill extends JLabel {
        private boolean connected = false;

        DeviceModePill(String text) {
            super(text);
            setOpaque(false);
            setBorder(BorderFactory.createEmptyBorder(5, 12, 5, 12));
        }

        void setState(boolean connected, String text) {
            this.connected = connected;
            setText(text);
            setForeground(connected ? UiTheme.COLOR_ALLOW_FG : UiTheme.COLOR_NEUTRAL_FG);
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int w = getWidth();
            int h = getHeight();
            int arc = h - 1;
            g2.setColor(connected ? UiTheme.COLOR_ALLOW_BG : UiTheme.COLOR_NEUTRAL_BG);
            g2.fillRoundRect(0, 0, w - 1, h - 1, arc, arc);
            g2.setColor(connected ? new Color(134, 239, 172) : UiTheme.CARD_BORDER);
            g2.drawRoundRect(0, 0, w - 1, h - 1, arc, arc);
            g2.dispose();
            super.paintComponent(g);
        }
    }

    private static final class FooterTagPill extends JPanel {
        private final String tag;

        FooterTagPill(String tag) {
            this.tag = tag;
            setOpaque(false);
            Font f = UiTheme.resolveCrispFont(10).deriveFont(Font.BOLD);
            FontMetrics fm = getFontMetrics(f);
            setPreferredSize(new Dimension(fm.stringWidth(tag) + 14, 20));
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            int w = getWidth();
            int h = getHeight();
            g2.setColor(new Color(15, 23, 42));
            g2.fillRoundRect(0, 0, w - 1, h - 1, 10, 10);
            g2.setFont((getFont() != null ? getFont() : UiTheme.resolveCrispFont(10)).deriveFont(Font.BOLD, 10f));
            g2.setColor(new Color(56, 189, 248));
            FontMetrics fm = g2.getFontMetrics();
            g2.drawString(tag, 7, (h + fm.getAscent() - fm.getDescent()) / 2);
            g2.dispose();
        }
    }

    private static final class FooterDbPill extends JPanel {
        private final String label;

        FooterDbPill(String label) {
            this.label = label;
            setOpaque(false);
            Font f = UiTheme.resolveCrispFont(11).deriveFont(Font.BOLD);
            FontMetrics fm = getFontMetrics(f);
            setPreferredSize(new Dimension(22 + fm.stringWidth(label) + 12, 22));
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            int w = getWidth();
            int h = getHeight();
            g2.setColor(UiTheme.ZEBRA_ROW);
            g2.fillRoundRect(0, 0, w - 1, h - 1, h - 1, h - 1);
            g2.setColor(UiTheme.CARD_BORDER);
            g2.drawRoundRect(0, 0, w - 1, h - 1, h - 1, h - 1);

            g2.setColor(UiTheme.SUCCESS);
            g2.fillOval(8, (h - 7) / 2, 7, 7);

            g2.setFont((getFont() != null ? getFont() : UiTheme.resolveCrispFont(11)).deriveFont(Font.BOLD, 11f));
            g2.setColor(UiTheme.TEXT_SECONDARY);
            FontMetrics fm = g2.getFontMetrics();
            g2.drawString(label, 20, (h + fm.getAscent() - fm.getDescent()) / 2);
            g2.dispose();
        }
    }

    private static final class TabItem {
        final String title;
        final Component component;
        final boolean visible;

        TabItem(String title, Component component, boolean visible) {
            this.title = title;
            this.component = component;
            this.visible = visible;
        }
    }

    private static final class DeployOutcome {
        final boolean deployed;
        final int count;
        final String errorMessage;

        DeployOutcome(boolean deployed, int count, String errorMessage) {
            this.deployed = deployed;
            this.count = count;
            this.errorMessage = errorMessage;
        }
    }

    private static final class ConnectOutcome {
        final boolean connected;
        final CardGateway.CardGatewayResult pinResult;
        final String errorMessage;

        ConnectOutcome(boolean connected, CardGateway.CardGatewayResult pinResult, String errorMessage) {
            this.connected = connected;
            this.pinResult = pinResult;
            this.errorMessage = errorMessage;
        }
    }
}
