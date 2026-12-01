package com.nhom11.smartcard.host;

import com.nhom11.smartcard.host.crypto.AesCardCipher;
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
import com.nhom11.smartcard.host.model.CardSecurityProfile;
import com.nhom11.smartcard.host.model.CardStatus;
import com.nhom11.smartcard.host.model.Employee;
import com.nhom11.smartcard.host.model.VirtualCard;
import com.nhom11.smartcard.host.provider.CardGateway;
import com.nhom11.smartcard.host.provider.InMemoryAccessPolicyProvider;
import com.nhom11.smartcard.host.provider.VirtualStoreCardGateway;
import com.nhom11.smartcard.host.service.AccessControlService;
import com.nhom11.smartcard.host.service.AccountService;
import com.nhom11.smartcard.host.service.AttendanceService;
import com.nhom11.smartcard.host.service.CardIssuanceService;
import com.nhom11.smartcard.host.service.CardLifecycleService;
import com.nhom11.smartcard.host.service.CardPinService;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.Base64;

/** Tests for US08: PIN verification, 3-retry lockout, PIN change with KEK re-wrap, admin reset, and US10/US12 enforcement. */
public final class CardPinServiceTest {

    private static int checks;

    private static void check(boolean cond, String msg) {
        if (!cond) {
            throw new AssertionError(msg);
        }
        checks++;
    }

    public static void main(String[] args) throws Exception {
        Path dir = Files.createTempDirectory("us08-pin-test");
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
        VirtualCard card1 = issuance.issueCard("EMP001", "CARD-001", "1234".toCharArray(), null);
        VirtualCard card2 = issuance.issueCard("EMP002", "CARD-002", "4321".toCharArray(), null);

        CardPinService pinService = new CardPinService(cards, secRepo, employees, null, accounts::requireAdmin);
        CardLifecycleService lifecycle = new CardLifecycleService(cards, accounts::requireAdmin);

        // TC-08-06 (pre-verify): US10 and US12 reject unverified PIN
        InMemoryAccessPolicyProvider seedPol = new InMemoryAccessPolicyProvider();
        seedPol.putArea(new Area("AREA-DEV", 1, "Phong Dev", 1));
        SqliteAccessPolicyProvider policies = new SqliteAccessPolicyProvider(db, employees, seedPol, accounts::requireAdmin);
        policies.saveRule(new AccessRule("R-DEV", "AREA-DEV", "Ky thuat", null, AccessRule.MatchMode.DEPARTMENT_OR_POSITION, true));

        VirtualStoreCardGateway gw = new VirtualStoreCardGateway(cards);
        AttendanceService attendance = new AttendanceService(
                employees, cards, new SqliteAttendanceRepository(db), gw);
        AccessControlService accessControl = new AccessControlService(
                employees, cards, policies, new SqliteAccessLogRepository(db), gw);

        LocalDateTime t0 = LocalDateTime.of(2026, 12, 1, 8, 30);
        check(!attendance.punch("CARD-001", AttendanceEventType.CHECK_IN, t0, true, false).isAccepted(),
                "US10 denies punch before PIN verify");
        var denyAcc = accessControl.evaluateAccess("CARD-001", "AREA-DEV", t0, true);
        check(denyAcc.getDecision() == AccessDecision.DENY && denyAcc.getReasonCode() == AccessReasonCode.PIN_NOT_VERIFIED,
                "US12 denies access with PIN_NOT_VERIFIED");

        // TC-08-01: Correct PIN verification succeeds and persists in SQLite
        CardPinService.PinActionResult ok = pinService.verifyPin("CARD-001", "1234".toCharArray());
        check(ok.isSuccess() && ok.getStatusWord() == CardGateway.SW_NO_ERROR && ok.getTriesRemaining() == 3,
                "valid PIN verified with SW=0x9000");
        check(cards.findByCardId("CARD-001").orElseThrow().isPinVerified(), "pinVerified updated in memory");
        SqliteVirtualCardProvider cardsReload = new SqliteVirtualCardProvider(db);
        check(cardsReload.findByCardId("CARD-001").orElseThrow().isPinVerified(), "pinVerified persisted in SQLite");

        // Confirm US10/US12 proceed once PIN + crypto flags are satisfied
        cards.updateVerificationFlags("CARD-001", true, true);
        check(attendance.punch("CARD-001", AttendanceEventType.CHECK_IN, t0, true, false).isAccepted(),
                "US10 accepts punch after PIN & crypto verify");
        check(accessControl.evaluateAccess("CARD-001", "AREA-DEV", t0, true).getDecision() == AccessDecision.ALLOW,
                "US12 allows access after PIN & crypto verify");

        // TC-08-02 & TC-08-03: 3 consecutive wrong PINs lock CARD-002
        CardPinService.PinActionResult w1 = pinService.verifyPin("CARD-002", "0000".toCharArray());
        check(!w1.isSuccess() && w1.getTriesRemaining() == 2 && w1.getStatusWord() == 0x63C2 && !w1.isPinLocked(),
                "1st wrong PIN leaves 2 tries (SW=0x63C2)");
        CardPinService.PinActionResult w2 = pinService.verifyPin("CARD-002", "9999".toCharArray());
        check(!w2.isSuccess() && w2.getTriesRemaining() == 1 && w2.getStatusWord() == 0x63C1 && !w2.isPinLocked(),
                "2nd wrong PIN leaves 1 try (SW=0x63C1)");
        CardPinService.PinActionResult w3 = pinService.verifyPin("CARD-002", "8888".toCharArray());
        check(!w3.isSuccess() && w3.getTriesRemaining() == 0 && w3.isPinLocked()
                        && w3.getStatusWord() == CardGateway.SW_CARD_LOCKED_OR_REVOKED,
                "3rd wrong PIN locks PIN (SW=0x6983)");
        CardPinService.PinActionResult w4 = pinService.verifyPin("CARD-002", "4321".toCharArray());
        check(!w4.isSuccess() && w4.isPinLocked() && !card2.isPinVerified(),
                "correct PIN rejected after 3-retry PIN lockout");

        // TC-08-05: Change PIN on CARD-001 and verify DEK unwrap works with new PIN
        CardPinService.PinActionResult chBad = pinService.changePin(
                "CARD-001", "1234".toCharArray(), "5678".toCharArray(), "9999".toCharArray());
        check(!chBad.isSuccess(), "mismatched confirm PIN rejected");
        CardPinService.PinActionResult chOk = pinService.changePin(
                "CARD-001", "1234".toCharArray(), "5678".toCharArray(), "5678".toCharArray());
        check(chOk.isSuccess() && !cards.findByCardId("CARD-001").orElseThrow().isPinVerified(),
                "PIN changed and requires fresh verification");
        check(!pinService.verifyPin("CARD-001", "1234".toCharArray()).isSuccess(), "old PIN rejected after change");
        check(pinService.verifyPin("CARD-001", "5678".toCharArray()).isSuccess(), "new PIN accepted after change");

        // Verify KEK derived from new PIN 5678 unwraps DEK and decrypts AES profile payload
        CardSecurityProfile prof1 = secRepo.findProfile("CARD-001").orElseThrow();
        Base64.Decoder dec = Base64.getDecoder();
        byte[] kek = AesCardCipher.deriveKekFromPin("5678".toCharArray(), dec.decode(prof1.getAesSaltB64()));
        byte[] aad = "CARD-001".getBytes(StandardCharsets.UTF_8);
        byte[] dek = AesCardCipher.decryptGcm(kek, dec.decode(prof1.getWrappedDekIvB64()), dec.decode(prof1.getWrappedDekB64()), aad);
        byte[] plainProfile = AesCardCipher.decryptGcm(dek, dec.decode(prof1.getProfileIvB64()), dec.decode(prof1.getEncryptedProfileB64()), aad);
        AesCardCipher.CardProfilePayload decoded = AesCardCipher.decodeProfilePayload(plainProfile);
        check("EMP001".equals(decoded.getEmployeeId()) && "Tran Minh Khoa".equals(decoded.getFullName()),
                "re-wrapped DEK decrypts employee profile after PIN change");
        AesCardCipher.zero(kek);
        AesCardCipher.zero(dek);

        // TC-08-04: LOCKED / REVOKED cards reject PIN verification; locking clears pinVerified
        cards.updateVerificationFlags("CARD-001", true, true);
        lifecycle.changeStatus("CARD-001", CardStatus.LOCKED);
        check(!card1.isPinVerified(), "locking card clears pinVerified");
        check(!pinService.verifyPin("CARD-001", "5678".toCharArray()).isSuccess(), "LOCKED card rejects PIN");

        // TC-08-06b: Admin resets PIN-locked CARD-002, non-admin blocked from reset
        accounts.create("user1", "user-pass-1".toCharArray(), AccountService.Role.USER, "EMP002");
        accounts.login("user1", "user-pass-1".toCharArray());
        try {
            pinService.adminResetPin("CARD-002", "7777".toCharArray());
            throw new AssertionError("non-admin allowed to reset PIN");
        } catch (SecurityException expected) {
            check(true, "non-admin blocked from adminResetPin");
        }
        accounts.login("admin", "admin-pass-1".toCharArray());
        CardPinService.PinActionResult resetRes = pinService.adminResetPin("CARD-002", "7777".toCharArray());
        check(resetRes.isSuccess() && !pinService.isPinLocked("CARD-002") && pinService.getTriesRemaining("CARD-002") == 3,
                "admin unblocked PIN-locked CARD-002");
        check(pinService.verifyPin("CARD-002", "7777".toCharArray()).isSuccess(), "unblocked card verifies new PIN");

        // Revoked card cannot reset PIN
        lifecycle.changeStatus("CARD-002", CardStatus.REVOKED);
        check(!pinService.adminResetPin("CARD-002", "9999".toCharArray()).isSuccess(),
                "REVOKED card rejects adminResetPin");

        System.out.println("CardPinServiceTest: " + checks + " checks passed.");
    }
}
