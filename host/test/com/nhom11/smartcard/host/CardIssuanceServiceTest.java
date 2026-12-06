package com.nhom11.smartcard.host;

import com.nhom11.smartcard.host.db.SqliteCardSecurityRepository;
import com.nhom11.smartcard.host.db.SqliteDatabase;
import com.nhom11.smartcard.host.db.SqliteEmployeeProvider;
import com.nhom11.smartcard.host.db.SqliteVirtualCardProvider;
import com.nhom11.smartcard.host.model.CardSecurityProfile;
import com.nhom11.smartcard.host.model.CardStatus;
import com.nhom11.smartcard.host.model.Employee;
import com.nhom11.smartcard.host.model.SecurityOperation;
import com.nhom11.smartcard.host.model.SecurityOutcome;
import com.nhom11.smartcard.host.model.VirtualCard;
import com.nhom11.smartcard.host.service.AccountService;
import com.nhom11.smartcard.host.service.CardIssuanceService;
import com.nhom11.smartcard.host.service.CardPhotoService;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;
import javax.imageio.ImageIO;

/** Tests for US07: virtual card issuance, employee linking, RBAC guard, photo attachment, and SQLite reload. */
public final class CardIssuanceServiceTest {

    private static int checks;

    private static void check(boolean cond, String msg) {
        if (!cond) {
            throw new AssertionError(msg);
        }
        checks++;
    }

    public static void main(String[] args) throws Exception {
        Path dir = Files.createTempDirectory("us07-issuance-test");
        SqliteDatabase db = new SqliteDatabase(dir.resolve("smartcard.db"));
        SqliteEmployeeProvider employees = new SqliteEmployeeProvider(db);
        SqliteVirtualCardProvider cards = new SqliteVirtualCardProvider(db);
        SqliteCardSecurityRepository securityRepo = new SqliteCardSecurityRepository(db);

        AccountService accounts = new AccountService(db);
        accounts.setup("admin", "admin-pass-1".toCharArray());
        accounts.login("admin", "admin-pass-1".toCharArray());

        employees.save(new Employee("EMP001", "Tran Minh Khoa", "Ky thuat", "Lap trinh vien", true));
        employees.save(new Employee("EMP002", "Le Thu Trang", "Ke toan", "Ke toan vien", true));
        employees.save(new Employee("EMP003", "Pham Gia Huy", "Nhan su", "Chuyen vien", false));

        // Seed EMP001 with an ACTIVE card, EMP002 with a REVOKED historical card.
        LocalDateTime t0 = LocalDateTime.of(2026, 11, 20, 9, 0);
        cards.save(new VirtualCard("CARD-001", "EMP001", CardStatus.ACTIVE, false, false, t0));
        cards.save(new VirtualCard("CARD-002", "EMP002", CardStatus.REVOKED, false, false, t0));

        CardPhotoService photoService = new CardPhotoService(cards, accounts::requireAdmin, null);
        CardIssuanceService issuance = new CardIssuanceService(
                employees, cards, securityRepo, photoService, accounts::requireAdmin);

        // Seed security profiles initialized idempotently for pre-existing cards
        int seeded = issuance.ensureSeedSecurityProfiles("1234".toCharArray());
        check(seeded == 2, "seed profiles created for 2 existing cards");
        check(issuance.ensureSeedSecurityProfiles("1234".toCharArray()) == 0, "seed profile init is idempotent");

        // TC-07-01: Issue new card for EMP002 (whose previous card is REVOKED) with generated photo
        Path sampleImg = dir.resolve("sample.png");
        BufferedImage img = new BufferedImage(160, 200, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setColor(new Color(30, 64, 175));
        g.fillRect(0, 0, 160, 200);
        g.dispose();
        ImageIO.write(img, "png", sampleImg.toFile());

        VirtualCard issued = issuance.issueCard("EMP002", null, "2468".toCharArray(), sampleImg);
        check("CARD-003".equals(issued.getCardId()), "auto-generated sequential card ID CARD-003");
        check(issued.getStatus() == CardStatus.ACTIVE && !issued.isPinVerified() && !issued.isCryptoVerified(),
                "newly issued card starts ACTIVE and unverified");
        check(photoService.loadPhoto("CARD-003").isPresent(), "photo saved with newly issued card");

        CardSecurityProfile profile = securityRepo.findProfile("CARD-003").orElseThrow();
        check(profile.getPinTriesRemaining() == 3 && !profile.isPinLocked(), "PIN retry counter starts at 3");
        check(!profile.getPinHashB64().contains("2468"), "PIN hash does not leak plaintext PIN");
        check(!profile.getRsaPublicKeyB64().isBlank() && !profile.getEncryptedProfileB64().isBlank(),
                "AES ciphertext and RSA public key initialized");

        // TC-07-02: Reject issuing when employee already has ACTIVE card, inactive employee, or missing employee
        try {
            issuance.issueCard("EMP001", null, "1234".toCharArray(), null);
            throw new AssertionError("duplicate active card allowed");
        } catch (IllegalArgumentException expected) {
            check(true, "rejected issuing second active card for EMP001");
        }
        try {
            issuance.issueCard("EMP003", null, "1234".toCharArray(), null);
            throw new AssertionError("inactive employee issued card");
        } catch (IllegalArgumentException expected) {
            check(true, "rejected issuing card to inactive employee");
        }
        try {
            issuance.issueCard("EMP999", null, "1234".toCharArray(), null);
            throw new AssertionError("unknown employee issued card");
        } catch (IllegalArgumentException expected) {
            check(true, "rejected unknown employee");
        }
        try {
            issuance.issueCard("EMP002", "CARD-003", "1234".toCharArray(), null);
            throw new AssertionError("duplicate card ID allowed");
        } catch (IllegalArgumentException expected) {
            check(true, "rejected duplicate card ID");
        }

        // Preferred card lookup prioritizes ACTIVE over REVOKED
        check("CARD-003".equals(issuance.findPreferredCardForEmployee("EMP002").orElseThrow().getCardId()),
                "preferred card returns ACTIVE CARD-003 instead of REVOKED CARD-002");

        // TC-07-03: Non-admin blocked from issuing
        accounts.create("user1", "user-pass-1".toCharArray(), AccountService.Role.USER, "EMP001");
        accounts.login("user1", "user-pass-1".toCharArray());
        try {
            issuance.issueCard("EMP002", "CARD-099", "1234".toCharArray(), null);
            throw new AssertionError("non-admin allowed to issue card");
        } catch (SecurityException expected) {
            check(cards.findByCardId("CARD-099").isEmpty(), "non-admin issuance blocked cleanly");
        }

        // TC-07-04: Reload from SQLite preserves card, security profile, photo, and issuance log
        SqliteVirtualCardProvider cardsReload = new SqliteVirtualCardProvider(db);
        SqliteCardSecurityRepository secReload = new SqliteCardSecurityRepository(db);
        check(cardsReload.findByCardId("CARD-003").isPresent(), "issued card persisted across reload");
        check(secReload.findProfile("CARD-003").isPresent(), "security profile persisted across reload");
        check(cardsReload.loadPhotoBlob("CARD-003").isPresent(), "card photo persisted across reload");
        List<com.nhom11.smartcard.host.model.SecurityTestLog> logs = secReload.findLogsByCard("CARD-003");
        check(logs.size() == 1
                && logs.get(0).getOperation() == SecurityOperation.ISSUE_CARD
                && logs.get(0).getOutcome() == SecurityOutcome.SUCCESS,
                "ISSUE_CARD audit log persisted");

        // TC-07-05: Safe deletion strictly allows ADMIN + REVOKED cards and cascades profile/photo cleanup
        try {
            issuance.deleteRevokedCard("CARD-002");
            throw new AssertionError("non-admin allowed to delete card");
        } catch (SecurityException expected) {
            check(cards.findByCardId("CARD-002").isPresent(), "non-admin deletion blocked cleanly");
        }

        accounts.login("admin", "admin-pass-1".toCharArray());
        try {
            issuance.deleteRevokedCard("CARD-001");
            throw new AssertionError("active card deletion allowed");
        } catch (IllegalStateException expected) {
            check(cards.findByCardId("CARD-001").isPresent(), "ACTIVE card cannot be deleted before revoke");
        }

        issuance.deleteRevokedCard("CARD-002");
        check(cards.findByCardId("CARD-002").isEmpty(), "REVOKED card deleted from live cache");
        SqliteVirtualCardProvider cardsAfterDelete = new SqliteVirtualCardProvider(db);
        SqliteCardSecurityRepository secAfterDelete = new SqliteCardSecurityRepository(db);
        check(cardsAfterDelete.findByCardId("CARD-002").isEmpty(), "deleted card absent after SQLite reload");
        check(secAfterDelete.findProfile("CARD-002").isEmpty(), "security profile cascaded on card deletion");
        List<com.nhom11.smartcard.host.model.SecurityTestLog> deleteLogs = secAfterDelete.findLogsByCard("CARD-002");
        check(deleteLogs.stream().anyMatch(l -> l.getOperation() == SecurityOperation.DELETE_CARD
                && l.getOutcome() == SecurityOutcome.SUCCESS),
                "DELETE_CARD audit log persisted");

        System.out.println("CardIssuanceServiceTest: " + checks + " checks passed.");
    }
}
