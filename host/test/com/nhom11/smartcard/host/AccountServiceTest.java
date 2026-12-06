package com.nhom11.smartcard.host;

import com.nhom11.smartcard.host.service.AccountService;
import java.nio.file.Files;
import java.nio.file.Path;

public final class AccountServiceTest {
    static int checks;
    static void check(boolean b,String message) { if(!b) throw new AssertionError(message); checks++; }
    public static void main(String[] args) throws Exception {
        Path file=Files.createTempDirectory("account-test").resolve("users.tsv");
        AccountService s=new AccountService(file); check(s.needsSetup(),"setup needed");
        s.setup("admin", "demo-pass-1".toCharArray());
        check(!Files.readString(file).contains("demo-pass-1"),"no cleartext password");
        check(!s.login("admin","incorrect".toCharArray()),"bad password");
        try { s.create("user", "demo-pass-2".toCharArray(),AccountService.Role.USER); throw new AssertionError("unauthorized"); }
        catch(SecurityException expected) { check(true,"guard"); }
        check(s.login("admin","demo-pass-1".toCharArray()) && s.isAdmin(),"admin login");
        s.create("user","demo-pass-2".toCharArray(),AccountService.Role.USER,"EMP-001");
        check("EMP-001".equals(s.employeeIdOf("user")), "employee link stored");
        javax.swing.SwingUtilities.invokeAndWait(() -> {
            new com.nhom11.smartcard.host.ui.AccountPanel(s, () -> {});
            new com.nhom11.smartcard.host.ui.LoginPanel(s, () -> {});
        });
        check(true, "account and login panels construct in headless mode");
        try { s.delete("admin"); throw new AssertionError("admin deleted without re-auth"); } catch(SecurityException expected) { check(true,"delete admin requires re-auth"); }
        try { s.delete("admin", "demo-pass-1".toCharArray()); throw new AssertionError("last admin deleted"); } catch(IllegalArgumentException expected) { check(true,"last admin"); }
        try { s.create("admin2","demo-pass-9".toCharArray(),AccountService.Role.ADMIN); throw new AssertionError("admin created without re-auth"); }
        catch(SecurityException expected) { check(true,"create admin requires re-auth"); }
        try { s.create("admin2","demo-pass-9".toCharArray(),AccountService.Role.ADMIN,null,"wrong-admin".toCharArray()); throw new AssertionError("admin created with wrong re-auth"); }
        catch(SecurityException expected) { check(true,"create admin rejects wrong password"); }
        s.create("admin2","demo-pass-9".toCharArray(),AccountService.Role.ADMIN,null,"demo-pass-1".toCharArray());
        try { s.delete("admin2","wrong-admin".toCharArray()); throw new AssertionError("admin deleted with wrong re-auth"); }
        catch(SecurityException expected) { check(true,"delete admin rejects wrong password"); }
        s.delete("admin2","demo-pass-1".toCharArray());
        try { s.update(" user ",null,AccountService.Role.ADMIN,"EMP-001"); throw new AssertionError("promoted to admin without re-auth"); }
        catch(SecurityException expected) { check(true,"promote to admin requires re-auth"); }
        try { s.update(" user ","demo-pass-3".toCharArray(),AccountService.Role.USER); throw new AssertionError("admin changed user password"); }
        catch(SecurityException expected) { check(true,"admin forbidden from changing user password"); }
        s.update(" user ",null,AccountService.Role.USER,"EMP-001");
        s.logout();
        try { s.changeOwnPassword("demo-pass-2".toCharArray(),"demo-pass-3".toCharArray()); throw new AssertionError("anonymous password change"); }
        catch(SecurityException expected) { check(true,"anonymous password change denied"); }
        check(s.login("user","demo-pass-2".toCharArray()) && !s.isAdmin(),"user login");
        try { s.changeOwnPassword("wrong-pass".toCharArray(),"demo-pass-3".toCharArray()); throw new AssertionError("wrong current password"); }
        catch(IllegalArgumentException expected) { check(true,"wrong current password rejected"); }
        s.changeOwnPassword("demo-pass-2".toCharArray(),"demo-pass-3".toCharArray());
        s.logout(); check(!s.login("user","demo-pass-2".toCharArray()),"old password rejected");
        check(s.login("user","demo-pass-3".toCharArray()) && !s.isAdmin(),"user login with new password");
        check("EMP-001".equals(s.currentEmployeeId()), "employee link preserved across password change");
        try { s.listUsers(); throw new AssertionError("user listed accounts"); } catch(SecurityException expected) { check(true,"user denied"); }

        // Card-based USER login checks (must map existing USER or card session, never grant ADMIN)
        s.logout();
        s.loginByVerifiedCard("EMP-001", "CARD-001");
        check("user".equals(s.currentUser()) && !s.isAdmin() && "EMP-001".equals(s.currentEmployeeId()),
                "card login maps to matching USER account");
        s.loginByVerifiedCard("EMP-999", "CARD-999");
        check("CARD:CARD-999".equals(s.currentUser()) && !s.isAdmin() && "EMP-999".equals(s.currentEmployeeId()),
                "card login for unmapped employee opens USER card session");
        s.logout();
        check(s.currentUser() == null && s.currentEmployeeId() == null, "logout clears card session");
        s.login("admin", "demo-pass-1".toCharArray());
        s.update("admin", null, AccountService.Role.ADMIN, "EMP-ADMIN");
        s.logout();
        s.loginByVerifiedCard("EMP-ADMIN", "CARD-ADMIN");
        check(!s.isAdmin() && "CARD:CARD-ADMIN".equals(s.currentUser()),
                "card login never matches or grants ADMIN role");
        s.logout();

        AccountService reload=new AccountService(file); check(reload.login("admin","demo-pass-1".toCharArray()),"reload");
        check("EMP-001".equals(reload.employeeIdOf("user")), "employee link persisted across reload");
        reload.delete(" user "); reload.logout(); check(!reload.login("user","demo-pass-3".toCharArray()),"deleted");
        Files.writeString(file,"broken");
        try { new AccountService(file); throw new AssertionError("bad file"); } catch(java.io.IOException expected) { check(Files.readString(file).equals("broken"),"bad file preserved"); }
        System.out.println("AccountServiceTest: "+checks+" checks passed.");
    }
}
