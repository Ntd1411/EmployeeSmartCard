package com.nhom11.smartcard.host.service;

import com.nhom11.smartcard.host.db.SqliteDatabase;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

/** Local demo accounts. Host authorization is not an applet security boundary. */
public final class AccountService {
    public enum Role { ADMIN, USER }
    private static final String HEADER = "EMPLOYEE_ACCOUNTS_V1";
    private static final int ITERATIONS = 210_000;
    private final Path file;
    private final SqliteDatabase db;
    private final SecureRandom random = new SecureRandom();
    private Map<String, Account> accounts;
    private String session;
    private String cardSessionEmployeeId;

    private static final class Account {
        final String name; final Role role; final byte[] salt; final byte[] hash; final int iterations; final String employeeId;
        Account(String n, Role r, byte[] s, byte[] h, int i, String empId) {
            name = n; role = r; salt = s; hash = h; iterations = i;
            employeeId = (empId == null || empId.isBlank()) ? null : empId.trim();
        }
    }

    public AccountService(Path file) throws IOException {
        this.file = Objects.requireNonNull(file).toAbsolutePath();
        this.db = null;
        this.accounts = Files.exists(this.file) ? read() : new LinkedHashMap<>();
    }

    public AccountService(SqliteDatabase db) throws IOException {
        this.db = Objects.requireNonNull(db, "db");
        this.file = null;
        this.accounts = readFromDb();
    }

    public synchronized boolean needsSetup() {
        return db != null ? accounts.isEmpty() : (accounts.isEmpty() && Files.notExists(file));
    }
    public synchronized void setup(String username, char[] password) throws IOException {
        if (!needsSetup()) throw new IllegalStateException("Đã thiết lập tài khoản.");
        String name = validateName(username); validatePassword(password);
        Map<String,Account> next = new LinkedHashMap<>();
        next.put(name, makeAccount(name, Role.ADMIN, password, null));
        persist(next); accounts = next;
    }
    public synchronized boolean login(String username, char[] password) {
        session = null;
        cardSessionEmployeeId = null;
        if (username == null || password == null) return false;
        Account a = accounts.get(username.trim());
        if (a == null || !MessageDigest.isEqual(a.hash, derive(password, a.salt, a.iterations))) return false;
        session = a.name; return true;
    }

    /**
     * Authenticates a regular USER session after hardware/cryptographic verification of a smart card and PIN.
     * Never grants ADMIN privileges.
     */
    public synchronized void loginByVerifiedCard(String employeeId, String cardId) {
        if (needsSetup()) {
            throw new IllegalStateException("Chưa thiết lập tài khoản quản trị.");
        }
        if (employeeId == null || employeeId.isBlank()) {
            throw new IllegalArgumentException("Thẻ chưa gắn mã nhân viên hợp lệ.");
        }
        String empId = employeeId.trim();
        for (Account a : accounts.values()) {
            if (a.role == Role.USER && empId.equals(a.employeeId)) {
                session = a.name;
                cardSessionEmployeeId = null;
                return;
            }
        }
        String label = (cardId == null || cardId.isBlank()) ? empId : cardId.trim();
        session = "CARD:" + label;
        cardSessionEmployeeId = empId;
    }

    public synchronized void logout() {
        session = null;
        cardSessionEmployeeId = null;
    }

    public synchronized String currentUser() { return session; }
    public synchronized String currentEmployeeId() {
        if (session == null) return null;
        Account a = accounts.get(session);
        if (a != null) {
            return a.employeeId;
        }
        return cardSessionEmployeeId;
    }
    public synchronized boolean isAdmin() { return session != null && accounts.containsKey(session) && accounts.get(session).role == Role.ADMIN; }
    public synchronized void requireAdmin() { if (!isAdmin()) throw new SecurityException("Cần đăng nhập tài khoản quản trị."); }
    private void requireAdminPassword(char[] adminPassword) {
        requireAdmin();
        Account actor = accounts.get(session);
        if (actor == null || adminPassword == null || adminPassword.length == 0
                || !MessageDigest.isEqual(actor.hash, derive(adminPassword, actor.salt, actor.iterations))) {
            throw new SecurityException("Cần xác nhận đúng mật khẩu quản trị viên hiện tại cho thao tác tài khoản ADMIN.");
        }
    }
    public synchronized List<String> listUsers() {
        requireAdmin(); List<String> result = new ArrayList<>();
        for (Account a : accounts.values()) result.add(a.name + "\t" + a.role.name());
        return result;
    }
    public synchronized String employeeIdOf(String username) {
        requireAdmin();
        String key = username == null ? null : username.trim();
        Account a = key == null ? null : accounts.get(key);
        return a == null ? null : a.employeeId;
    }
    public synchronized void create(String username, char[] password, Role role) throws IOException {
        create(username, password, role, null, null);
    }
    public synchronized void create(String username, char[] password, Role role, String employeeId) throws IOException {
        create(username, password, role, employeeId, null);
    }
    /** Creating an ADMIN account requires step-up re-authentication with the current admin's password. */
    public synchronized void create(String username, char[] password, Role role, String employeeId, char[] adminConfirmPassword) throws IOException {
        requireAdmin(); String name = validateName(username); validatePassword(password); Objects.requireNonNull(role);
        if (role == Role.ADMIN) requireAdminPassword(adminConfirmPassword);
        String emp = normalizeEmployeeId(employeeId);
        if (accounts.containsKey(name)) throw new IllegalArgumentException("Tài khoản đã tồn tại.");
        Map<String,Account> next = new LinkedHashMap<>(accounts); next.put(name, makeAccount(name, role, password, emp));
        persist(next); accounts=next;
    }
    /** Allows the currently signed-in account (USER or ADMIN) to change only its own password. */
    public synchronized void changeOwnPassword(char[] currentPassword, char[] newPassword) throws IOException {
        if (session == null) throw new SecurityException("Cần đăng nhập để đổi mật khẩu.");
        Account old = accounts.get(session);
        if (old == null) throw new SecurityException("Phiên đăng nhập không hợp lệ.");
        if (currentPassword == null || !MessageDigest.isEqual(old.hash, derive(currentPassword, old.salt, old.iterations))) {
            throw new IllegalArgumentException("Mật khẩu hiện tại không đúng.");
        }
        validatePassword(newPassword);
        Account changed = makeAccount(old.name, old.role, newPassword, old.employeeId);
        Map<String, Account> next = new LinkedHashMap<>(accounts);
        next.put(old.name, changed);
        persist(next);
        accounts = next;
    }

    /** Update role and linked employeeId; admins cannot modify another user's password. */
    public synchronized void update(String username, char[] password, Role role) throws IOException {
        String key = username == null ? null : username.trim();
        Account old = key == null ? null : accounts.get(key);
        update(username, password, role, old == null ? null : old.employeeId, null);
    }
    public synchronized void update(String username, char[] password, Role role, String employeeId) throws IOException {
        update(username, password, role, employeeId, null);
    }
    /** Update role and optional linked employeeId; promoting to or demoting from ADMIN requires admin password confirmation. */
    public synchronized void update(String username, char[] password, Role role, String employeeId, char[] adminConfirmPassword) throws IOException {
        requireAdmin(); Objects.requireNonNull(role);
        if (password != null && password.length > 0) {
            throw new SecurityException("Quản trị viên không có quyền đổi mật khẩu tài khoản khác; người dùng tự đổi mật khẩu của mình.");
        }
        String key = username == null ? null : username.trim();
        Account old = key == null ? null : accounts.get(key);
        if (old == null) throw new IllegalArgumentException("Không tìm thấy tài khoản.");
        if (old.role != role && (old.role == Role.ADMIN || role == Role.ADMIN)) {
            requireAdminPassword(adminConfirmPassword);
        }
        if (old.role == Role.ADMIN && role != Role.ADMIN && adminCount() == 1) throw new IllegalArgumentException("Phải giữ ít nhất một quản trị viên.");
        String emp = normalizeEmployeeId(employeeId);
        Account changed = new Account(old.name, role, old.salt, old.hash, old.iterations, emp);
        Map<String,Account> next = new LinkedHashMap<>(accounts); next.put(old.name, changed);
        persist(next); accounts=next;
        if (old.name.equals(session) && role != Role.ADMIN) session=null;
    }
    public synchronized void delete(String username) throws IOException {
        delete(username, null);
    }
    /** Deleting any ADMIN account requires step-up re-authentication with the current admin's password. */
    public synchronized void delete(String username, char[] adminConfirmPassword) throws IOException {
        requireAdmin();
        String key = username == null ? null : username.trim();
        Account old = key == null ? null : accounts.get(key);
        if (old == null) throw new IllegalArgumentException("Không tìm thấy tài khoản.");
        if (old.role == Role.ADMIN) requireAdminPassword(adminConfirmPassword);
        if (old.role == Role.ADMIN && adminCount() == 1) throw new IllegalArgumentException("Phải giữ ít nhất một quản trị viên.");
        Map<String,Account> next = new LinkedHashMap<>(accounts); next.remove(old.name);
        persist(next); accounts=next; if (old.name.equals(session)) session=null;
    }
    private int adminCount() { return (int) accounts.values().stream().filter(a -> a.role==Role.ADMIN).count(); }
    private String validateName(String value) {
        if (value==null || !value.trim().matches("[A-Za-z0-9_.-]{3,40}")) throw new IllegalArgumentException("Tên tài khoản cần 3–40 ký tự chữ, số, dấu chấm, gạch hoặc gạch dưới.");
        return value.trim();
    }
    private void validatePassword(char[] value) { if (value==null || value.length<8 || value.length>128) throw new IllegalArgumentException("Mật khẩu cần 8–128 ký tự."); }
    private String normalizeEmployeeId(String value) {
        if (value == null || value.isBlank()) return null;
        String trimmed = value.trim();
        if (!trimmed.matches("[A-Za-z0-9_.-]{2,40}")) throw new IllegalArgumentException("Mã nhân viên không hợp lệ.");
        return trimmed;
    }
    private Account makeAccount(String name, Role role, char[] password, String employeeId) {
        byte[] salt=new byte[16]; random.nextBytes(salt); return new Account(name, role, salt, derive(password,salt,ITERATIONS),ITERATIONS,employeeId);
    }
    private static byte[] derive(char[] pass, byte[] salt, int iterations) {
        PBEKeySpec spec = new PBEKeySpec(pass,salt,iterations,256);
        try { return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded(); }
        catch (GeneralSecurityException e) { throw new IllegalStateException("Không hỗ trợ PBKDF2",e); }
        finally { spec.clearPassword(); }
    }
    private Map<String,Account> read() throws IOException {
        Map<String,Account> result=new LinkedHashMap<>();
        try {
            List<String> lines=Files.readAllLines(file,StandardCharsets.UTF_8);
            if(lines.isEmpty() || !HEADER.equals(lines.get(0))) throw new IllegalArgumentException("header");
            for (int i=1;i<lines.size();i++) {
                String[] p=lines.get(i).split("\\t",-1); if(p.length!=5 && p.length!=6) throw new IllegalArgumentException("row");
                String name=validateName(new String(Base64.getDecoder().decode(p[0]),StandardCharsets.UTF_8));
                Role role=Role.valueOf(p[1]); int iter=Integer.parseInt(p[2]);
                byte[] salt=Base64.getDecoder().decode(p[3]),hash=Base64.getDecoder().decode(p[4]);
                String empId=(p.length==6 && !p[5].isEmpty()) ? normalizeEmployeeId(new String(Base64.getDecoder().decode(p[5]),StandardCharsets.UTF_8)) : null;
                if(iter<100_000 || iter>2_000_000 || salt.length!=16 || hash.length!=32 || result.putIfAbsent(name,new Account(name,role,salt,hash,iter,empId))!=null) throw new IllegalArgumentException("record");
            }
            if(result.values().stream().noneMatch(a -> a.role==Role.ADMIN)) throw new IllegalArgumentException("missing admin");
        } catch(RuntimeException ex) { throw new IOException("Không đọc được file tài khoản; file không bị ghi đè: "+file,ex); }
        return result;
    }
    private Map<String, Account> readFromDb() throws IOException {
        Map<String, Account> result = new LinkedHashMap<>();
        String sql = "SELECT username, role, iterations, salt_b64, hash_b64, employee_id FROM accounts ORDER BY username ASC";
        try (Connection conn = db.openConnection(); PreparedStatement ps = conn.prepareStatement(sql);
                ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                String name = validateName(rs.getString("username"));
                Role role = Role.valueOf(rs.getString("role"));
                int iter = rs.getInt("iterations");
                byte[] salt = Base64.getDecoder().decode(rs.getString("salt_b64"));
                byte[] hash = Base64.getDecoder().decode(rs.getString("hash_b64"));
                String empId = normalizeEmployeeId(rs.getString("employee_id"));
                if (iter < 100_000 || iter > 2_000_000 || salt.length != 16 || hash.length != 32) {
                    throw new IllegalArgumentException("record");
                }
                result.put(name, new Account(name, role, salt, hash, iter, empId));
            }
            if (!result.isEmpty() && result.values().stream().noneMatch(a -> a.role == Role.ADMIN)) {
                throw new IllegalArgumentException("missing admin");
            }
        } catch (SQLException | RuntimeException ex) {
            throw new IOException("Không đọc được bảng tài khoản trong SQLite: " + ex.getMessage(), ex);
        }
        return result;
    }

    private void persist(Map<String,Account> values) throws IOException {
        if (db != null) {
            try (Connection conn = db.openConnection()) {
                conn.setAutoCommit(false);
                try {
                    try (Statement st = conn.createStatement()) {
                        st.executeUpdate("DELETE FROM accounts");
                    }
                    try (PreparedStatement ps = conn.prepareStatement(
                            "INSERT INTO accounts(username, role, iterations, salt_b64, hash_b64, employee_id) VALUES (?, ?, ?, ?, ?, ?)")) {
                        for (Account a : values.values()) {
                            ps.setString(1, a.name);
                            ps.setString(2, a.role.name());
                            ps.setInt(3, a.iterations);
                            ps.setString(4, Base64.getEncoder().encodeToString(a.salt));
                            ps.setString(5, Base64.getEncoder().encodeToString(a.hash));
                            ps.setString(6, a.employeeId);
                            ps.executeUpdate();
                        }
                    }
                    conn.commit();
                } catch (SQLException ex) {
                    conn.rollback();
                    throw ex;
                }
            } catch (SQLException ex) {
                throw new IOException("Không thể lưu tài khoản vào SQLite: " + ex.getMessage(), ex);
            }
            return;
        }
        List<String> lines=new ArrayList<>(); lines.add(HEADER);
        for(Account a:values.values()) {
            String empEnc = a.employeeId == null ? "" : Base64.getEncoder().encodeToString(a.employeeId.getBytes(StandardCharsets.UTF_8));
            lines.add(Base64.getEncoder().encodeToString(a.name.getBytes(StandardCharsets.UTF_8))+"\t"+a.role+"\t"+a.iterations+"\t"+Base64.getEncoder().encodeToString(a.salt)+"\t"+Base64.getEncoder().encodeToString(a.hash)+"\t"+empEnc);
        }
        Files.createDirectories(file.getParent()); Path tmp=Files.createTempFile(file.getParent(),"accounts-",".tmp");
        try { Files.write(tmp,lines,StandardCharsets.UTF_8); try { Files.move(tmp,file,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING); } catch(AtomicMoveNotSupportedException e) { Files.move(tmp,file,StandardCopyOption.REPLACE_EXISTING); } }
        finally { Files.deleteIfExists(tmp); }
    }
}
