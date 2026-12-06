package com.nhom11.smartcard.host;

import com.nhom11.smartcard.host.db.SqliteAccessPolicyProvider;
import com.nhom11.smartcard.host.db.SqliteDatabase;
import com.nhom11.smartcard.host.db.SqliteEmployeeProvider;
import com.nhom11.smartcard.host.db.SqliteOrganizationRepository;
import com.nhom11.smartcard.host.model.AccessRule;
import com.nhom11.smartcard.host.model.Area;
import com.nhom11.smartcard.host.model.Employee;
import com.nhom11.smartcard.host.model.TemporaryGrant;
import com.nhom11.smartcard.host.provider.InMemoryAccessPolicyProvider;
import com.nhom11.smartcard.host.ui.AccessPolicyPanel;
import com.nhom11.smartcard.host.ui.OrganizationPanel;
import com.nhom11.smartcard.host.ui.SearchableSelector;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;
import javax.swing.SwingUtilities;

/**
 * Tests for UI/UX enhancements: hybrid binary+substring search, centralized department/position
 * repository, and US01/US02 duplicate & overlap conflict detection.
 */
public final class UiEnhancementsTest {

    private static int checks;

    private static void check(boolean condition, String message) {
        checks++;
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    public static void main(String[] args) throws Exception {
        testHybridSearch();
        testOrganizationRepository();
        testUs01AndUs02ConflictRules();
        System.out.println("UiEnhancementsTest: " + checks + " checks passed.");
    }

    private static void testHybridSearch() {
        List<Employee> list = List.of(
                new Employee("EMP001", "Nguyễn Văn An", "Kỹ thuật", "Kỹ sư", true),
                new Employee("EMP002", "Phạm Hoa Nhi", "Nhân sự", "Chuyên viên", true),
                new Employee("EMP003", "Trần Minh Đức", "An ninh", "Trưởng ca", true),
                new Employee("EMP010", "Lê Thu Hà", "Kỹ thuật", "Kiểm thử", true));

        var all = SearchableSelector.filterHybrid(list, Employee::getEmployeeId,
                e -> e.getEmployeeId() + " — " + e.getFullName() + " (" + e.getDepartment() + ")", "");
        check(all.size() == 4, "empty query returns full list");

        var byPrefix = SearchableSelector.filterHybrid(list, Employee::getEmployeeId,
                e -> e.getEmployeeId() + " — " + e.getFullName(), "EMP01");
        check(byPrefix.size() == 1 && byPrefix.get(0).getEmployeeId().equals("EMP010"),
                "binary search prefix match on employeeId");

        var byNameNoAccent = SearchableSelector.filterHybrid(list, Employee::getEmployeeId,
                e -> e.getEmployeeId() + " — " + e.getFullName(), "duc");
        check(byNameNoAccent.size() == 1 && byNameNoAccent.get(0).getEmployeeId().equals("EMP003"),
                "diacritic-insensitive substring match handles đ -> d");

        var byDeptNoAccent = SearchableSelector.filterHybrid(list, Employee::getEmployeeId,
                e -> e.getEmployeeId() + " — " + e.getFullName() + " (" + e.getDepartment() + ")", "ky thuat");
        check(byDeptNoAccent.size() == 2, "diacritic-insensitive department match");

        var none = SearchableSelector.filterHybrid(list, Employee::getEmployeeId,
                Employee::getFullName, "khongtontai");
        check(none.isEmpty(), "non-matching query returns empty list");
    }

    private static void testOrganizationRepository() throws Exception {
        Path dir = Files.createTempDirectory("org-repo-test-");
        SqliteDatabase db = new SqliteDatabase(dir.resolve("smartcard.db"));
        SqliteEmployeeProvider employees = new SqliteEmployeeProvider(db);
        employees.save(new Employee("EMP001", "An", "Kỹ thuật", "Kỹ sư", true));
        InMemoryAccessPolicyProvider seed = new InMemoryAccessPolicyProvider();
        seed.putArea(new Area("AREA-LAB", 1, "Lab", 2));
        SqliteAccessPolicyProvider policies = new SqliteAccessPolicyProvider(db, employees, seed, () -> { });
        policies.saveRule(new AccessRule("R1", "AREA-LAB", "Kỹ thuật", "Kỹ sư",
                AccessRule.MatchMode.DEPARTMENT_AND_POSITION, true));

        SqliteOrganizationRepository org = new SqliteOrganizationRepository(db, () -> { });
        check(org.listDepartments().contains("Kỹ thuật"), "synced existing department");
        check(org.listPositions().contains("Kỹ sư"), "synced existing position");

        org.addDepartment("Tài chính");
        check(org.listDepartments().contains("Tài chính"), "added new department");

        try {
            org.addDepartment("tài chính");
            throw new AssertionError("duplicate department accepted");
        } catch (IllegalArgumentException expected) {
            check(true, "case-insensitive duplicate department rejected");
        }

        // Rename cascades to employees and access_rules
        org.renameDepartment("Kỹ thuật", "Công nghệ");
        check(org.listDepartments().contains("Công nghệ") && !org.listDepartments().contains("Kỹ thuật"),
                "department renamed");
        check("Công nghệ".equals(employees.findById("EMP001").orElseThrow().getDepartment()),
                "employee department updated on rename");
        check("Công nghệ".equals(policies.listRules().get(0).getDepartment()),
                "access_rule department updated on rename");

        // Deleting in-use department blocked; unused department allowed
        try {
            org.deleteDepartment("Công nghệ");
            throw new AssertionError("in-use department deleted");
        } catch (IllegalStateException expected) {
            check(true, "in-use department delete blocked");
        }
        org.deleteDepartment("Tài chính");
        check(!org.listDepartments().contains("Tài chính"), "unused department deleted");

        // Headless panel smoke test
        SwingUtilities.invokeAndWait(() -> new OrganizationPanel(org, () -> { }));
        check(true, "OrganizationPanel constructs in headless mode");
    }

    private static void testUs01AndUs02ConflictRules() {
        Employee emp = new Employee("EMP001", "An", "Kỹ thuật", "Kỹ sư", true);
        AccessRule rActive = new AccessRule("R1", "A1", "Kỹ thuật", null,
                AccessRule.MatchMode.DEPARTMENT_OR_POSITION, true);
        AccessRule rDisabled = new AccessRule("R2", "A2", "Nhân sự", null,
                AccessRule.MatchMode.DEPARTMENT_OR_POSITION, false);
        List<AccessRule> rules = List.of(rActive, rDisabled);

        // US01 duplicate detection
        AccessRule dupActive = new AccessRule("NEW-1", "A1", "  kỹ thuật ", null,
                AccessRule.MatchMode.DEPARTMENT_OR_POSITION, true);
        check(AccessPolicyPanel.findDuplicateRule(rules, dupActive).map(AccessRule::getRuleId).orElse("").equals("R1"),
                "US01 detects duplicate enabled rule");

        AccessRule dupDisabled = new AccessRule("NEW-2", "A2", "nhân sự", null,
                AccessRule.MatchMode.DEPARTMENT_OR_POSITION, true);
        check(AccessPolicyPanel.findDuplicateRule(rules, dupDisabled).map(AccessRule::getRuleId).orElse("").equals("R2"),
                "US01 detects duplicate disabled rule");

        AccessRule selfEdit = new AccessRule("R1", "A1", "Kỹ thuật", null,
                AccessRule.MatchMode.DEPARTMENT_OR_POSITION, false);
        check(AccessPolicyPanel.findDuplicateRule(rules, selfEdit).isEmpty(),
                "US01 ignores self when editing");

        // US02 conflict analysis (5 cases)
        LocalDateTime now = LocalDateTime.of(2026, 12, 6, 10, 0);
        TemporaryGrant activeAllow = new TemporaryGrant("G1", "EMP001", "A2",
                now.plusHours(1), now.plusHours(4), false, "allow", TemporaryGrant.Effect.ALLOW);
        TemporaryGrant revokedDeny = new TemporaryGrant("G2", "EMP001", "A3",
                now.plusHours(1), now.plusHours(4), true, "revoked", TemporaryGrant.Effect.DENY);
        List<TemporaryGrant> grants = List.of(activeAllow, revokedDeny);

        // Case 1: same effect active overlap -> block
        TemporaryGrant cand1 = new TemporaryGrant("NEW-G1", "EMP001", "A2",
                now.plusHours(2), now.plusHours(5), false, "", TemporaryGrant.Effect.ALLOW);
        check(AccessPolicyPanel.analyzeGrantConflict(grants, rules, emp, cand1, now).type()
                == AccessPolicyPanel.GrantConflict.Type.SAME_EFFECT_ACTIVE_OVERLAP,
                "US02 Case 1: same effect active overlap");

        // Case 2: opposite effect active overlap -> confirm warning
        TemporaryGrant cand2 = new TemporaryGrant("NEW-G2", "EMP001", "A2",
                now.plusHours(2), now.plusHours(3), false, "", TemporaryGrant.Effect.DENY);
        check(AccessPolicyPanel.analyzeGrantConflict(grants, rules, emp, cand2, now).type()
                == AccessPolicyPanel.GrantConflict.Type.OPPOSITE_EFFECT_OVERLAP,
                "US02 Case 2: opposite effect overlap");

        // Case 3: revoked overlap -> confirm recreate
        TemporaryGrant cand3 = new TemporaryGrant("NEW-G3", "EMP001", "A3",
                now.plusHours(2), now.plusHours(3), false, "", TemporaryGrant.Effect.DENY);
        check(AccessPolicyPanel.analyzeGrantConflict(grants, rules, emp, cand3, now).type()
                == AccessPolicyPanel.GrantConflict.Type.REVOKED_OVERLAP,
                "US02 Case 3: revoked overlap");

        // Case 4: non-overlapping time window -> NONE
        TemporaryGrant cand4 = new TemporaryGrant("NEW-G4", "EMP001", "A2",
                now.plusHours(5), now.plusHours(6), false, "", TemporaryGrant.Effect.ALLOW);
        check(AccessPolicyPanel.analyzeGrantConflict(grants, rules, emp, cand4, now).type()
                == AccessPolicyPanel.GrantConflict.Type.NONE,
                "US02 Case 4: non-overlapping allowed cleanly");

        // Case 5: ALLOW redundant with enabled permanent rule -> confirm
        TemporaryGrant cand5 = new TemporaryGrant("NEW-G5", "EMP001", "A1",
                now.plusHours(1), now.plusHours(2), false, "", TemporaryGrant.Effect.ALLOW);
        check(AccessPolicyPanel.analyzeGrantConflict(grants, rules, emp, cand5, now).type()
                == AccessPolicyPanel.GrantConflict.Type.REDUNDANT_WITH_PERMANENT_RULE,
                "US02 Case 5: redundant with enabled permanent rule");
    }
}
