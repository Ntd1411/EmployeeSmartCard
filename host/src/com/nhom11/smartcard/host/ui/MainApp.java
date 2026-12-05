package com.nhom11.smartcard.host.ui;

import com.nhom11.smartcard.host.db.SqliteAccessLogRepository;
import com.nhom11.smartcard.host.db.SqliteAccessPolicyProvider;
import com.nhom11.smartcard.host.db.SqliteAttendanceRepository;
import com.nhom11.smartcard.host.db.SqliteCardSecurityRepository;
import com.nhom11.smartcard.host.db.SqliteDatabase;
import com.nhom11.smartcard.host.db.SqliteEmployeeProvider;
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
import com.nhom11.smartcard.host.service.AttendanceReportService;
import com.nhom11.smartcard.host.service.CardCryptoService;
import com.nhom11.smartcard.host.service.CardIssuanceService;
import com.nhom11.smartcard.host.service.CardLifecycleService;
import com.nhom11.smartcard.host.service.CardPhotoService;
import com.nhom11.smartcard.host.service.CardPinService;
import com.nhom11.smartcard.host.service.AccountService;
import com.nhom11.smartcard.host.service.AttendanceService;
import com.nhom11.smartcard.host.service.AttendanceStatisticsService;
import com.nhom11.smartcard.host.service.EmployeeManagementService;
import com.nhom11.smartcard.host.service.ShiftPairingService;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GraphicsEnvironment;
import java.awt.GridLayout;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.Locale;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JTabbedPane;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.UIManager;

/**
 * Entry point for the standalone host application covering US10-US13 with live jcsl integration.
 */
public class MainApp {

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

        JCheckBox securityCheck = new JCheckBox("Bật kiểm tra PIN & AES/RSA mô phỏng", true);
        JLabel modeBadge = new JLabel("Chế độ: Thẻ ảo nội bộ");
        modeBadge.setFont(modeBadge.getFont().deriveFont(Font.BOLD));
        modeBadge.setForeground(new Color(45, 55, 72));

        JLabel apduTraceLabel = new JLabel("APDU trace: Chưa kết nối tới Simulator jcsl.");
        apduTraceLabel.setBorder(BorderFactory.createEmptyBorder(2, 10, 4, 10));

        Runnable updateSimulatorTrace = () -> {
            if (apduGateway.isConnected()) {
                apduTraceLabel.setText("APDU trace: " + apduGateway.getLastApduSummary());
            } else {
                apduTraceLabel.setText("APDU trace: Đang chạy chế độ Thẻ ảo nội bộ.");
            }
        };

        JFrame frame = new JFrame("Nhóm 11 — Đăng nhập Hệ thống Thẻ Nhân viên");
        frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        frame.setSize(1120, 720);
        frame.setLocationRelativeTo(null);
        CardLayout rootLayout = new CardLayout();
        JPanel rootContainer = new JPanel(rootLayout);
        frame.setContentPane(rootContainer);
        frame.addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                apduGateway.disconnect();
            }
        });

        AttendancePanel attendancePanel = new AttendancePanel(
                employeeProvider, cardProvider, attendanceService,
                securityCheck::isSelected, updateSimulatorTrace);
        ShiftCalculationPanel shiftPanel = new ShiftCalculationPanel(
                employeeProvider, shiftPairingService);
        AttendanceReportPanel reportPanel = new AttendanceReportPanel(
                employeeProvider, attendanceReportService);
        StatisticsPanel statsPanel = new StatisticsPanel(
                employeeProvider, statisticsService);
        final Runnable[] refreshAllTabsRef = new Runnable[1];
        final EmployeeManagementPanel[] employeePanelRef = new EmployeeManagementPanel[1];
        final CardManagementPanel[] cardPanelRef = new CardManagementPanel[1];
        final SecuritySimulationPanel[] securityPanelRef = new SecuritySimulationPanel[1];
        final AccountPanel[] accountPanelRef = new AccountPanel[1];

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
                },
                apduGateway,
                updateSimulatorTrace,
                lifecycle,
                accountService::requireAdmin);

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

        final AccessPolicyPanel[] policyPanels = new AccessPolicyPanel[2];
        Runnable afterPolicyChange = () -> {
            accessPanel.refreshData();
            if (policyPanels[0] != null) policyPanels[0].refreshData();
            if (policyPanels[1] != null) policyPanels[1].refreshData();
        };
        AccessPolicyPanel rulesPolicyPanel = new AccessPolicyPanel(
                policyProvider, employeeProvider, afterPolicyChange, AccessPolicyPanel.Mode.RULES_ONLY);
        AccessPolicyPanel grantsPolicyPanel = new AccessPolicyPanel(
                policyProvider, employeeProvider, afterPolicyChange, AccessPolicyPanel.Mode.GRANTS_ONLY);
        policyPanels[0] = rulesPolicyPanel;
        policyPanels[1] = grantsPolicyPanel;

        Runnable refreshAllTabs = () -> {
            attendancePanel.refreshData();
            shiftPanel.refreshData();
            reportPanel.refreshData();
            statsPanel.refreshData();
            accessPanel.refreshData();
            employeePanelRef[0].refreshData();
            cardPanelRef[0].refreshData();
            securityPanelRef[0].refreshData();
            rulesPolicyPanel.refreshData();
            grantsPolicyPanel.refreshData();
        };
        refreshAllTabsRef[0] = refreshAllTabs;

        JPanel row1 = new JPanel(new FlowLayout(FlowLayout.LEFT, 12, 4));
        JLabel roleBadge = new JLabel("Chưa đăng nhập");
        roleBadge.setFont(roleBadge.getFont().deriveFont(Font.BOLD));
        roleBadge.setOpaque(true);
        roleBadge.setBorder(BorderFactory.createEmptyBorder(3, 8, 3, 8));

        JButton resetSeedBtn = new JButton("Nạp lại dữ liệu mẫu");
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
        row1.add(roleBadge);
        row1.add(resetSeedBtn);
        row1.add(securityCheck);
        row1.add(modeBadge);
        row1.add(new JLabel("CSDL SQLite: " + db.getDbFile()));

        JTextField hostField = new JTextField("127.0.0.1", 10);
        JTextField portField = new JTextField("9025", 5);
        JPasswordField pinField = new JPasswordField("1234", 7);

        JButton deployBtn = new JButton("Cài các thẻ lên jcsl");
        JButton connectBtn = new JButton("Kết nối jcsl");
        JButton verifyPinBtn = new JButton("Verify PIN");
        JButton readChipBtn = new JButton("Đọc trạng thái jcsl");
        JButton disconnectBtn = new JButton("Ngắt kết nối");
        verifyPinBtn.setEnabled(false);
        readChipBtn.setEnabled(false);
        disconnectBtn.setEnabled(false);

        JTabbedPane tabs = new JTabbedPane(JTabbedPane.TOP, JTabbedPane.SCROLL_TAB_LAYOUT);

        java.util.function.Supplier<String> resolveFocusedCardId = () -> {
            java.awt.Component selectedComp = tabs.getSelectedComponent();
            String selected = null;
            if (selectedComp == attendancePanel) {
                selected = attendancePanel.getSelectedCardId();
            } else if (selectedComp == accessPanel) {
                selected = accessPanel.getSelectedCardId();
            } else if (selectedComp == cardPanelRef[0]) {
                selected = cardPanelRef[0].getSelectedCardId();
            }
            return selected != null ? selected : "CARD-001";
        };

        deployBtn.addActionListener(e -> {
            if (!accountService.isAdmin()) { JOptionPane.showMessageDialog(frame, "Cần đăng nhập quản trị."); return; }
            String host = hostField.getText().trim();
            int port;
            try {
                port = Integer.parseInt(portField.getText().trim());
            } catch (NumberFormatException ex) {
                JOptionPane.showMessageDialog(frame, "Cổng port không hợp lệ.", "Lỗi cài 5 thẻ jcsl",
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
                        modeBadge.setText("Chế độ: Simulator jcsl — Nhiều thẻ (" + host + ":" + port + ")");
                        modeBadge.setForeground(UiTheme.COLOR_ALLOW_FG);
                        updateSimulatorTrace.run();
                        StringBuilder deployedDetails = new StringBuilder();
                        deployedDetails.append("Đã nạp và cài đặt thành công ").append(outcome.count)
                                .append(" thẻ độc lập trên jcsl:\n");
                        for (VirtualCard vc : cardProvider.findAll()) {
                            deployedDetails.append("- ").append(vc.getCardId())
                                    .append(" -> AID ").append(ApduSimulatorCardGateway.formatAidHex(
                                            ApduSimulatorCardGateway.resolveAppletAid(vc.getCardId())))
                                    .append(" (").append(vc.getStatus()).append(")\n");
                        }
                        JOptionPane.showMessageDialog(frame,
                                deployedDetails.toString(),
                                "Cài thẻ lên jcsl thành công",
                                JOptionPane.INFORMATION_MESSAGE);
                    } else {
                        switchableGateway.useDelegate(virtualGateway);
                        deployBtn.setEnabled(accountService.isAdmin());
                        connectBtn.setEnabled(true);
                        hostField.setEnabled(true);
                        portField.setEnabled(true);
                        verifyPinBtn.setEnabled(false);
                        readChipBtn.setEnabled(false);
                        disconnectBtn.setEnabled(false);
                        modeBadge.setText("Chế độ: Thẻ ảo nội bộ");
                        modeBadge.setForeground(UiTheme.COLOR_NEUTRAL_FG);
                        updateSimulatorTrace.run();
                        JOptionPane.showMessageDialog(frame, outcome.errorMessage,
                                "Không cài được các thẻ lên jcsl", JOptionPane.ERROR_MESSAGE);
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
                        String modeSuffix = apduGateway.isMultiCardMode() ? "Nhiều thẻ" : "1 thẻ";
                        modeBadge.setText("Chế độ: Simulator jcsl — " + modeSuffix + " (" + host + ":" + port + ")");
                        modeBadge.setForeground(UiTheme.COLOR_ALLOW_FG);
                        updateSimulatorTrace.run();
                        if (outcome.pinResult != null && !outcome.pinResult.isSuccess()) {
                            JOptionPane.showMessageDialog(frame,
                                    "Đã kết nối tới jcsl nhưng xác thực PIN thất bại: "
                                            + outcome.pinResult.getMessage()
                                            + "\nBạn có thể sửa PIN và bấm 'Verify PIN'.",
                                    "Cảnh báo PIN trên jcsl",
                                    JOptionPane.WARNING_MESSAGE);
                        }
                    } else {
                        switchableGateway.useDelegate(virtualGateway);
                        connectBtn.setEnabled(true);
                        hostField.setEnabled(true);
                        portField.setEnabled(true);
                        verifyPinBtn.setEnabled(false);
                        readChipBtn.setEnabled(false);
                        disconnectBtn.setEnabled(false);
                        modeBadge.setText("Chế độ: Thẻ ảo nội bộ");
                        modeBadge.setForeground(UiTheme.COLOR_NEUTRAL_FG);
                        updateSimulatorTrace.run();
                        JOptionPane.showMessageDialog(frame, outcome.errorMessage,
                                "Không kết nối được jcsl", JOptionPane.ERROR_MESSAGE);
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
                JOptionPane.showMessageDialog(frame,
                        "Thẻ: " + targetCardId + " (AID " + apduGateway.getActiveAidHex() + ")\n" + res.getMessage(),
                        res.isSuccess() ? "Verify PIN thành công" : "Verify PIN thất bại",
                        res.isSuccess() ? JOptionPane.INFORMATION_MESSAGE : JOptionPane.WARNING_MESSAGE);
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
                String msg = "Thẻ đang chọn: " + targetCardId + " (AID " + apduGateway.getActiveAidHex() + ")"
                        + "\nChế độ nhiều thẻ: " + (apduGateway.isMultiCardMode() ? "Bật" : "Tắt (1 thẻ)")
                        + "\nTrạng thái thẻ: " + status.getStatus()
                        + "\nPIN đã xác thực: " + (status.isPinValidated() ? "Có" : "Chưa")
                        + "\nTổng lượt quẹt trên chip: " + status.getPunchCounter()
                        + "\nTrạng thái ca trên chip: " + (status.isShiftOpen() ? "Đang mở (CHECK_IN)" : "Đang đóng")
                        + "\nBản ghi cuối trên chip: "
                        + (last.getEventType().isPresent()
                                ? last.getEventType().get() + " lúc " + last.getTimestamp().get()
                                        + " (khu vực " + last.getAreaCode() + ")"
                                : "Chưa có dữ liệu");
                JOptionPane.showMessageDialog(frame, msg, "Trạng thái Simulator jcsl", JOptionPane.INFORMATION_MESSAGE);
            } catch (Exception ex) {
                updateSimulatorTrace.run();
                JOptionPane.showMessageDialog(frame, ex.getMessage(), "Lỗi đọc trạng thái jcsl",
                        JOptionPane.ERROR_MESSAGE);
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
            modeBadge.setText("Chế độ: Thẻ ảo nội bộ");
            modeBadge.setForeground(UiTheme.COLOR_NEUTRAL_FG);
            updateSimulatorTrace.run();
        });

        JPanel row2 = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 4));
        row2.setBorder(BorderFactory.createTitledBorder("Kết nối trực tiếp Java Card Simulator (jcsl)"));
        row2.add(new JLabel("Host:"));
        row2.add(hostField);
        row2.add(new JLabel("Port:"));
        row2.add(portField);
        row2.add(new JLabel("PIN thẻ:"));
        row2.add(pinField);
        row2.add(deployBtn);
        row2.add(connectBtn);
        row2.add(verifyPinBtn);
        row2.add(readChipBtn);
        row2.add(disconnectBtn);

        JPanel topArea = new JPanel(new BorderLayout(4, 4));
        JPanel topRows = new JPanel(new GridLayout(2, 1, 0, 2));
        topRows.add(row1);
        topRows.add(row2);
        topArea.add(topRows, BorderLayout.CENTER);
        topArea.add(apduTraceLabel, BorderLayout.SOUTH);

        JPanel workspacePanel = new JPanel(new BorderLayout(6, 6));
        workspacePanel.add(topArea, BorderLayout.NORTH);
        workspacePanel.add(tabs, BorderLayout.CENTER);

        final LoginPanel[] loginPanelRef = new LoginPanel[1];

        Runnable applySessionView = () -> {
            String currentUser = accountService.currentUser();
            if (currentUser == null) {
                frame.setTitle("Nhóm 11 — Đăng nhập Hệ thống Thẻ Nhân viên");
                topArea.setVisible(false);
                accessPanel.setScope(false, null);
                attendancePanel.setScope(false, null);
                shiftPanel.setScope(false, null);
                reportPanel.setScope(false, null);
                employeePanelRef[0].setScope(false);
                cardPanelRef[0].setScope(false, null);
                securityPanelRef[0].setScope(false, null);
                resetSeedBtn.setVisible(false);
                resetSeedBtn.setEnabled(false);
                securityCheck.setVisible(false);
                securityCheck.setEnabled(false);
                securityCheck.setSelected(true);
                deployBtn.setVisible(false);
                deployBtn.setEnabled(false);
                tabs.removeAll();
                if (loginPanelRef[0] != null) {
                    loginPanelRef[0].refreshMode();
                }
                rootLayout.show(rootContainer, "AUTH");
                return;
            }

            boolean admin = accountService.isAdmin();
            String currentEmpId = accountService.currentEmployeeId();
            topArea.setVisible(admin);
            if (admin) {
                frame.setTitle("Nhóm 11 — Giao diện Quản trị (ADMIN: " + currentUser + ")");
                roleBadge.setText("ADMIN: " + currentUser);
                roleBadge.setBackground(new Color(219, 234, 254));
                roleBadge.setForeground(new Color(30, 64, 175));
            } else {
                frame.setTitle("Nhóm 11 — Giao diện Người dùng (USER: " + currentUser + ")");
            }

            attendancePanel.setScope(admin, currentEmpId);
            shiftPanel.setScope(admin, currentEmpId);
            reportPanel.setScope(admin, currentEmpId);
            accessPanel.setScope(admin, currentEmpId);
            employeePanelRef[0].setScope(admin);
            cardPanelRef[0].setScope(admin, currentEmpId);
            securityPanelRef[0].setScope(admin, currentEmpId);

            resetSeedBtn.setVisible(admin);
            resetSeedBtn.setEnabled(admin);
            securityCheck.setVisible(admin);
            securityCheck.setEnabled(admin);
            if (!admin) {
                securityCheck.setSelected(true);
            }
            deployBtn.setVisible(admin);
            deployBtn.setEnabled(admin && !apduGateway.isConnected());

            java.awt.Component prevSelected = tabs.getSelectedComponent();
            tabs.removeAll();
            tabs.addTab("US10 · Chấm công", attendancePanel);
            tabs.addTab("US11 · Tính giờ làm", shiftPanel);
            tabs.addTab("US06 · Lịch sử & Báo cáo", reportPanel);
            if (admin) {
                tabs.addTab("US13 · Thống kê", statsPanel);
            }
            tabs.addTab("US12 · Kiểm soát ra vào", accessPanel);
            if (admin) {
                tabs.addTab("US05 · Nhân viên", employeePanelRef[0]);
            }
            tabs.addTab("US07·08 · Thẻ & PIN", cardPanelRef[0]);
            tabs.addTab("US09 · Bảo mật AES/RSA", securityPanelRef[0]);
            if (admin) {
                tabs.addTab("US01 · Quy tắc cố định", rulesPolicyPanel);
                tabs.addTab("US02 · Quyền tạm thời", grantsPolicyPanel);
            }
            tabs.addTab("US04 · Tài khoản", accountPanelRef[0]);

            if (prevSelected != null && tabs.indexOfComponent(prevSelected) >= 0) {
                tabs.setSelectedComponent(prevSelected);
            } else {
                tabs.setSelectedIndex(0);
            }
            refreshAllTabs.run();
            if (accountPanelRef[0] != null) {
                accountPanelRef[0].refresh();
            }
            rootLayout.show(rootContainer, "WORKSPACE");
        };

        accountPanelRef[0] = new AccountPanel(
                accountService, employeeProvider, cardProvider, cardPhotoService, updateSimulatorTrace, applySessionView);
        loginPanelRef[0] = new LoginPanel(accountService, applySessionView);

        tabs.addChangeListener(e -> {
            java.awt.Component selected = tabs.getSelectedComponent();
            if (selected == attendancePanel) {
                attendancePanel.refreshData();
            } else if (selected == shiftPanel) {
                shiftPanel.refreshData();
            } else if (selected == reportPanel) {
                reportPanel.refreshData();
            } else if (selected == statsPanel) {
                statsPanel.refreshData();
            } else if (selected == accessPanel) {
                accessPanel.refreshData();
            } else if (selected == employeePanelRef[0]) {
                employeePanelRef[0].refreshData();
            } else if (selected == cardPanelRef[0]) {
                cardPanelRef[0].refreshData();
            } else if (selected == securityPanelRef[0]) {
                securityPanelRef[0].refreshData();
            } else if (selected == rulesPolicyPanel) {
                rulesPolicyPanel.refreshData();
            } else if (selected == grantsPolicyPanel) {
                grantsPolicyPanel.refreshData();
            } else if (selected == accountPanelRef[0]) {
                accountPanelRef[0].refresh();
            }
        });

        rootContainer.add(loginPanelRef[0], "AUTH");
        rootContainer.add(workspacePanel, "WORKSPACE");
        applySessionView.run();
        frame.setVisible(true);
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
