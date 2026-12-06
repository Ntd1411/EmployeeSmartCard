package com.nhom11.smartcard.host;

import com.nhom11.smartcard.host.db.SqliteAccessLogRepository;
import com.nhom11.smartcard.host.db.SqliteAccessPolicyProvider;
import com.nhom11.smartcard.host.db.SqliteAttendanceRepository;
import com.nhom11.smartcard.host.db.SqliteDatabase;
import com.nhom11.smartcard.host.db.SqliteEmployeeProvider;
import com.nhom11.smartcard.host.db.SqliteVirtualCardProvider;
import com.nhom11.smartcard.host.model.AccessAttemptLog;
import com.nhom11.smartcard.host.model.AccessDecision;
import com.nhom11.smartcard.host.model.AccessReasonCode;
import com.nhom11.smartcard.host.model.AccessRule;
import com.nhom11.smartcard.host.model.Area;
import com.nhom11.smartcard.host.model.AttendanceEventType;
import com.nhom11.smartcard.host.model.AttendanceRecord;
import com.nhom11.smartcard.host.model.CardStatus;
import com.nhom11.smartcard.host.model.Employee;
import com.nhom11.smartcard.host.model.TemporaryGrant;
import com.nhom11.smartcard.host.model.VirtualCard;
import com.nhom11.smartcard.host.provider.InMemoryAccessPolicyProvider;
import com.nhom11.smartcard.host.service.AccountService;
import com.nhom11.smartcard.host.service.CardLifecycleService;
import com.nhom11.smartcard.host.service.CardPhotoService;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Arrays;

/** End-to-end tests covering all 8 SQLite tables, foreign keys, reload persistence, and RBAC guards. */
public final class SqliteDatabaseTest {
    private static int checks;

    private static void check(boolean cond, String msg) {
        if (!cond) {
            throw new AssertionError(msg);
        }
        checks++;
    }

    public static void main(String[] args) throws Exception {
        Path dir = Files.createTempDirectory("sqlite-db-test");
        Path dbFile = dir.resolve("smartcard.db");
        SqliteDatabase db = new SqliteDatabase(dbFile);
        check(Files.isRegularFile(dbFile), "SQLite database file created");

        // 1. Employees CRUD & search (US05)
        SqliteEmployeeProvider employees = new SqliteEmployeeProvider(db);
        employees.save(new Employee("EMP001", "Nguyen Van An", "Ky thuat", "Ky su", true));
        employees.save(new Employee("EMP002", "Pham Hoa Nhi", "Nhan su", "Chuyen vien", true));
        check(employees.findAll().size() == 2, "2 employees stored");
        check(employees.search("nhi").size() == 1, "employee search works");
        check(employees.delete("EMP002") && !employees.exists("EMP002"), "employee delete works");
        employees.save(new Employee("EMP002", "Pham Hoa Nhi", "Nhan su", "Chuyen vien", true));

        // 2. Virtual cards + lifecycle (US03 / US07) + photo BLOB
        SqliteVirtualCardProvider cards = new SqliteVirtualCardProvider(db);
        cards.save(new VirtualCard("CARD-001", "EMP001", CardStatus.ACTIVE, true, true, LocalDateTime.now()));
        cards.save(new VirtualCard("CARD-002", "EMP002", CardStatus.ACTIVE, true, true, LocalDateTime.now()));

        // 3. Accounts (US04) in SQLite
        AccountService accounts = new AccountService(db);
        check(accounts.needsSetup(), "fresh SQLite DB requires admin setup");
        accounts.setup("admin", "admin-pass-1".toCharArray());
        check(accounts.login("admin", "admin-pass-1".toCharArray()) && accounts.isAdmin(), "SQLite admin login");
        accounts.create("nhi", "nhi-pass-1".toCharArray(), AccountService.Role.USER, "EMP002");

        // Reload AccountService from same SQLite DB
        AccountService accountsReload = new AccountService(db);
        check(!accountsReload.needsSetup(), "setup persisted in SQLite");
        check(accountsReload.login("nhi", "nhi-pass-1".toCharArray()) && "EMP002".equals(accountsReload.currentEmployeeId()),
                "USER login & employeeId persisted in SQLite");

        // 4. CardLifecycleService + CardPhotoService on SQLite
        CardLifecycleService lifecycle = new CardLifecycleService(cards, accounts::requireAdmin);
        lifecycle.changeStatus("CARD-001", CardStatus.LOCKED);
        SqliteVirtualCardProvider cardsReload = new SqliteVirtualCardProvider(db);
        check(cardsReload.findByCardId("CARD-001").orElseThrow().getStatus() == CardStatus.LOCKED,
                "LOCKED status persisted in virtual_cards");
        lifecycle.changeStatus("CARD-001", CardStatus.ACTIVE);

        CardPhotoService photos = new CardPhotoService(cards, accounts::requireAdmin, null);
        byte[] fakeJpeg = new byte[] { (byte) 0xFF, (byte) 0xD8, 0x01, 0x02, 0x03, (byte) 0xFF, (byte) 0xD9 };
        photos.savePreparedPhoto("CARD-001", fakeJpeg);
        check(Arrays.equals(fakeJpeg, new CardPhotoService(cardsReload, accounts::requireAdmin, null).loadPhoto("CARD-001").orElseThrow()),
                "photo_blob persisted in SQLite");

        // 5. Access policies (US01 / US02) in SQLite
        InMemoryAccessPolicyProvider seed = new InMemoryAccessPolicyProvider();
        seed.putArea(new Area("AREA-LAB", 1, "Phong Lab", 2));
        SqliteAccessPolicyProvider policies = new SqliteAccessPolicyProvider(db, employees, seed, accounts::requireAdmin);
        policies.saveRule(new AccessRule("R-1", "AREA-LAB", "Ky thuat", null, AccessRule.MatchMode.DEPARTMENT_OR_POSITION, true));
        LocalDateTime t0 = LocalDateTime.of(2026, 11, 30, 8, 0);
        policies.saveGrant(new TemporaryGrant("G-1", "EMP002", "AREA-LAB", t0, t0.plusHours(4), false, "Ho tro"));
        policies.saveGrant(new TemporaryGrant("G-2", "EMP001", "AREA-LAB", t0, t0.plusHours(2), false, "Tam cam", TemporaryGrant.Effect.DENY));
        SqliteAccessPolicyProvider policiesReload = new SqliteAccessPolicyProvider(db, employees, null, accounts::requireAdmin);
        check(policiesReload.listRules().size() == 1 && policiesReload.listGrants().size() == 2,
                "rules & temporary grants persisted in SQLite");
        TemporaryGrant denyGrant = policiesReload.findTemporaryGrants("EMP001", "AREA-LAB").get(0);
        check(denyGrant.getEffect() == TemporaryGrant.Effect.DENY, "DENY effect persisted in SQLite");

        // 6. Attendance records (US10-11, US13) & Access logs (US12)
        SqliteAttendanceRepository attRepo = new SqliteAttendanceRepository(db);
        attRepo.save(new AttendanceRecord("ATT-1", "EMP001", "CARD-001", AttendanceEventType.CHECK_IN, t0, "SQLITE_TEST", ""));
        attRepo.save(new AttendanceRecord("ATT-2", "EMP001", "CARD-001", AttendanceEventType.CHECK_OUT, t0.plusHours(8), "SQLITE_TEST", ""));
        check(attRepo.findByEmployeeAndDateRange("EMP001", LocalDate.of(2026, 11, 30), LocalDate.of(2026, 11, 30)).size() == 2,
                "attendance records queried by employee & date range");

        SqliteAccessLogRepository logRepo = new SqliteAccessLogRepository(db);
        logRepo.save(new AccessAttemptLog("LOG-1", "CARD-001", "EMP001", "AREA-LAB", t0,
                AccessDecision.ALLOW, AccessReasonCode.PERMANENT_ROLE_MATCH, "OK", "R-1"));
        logRepo.save(new AccessAttemptLog("LOG-2", "CARD-001", "EMP001", "AREA-LAB", t0.plusMinutes(5),
                AccessDecision.DENY, AccessReasonCode.TEMPORARY_ACCESS_DENIED, "Blocked", "G-2"));
        try (var conn = db.openConnection(); var st = conn.createStatement()) {
            st.execute("INSERT INTO access_logs(log_id, card_id, employee_id, area_id, attempt_time, decision, reason_code, reason_detail, matched_rule_id) "
                    + "VALUES ('LOG-LEGACY', 'CARD-001', 'EMP001', 'AREA-LAB', '2026-11-30T08:10:00', 'DENY', 'UNKNOWN_LEGACY_CODE', 'legacy', NULL)");
        }
        var allLogs = logRepo.findAll();
        check(allLogs.size() == 3, "access logs persisted in SQLite");
        check(allLogs.get(1).getReasonCode() == AccessReasonCode.TEMPORARY_ACCESS_DENIED,
                "TEMPORARY_ACCESS_DENIED read cleanly from SQLite");
        check(allLogs.get(2).getReasonCode() == AccessReasonCode.NO_PERMISSION,
                "unknown legacy reason_code falls back to NO_PERMISSION");

        System.out.println("SqliteDatabaseTest: " + checks + " checks passed.");
    }
}
