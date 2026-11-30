package com.nhom11.smartcard.host;

import com.nhom11.smartcard.host.model.AccessDecision;
import com.nhom11.smartcard.host.model.AccessReasonCode;
import com.nhom11.smartcard.host.model.AccessRule;
import com.nhom11.smartcard.host.model.Area;
import com.nhom11.smartcard.host.model.AttendanceEventType;
import com.nhom11.smartcard.host.model.CardStatus;
import com.nhom11.smartcard.host.model.Employee;
import com.nhom11.smartcard.host.model.VirtualCard;
import com.nhom11.smartcard.host.provider.InMemoryAccessPolicyProvider;
import com.nhom11.smartcard.host.provider.InMemoryEmployeeProvider;
import com.nhom11.smartcard.host.provider.InMemoryVirtualCardProvider;
import com.nhom11.smartcard.host.provider.VirtualStoreCardGateway;
import com.nhom11.smartcard.host.repository.FileAccessLogRepository;
import com.nhom11.smartcard.host.repository.FileAttendanceRepository;
import com.nhom11.smartcard.host.service.AccessControlService;
import com.nhom11.smartcard.host.service.AttendanceService;
import com.nhom11.smartcard.host.service.CardLifecycleService;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;

public final class CardLifecycleServiceTest {
    private static int checks;
    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
        checks++;
    }
    private static VirtualCard card(String id) {
        return new VirtualCard(id, "E1", CardStatus.ACTIVE, true, true, LocalDateTime.now());
    }
    public static void main(String[] args) throws Exception {
        Path dir = Files.createTempDirectory("card-lifecycle-test");
        Path file = dir.resolve("states.tsv");
        InMemoryVirtualCardProvider cards = new InMemoryVirtualCardProvider();
        VirtualCard one = card("C1"), two = card("C2");
        cards.put(one); cards.put(two);
        boolean[] admin = {false};
        Runnable guard = () -> { if (!admin[0]) throw new SecurityException("admin required"); };
        CardLifecycleService service = new CardLifecycleService(file, cards, guard);
        try { service.changeStatus("C1", CardStatus.LOCKED); throw new AssertionError("guard missing"); }
        catch (SecurityException expected) { check(one.getStatus() == CardStatus.ACTIVE && Files.notExists(file), "unauthorized change"); }
        admin[0] = true;
        service.changeStatus("C1", CardStatus.LOCKED);
        check(one.getStatus() == CardStatus.LOCKED && !one.isPinVerified(), "lock resets PIN");
        check(two.getStatus() == CardStatus.ACTIVE, "other card unchanged");
        one.setStatus(CardStatus.ACTIVE);
        new CardLifecycleService(file, cards, guard);
        check(one.getStatus() == CardStatus.LOCKED, "reload persisted lock");
        service.changeStatus("C1", CardStatus.ACTIVE);
        check(one.getStatus() == CardStatus.ACTIVE && !one.isPinVerified(), "unlock requires PIN again");
        service.changeStatus("C1", CardStatus.REVOKED);
        try { service.changeStatus("C1", CardStatus.ACTIVE); throw new AssertionError("revocation reversed"); }
        catch (IllegalArgumentException expected) { check(one.getStatus() == CardStatus.REVOKED, "irreversible revoke"); }
        one.setStatus(CardStatus.ACTIVE);
        service.applySavedStates();
        check(one.getStatus() == CardStatus.REVOKED, "seed reload cannot undo revocation");
        try { service.changeStatus("missing", CardStatus.LOCKED); throw new AssertionError("unknown card"); }
        catch (IllegalArgumentException expected) { check(true, "unknown card rejected"); }
        Path invalid = dir.resolve("invalid.tsv"); Files.writeString(invalid, "bad");
        try { new CardLifecycleService(invalid, cards, guard); throw new AssertionError("invalid accepted"); }
        catch (java.io.IOException expected) { check(Files.readString(invalid).equals("bad"), "bad file not overwritten"); }
        Path badTarget = dir.resolve("blocked"); Files.writeString(badTarget, "x");
        CardLifecycleService failing = new CardLifecycleService(badTarget.resolve("state"), cards, guard);
        try { failing.changeStatus("C2", CardStatus.LOCKED); throw new AssertionError("write succeeded"); }
        catch (java.io.IOException expected) { check(two.getStatus() == CardStatus.ACTIVE, "failed write leaves card unchanged"); }

        // Chip-side sync hook checks (Option B: sync chip before persisting host)
        Path syncFile = dir.resolve("sync-states.tsv");
        InMemoryVirtualCardProvider syncCards = new InMemoryVirtualCardProvider();
        VirtualCard syncCard = card("C3");
        syncCards.put(syncCard);
        CardLifecycleService syncService = new CardLifecycleService(syncFile, syncCards, guard);
        int[] hookCalls = {0};
        try {
            syncService.changeStatus("C3", CardStatus.LOCKED, (id, st) -> {
                hookCalls[0]++;
                throw new IllegalStateException("chip rejected");
            });
            throw new AssertionError("sync failure ignored");
        } catch (IllegalStateException expected) {
            check(hookCalls[0] == 1 && syncCard.getStatus() == CardStatus.ACTIVE && Files.notExists(syncFile),
                    "chip sync failure keeps host and file unchanged");
        }
        syncService.changeStatus("C3", CardStatus.LOCKED, (id, st) -> hookCalls[0]++);
        check(hookCalls[0] == 2 && syncCard.getStatus() == CardStatus.LOCKED && Files.exists(syncFile),
                "chip sync success persists host state");
        syncService.changeStatus("C3", CardStatus.REVOKED, (id, st) -> hookCalls[0]++);
        try {
            syncService.changeStatus("C3", CardStatus.ACTIVE, (id, st) -> hookCalls[0]++);
            throw new AssertionError("revoked reopened with sync hook");
        } catch (IllegalArgumentException expected) {
            check(hookCalls[0] == 3, "revoked guard runs before chip sync hook");
        }

        // Integration check: US03 lifecycle changes enforced by US10 (Attendance) and US12 (Access)
        InMemoryEmployeeProvider employees = new InMemoryEmployeeProvider();
        employees.put(new Employee("E1", "Demo One", "Engineering", "Developer", true));
        employees.put(new Employee("E2", "Demo Two", "Engineering", "Developer", true));
        InMemoryVirtualCardProvider integCards = new InMemoryVirtualCardProvider();
        VirtualCard ic1 = new VirtualCard("IC-1", "E1", CardStatus.ACTIVE, true, true, LocalDateTime.now());
        VirtualCard ic2 = new VirtualCard("IC-2", "E2", CardStatus.ACTIVE, true, true, LocalDateTime.now());
        integCards.put(ic1); integCards.put(ic2);
        InMemoryAccessPolicyProvider policies = new InMemoryAccessPolicyProvider();
        policies.putArea(new Area("AREA-DEV", 1, "Dev", 1));
        policies.addRule(new AccessRule("R-DEV", "AREA-DEV", "Engineering", null, AccessRule.MatchMode.DEPARTMENT_OR_POSITION, true));
        VirtualStoreCardGateway gw = new VirtualStoreCardGateway(integCards);
        AttendanceService att = new AttendanceService(employees, integCards, new FileAttendanceRepository(), gw);
        AccessControlService acc = new AccessControlService(employees, integCards, policies, new FileAccessLogRepository(), gw);
        CardLifecycleService integLifecycle = new CardLifecycleService(dir.resolve("integ.tsv"), integCards, guard);
        LocalDateTime t0 = LocalDateTime.of(2026, 11, 30, 8, 0);

        check(acc.evaluateAccess("IC-1", "AREA-DEV", t0, true).getDecision() == AccessDecision.ALLOW, "active allowed US12");
        check(att.punch("IC-1", AttendanceEventType.CHECK_IN, t0, true, false).isAccepted(), "active allowed US10");
        integLifecycle.changeStatus("IC-1", CardStatus.LOCKED);
        var lockedAccess = acc.evaluateAccess("IC-1", "AREA-DEV", t0.plusMinutes(5), true);
        check(lockedAccess.getDecision() == AccessDecision.DENY && lockedAccess.getReasonCode() == AccessReasonCode.CARD_LOCKED, "locked denied US12");
        check(!att.punch("IC-1", AttendanceEventType.CHECK_OUT, t0.plusMinutes(5), true, false).isAccepted(), "locked denied US10");
        check(acc.evaluateAccess("IC-2", "AREA-DEV", t0.plusMinutes(5), true).getDecision() == AccessDecision.ALLOW, "other card still allowed");
        integLifecycle.changeStatus("IC-1", CardStatus.ACTIVE);
        ic1.setPinVerified(true);
        check(acc.evaluateAccess("IC-1", "AREA-DEV", t0.plusMinutes(10), true).getDecision() == AccessDecision.ALLOW, "unlocked allowed US12");
        check(att.punch("IC-1", AttendanceEventType.CHECK_OUT, t0.plusMinutes(10), true, false).isAccepted(), "unlocked allowed US10");
        integLifecycle.changeStatus("IC-1", CardStatus.REVOKED);
        var revokedAccess = acc.evaluateAccess("IC-1", "AREA-DEV", t0.plusMinutes(15), true);
        check(revokedAccess.getDecision() == AccessDecision.DENY && revokedAccess.getReasonCode() == AccessReasonCode.CARD_REVOKED, "revoked denied US12");
        check(!att.punch("IC-1", AttendanceEventType.CHECK_IN, t0.plusMinutes(15), true, false).isAccepted(), "revoked denied US10");

        System.out.println("CardLifecycleServiceTest: " + checks + " checks passed.");
    }
}
