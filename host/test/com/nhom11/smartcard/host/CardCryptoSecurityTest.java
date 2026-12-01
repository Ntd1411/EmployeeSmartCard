package com.nhom11.smartcard.host;

import com.nhom11.smartcard.host.db.SqliteAccessLogRepository;
import com.nhom11.smartcard.host.db.SqliteAccessPolicyProvider;
import com.nhom11.smartcard.host.db.SqliteAttendanceRepository;
import com.nhom11.smartcard.host.db.SqliteCardSecurityRepository;
import com.nhom11.smartcard.host.db.SqliteDatabase;
import com.nhom11.smartcard.host.db.SqliteEmployeeProvider;
import com.nhom11.smartcard.host.db.SqliteVirtualCardProvider;
import com.nhom11.smartcard.host.model.AccessDecision;
import com.nhom11.smartcard.host.model.AccessReasonCode;
import com.nhom11.smartcard.host.model.AccessRule;
import com.nhom11.smartcard.host.model.Area;
import com.nhom11.smartcard.host.model.AttendanceEventType;
import com.nhom11.smartcard.host.model.Employee;
import com.nhom11.smartcard.host.model.SecurityOutcome;
import com.nhom11.smartcard.host.provider.CardGateway;
import com.nhom11.smartcard.host.provider.InMemoryAccessPolicyProvider;
import com.nhom11.smartcard.host.provider.VirtualStoreCardGateway;
import com.nhom11.smartcard.host.service.AccessControlService;
import com.nhom11.smartcard.host.service.AccountService;
import com.nhom11.smartcard.host.service.AttendanceService;
import com.nhom11.smartcard.host.service.CardCryptoService;
import com.nhom11.smartcard.host.service.CardIssuanceService;
import com.nhom11.smartcard.host.service.CardPinService;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;

/** Tests for US09: AES-GCM encryption/integrity, RSA challenge-response, tamper/forgery detection, and US10/US12 enforcement. */
public final class CardCryptoSecurityTest {

    private static int checks;

    private static void check(boolean cond, String msg) {
        if (!cond) {
            throw new AssertionError(msg);
        }
        checks++;
    }

    public static void main(String[] args) throws Exception {
        Path dir = Files.createTempDirectory("us09-crypto-test");
        SqliteDatabase db = new SqliteDatabase(dir.resolve("smartcard.db"));
        SqliteEmployeeProvider employees = new SqliteEmployeeProvider(db);
        SqliteVirtualCardProvider cards = new SqliteVirtualCardProvider(db);
        SqliteCardSecurityRepository secRepo = new SqliteCardSecurityRepository(db);

        AccountService accounts = new AccountService(db);
        accounts.setup("admin", "admin-pass-1".toCharArray());
        accounts.login("admin", "admin-pass-1".toCharArray());

        employees.save(new Employee("EMP001", "Tran Minh Khoa", "Ky thuat", "Lap trinh vien", true));
        employees.save(new Employee("EMP002", "Le Thu Trang", "Ke toan", "Ke toan vien", true));

        CardIssuanceService issuance = new CardIssuanceService(
                employees, cards, secRepo, null, accounts::requireAdmin);
        issuance.issueCard("EMP001", "CARD-001", "1234".toCharArray(), null);
        issuance.issueCard("EMP002", "CARD-002", "5678".toCharArray(), null);

        CardPinService pinService = new CardPinService(cards, secRepo, employees, null, accounts::requireAdmin);
        CardCryptoService cryptoService = new CardCryptoService(cards, secRepo, employees, accounts::requireAdmin);

        InMemoryAccessPolicyProvider seedPol = new InMemoryAccessPolicyProvider();
        seedPol.putArea(new Area("AREA-DEV", 1, "Phong Dev", 1));
        SqliteAccessPolicyProvider policies = new SqliteAccessPolicyProvider(db, employees, seedPol, accounts::requireAdmin);
        policies.saveRule(new AccessRule("R-DEV", "AREA-DEV", "Ky thuat", null, AccessRule.MatchMode.DEPARTMENT_OR_POSITION, true));

        VirtualStoreCardGateway gw = new VirtualStoreCardGateway(cards);
        AttendanceService attendance = new AttendanceService(employees, cards, new SqliteAttendanceRepository(db), gw);
        AccessControlService accessControl = new AccessControlService(employees, cards, policies, new SqliteAccessLogRepository(db), gw);

        LocalDateTime t0 = LocalDateTime.of(2026, 12, 1, 9, 0);

        // Precondition: verifyCardSecurity blocked if PIN not verified yet
        var prePin = cryptoService.verifyCardSecurity("CARD-001", "1234".toCharArray());
        check(!prePin.isSuccess() && !prePin.isForgeryDetected(), "crypto verify requires PIN first");

        // Verify PIN on CARD-001 and CARD-002
        check(pinService.verifyPin("CARD-001", "1234".toCharArray()).isSuccess(), "PIN verified for CARD-001");
        check(pinService.verifyPin("CARD-002", "5678".toCharArray()).isSuccess(), "PIN verified for CARD-002");

        // Change PIN on CARD-001 -> re-verify PIN -> TC-09-01 verify AES-GCM + RSA-2048
        check(pinService.changePin("CARD-001", "1234".toCharArray(), "2468".toCharArray(), "2468".toCharArray()).isSuccess(),
                "PIN changed to 2468");
        check(pinService.verifyPin("CARD-001", "2468".toCharArray()).isSuccess(), "new PIN verified");

        var validRes = cryptoService.verifyCardSecurity("CARD-001", "2468".toCharArray());
        check(validRes.isSuccess() && !validRes.isForgeryDetected() && !validRes.isProfileOutOfSync(),
                "TC-09-01: AES-GCM & RSA-2048 verification passed");
        check("EMP001".equals(validRes.getDecryptedPayload().getEmployeeId())
                        && "Tran Minh Khoa".equals(validRes.getDecryptedPayload().getFullName()),
                "decrypted payload matches employee");
        check(new SqliteVirtualCardProvider(db).findByCardId("CARD-001").orElseThrow().isCryptoVerified(),
                "cryptoVerified persisted in SQLite");
        check(attendance.punch("CARD-001", AttendanceEventType.CHECK_IN, t0, true, false).isAccepted(),
                "US10 accepts punch when PIN + AES/RSA verified");
        check(accessControl.evaluateAccess("CARD-001", "AREA-DEV", t0, true).getDecision() == AccessDecision.ALLOW,
                "US12 allows access when PIN + AES/RSA verified");

        // TC-09-05 & TC-09-06: RSA clone forgery clears cryptoVerified and blocks US10/US12
        var rsaForgery = cryptoService.simulateRsaForgeryAttack("CARD-001");
        check(!rsaForgery.isSuccess() && rsaForgery.isForgeryDetected(), "TC-09-05: RSA forgery detected");
        check(!cards.findByCardId("CARD-001").orElseThrow().isCryptoVerified(), "cryptoVerified cleared on RSA forgery");
        var punchAfterForgery = attendance.punch("CARD-001", AttendanceEventType.CHECK_OUT, t0.plusMinutes(5), true, false);
        check(!punchAfterForgery.isAccepted()
                        && punchAfterForgery.getCardStatusWord() == CardGateway.SW_SECURITY_STATUS_NOT_SATISFIED,
                "TC-09-06: US10 denies punch after RSA forgery");
        var accAfterForgery = accessControl.evaluateAccess("CARD-001", "AREA-DEV", t0.plusMinutes(5), true);
        check(accAfterForgery.getDecision() == AccessDecision.DENY
                        && accAfterForgery.getReasonCode() == AccessReasonCode.CRYPTO_INVALID,
                "TC-09-06: US12 denies access with CRYPTO_INVALID after RSA forgery");

        // Re-verify valid card to restore cryptoVerified = true
        check(cryptoService.verifyCardSecurity("CARD-001", "2468".toCharArray()).isSuccess(), "valid re-verify restores true");

        // TC-09-02: 1-bit AES ciphertext tamper detected on next verification
        var tamperSim = cryptoService.simulateAesTamperAttack("CARD-001");
        check(tamperSim.isForgeryDetected() && !cards.findByCardId("CARD-001").orElseThrow().isCryptoVerified(),
                "TC-09-02: AES tamper simulation flagged");
        var verifyTampered = cryptoService.verifyCardSecurity("CARD-001", "2468".toCharArray());
        check(!verifyTampered.isSuccess() && verifyTampered.isForgeryDetected(),
                "TC-09-02: AEADBadTagException caught on tampered ciphertext");

        // Restore valid AES payload via syncCardProfileWithEmployee
        var restored = cryptoService.syncCardProfileWithEmployee("CARD-001", "2468".toCharArray());
        check(restored.isSuccess(), "syncCardProfileWithEmployee restored valid AES ciphertext");
        check(cryptoService.verifyCardSecurity("CARD-001", "2468".toCharArray()).isSuccess(),
                "card verifies cleanly after restore");

        // TC-09-03: Cross-card ciphertext swap detected (DEK/AAD mismatch)
        var swapRes = cryptoService.simulateCrossCardSwapAttack("CARD-002", "CARD-001", "2468".toCharArray());
        check(!swapRes.isSuccess() && swapRes.isForgeryDetected()
                        && !cards.findByCardId("CARD-001").orElseThrow().isCryptoVerified(),
                "TC-09-03: cross-card ciphertext swap detected");
        check(cryptoService.verifyCardSecurity("CARD-001", "2468".toCharArray()).isSuccess(), "CARD-001 itself uncorrupted");

        // TC-09-04: US05 employee update triggers out-of-sync warning, NOT forgery
        employees.save(new Employee("EMP001", "Tran Minh Khoa", "Ky thuat", "Truong nhom", true));
        var outOfSyncRes = cryptoService.verifyCardSecurity("CARD-001", "2468".toCharArray());
        check(outOfSyncRes.isSuccess() && !outOfSyncRes.isForgeryDetected() && outOfSyncRes.isProfileOutOfSync(),
                "TC-09-04: US05 update marked out-of-sync, not forgery");
        check(cryptoService.syncCardProfileWithEmployee("CARD-001", "2468".toCharArray()).isSuccess(),
                "sync updates encrypted card payload");
        check(!cryptoService.verifyCardSecurity("CARD-001", "2468".toCharArray()).isProfileOutOfSync(),
                "out-of-sync flag cleared after sync");

        // RBAC check: non-admin cannot run tamper simulations or sync profile
        accounts.create("user1", "user-pass-1".toCharArray(), AccountService.Role.USER, "EMP001");
        accounts.login("user1", "user-pass-1".toCharArray());
        try {
            cryptoService.simulateRsaForgeryAttack("CARD-001");
            throw new AssertionError("non-admin ran tamper simulation");
        } catch (SecurityException expected) {
            check(true, "non-admin blocked from tamper simulation");
        }
        try {
            cryptoService.syncCardProfileWithEmployee("CARD-001", "2468".toCharArray());
            throw new AssertionError("non-admin synced card profile");
        } catch (SecurityException expected) {
            check(true, "non-admin blocked from syncCardProfileWithEmployee");
        }
        // Regular user CAN verify their own card security
        check(cryptoService.verifyCardSecurity("CARD-001", "2468".toCharArray()).isSuccess(),
                "regular user can verify AES/RSA on own card");

        long forgeryLogs = cryptoService.findLogs("CARD-001").stream()
                .filter(l -> l.getOutcome() == SecurityOutcome.FORGERY_DETECTED)
                .count();
        check(forgeryLogs >= 4, "FORGERY_DETECTED entries recorded in security_test_logs");

        System.out.println("CardCryptoSecurityTest: " + checks + " checks passed.");
    }
}
