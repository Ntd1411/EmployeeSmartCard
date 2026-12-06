package com.nhom11.smartcard.host.db;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Objects;

/**
 * SQLite database manager for EmployeeSmartCardHost (8 relational tables with foreign keys).
 */
public final class SqliteDatabase {

    private final Path dbFile;
    private final String jdbcUrl;

    public SqliteDatabase(Path dbFile) throws IOException {
        this.dbFile = Objects.requireNonNull(dbFile, "dbFile").toAbsolutePath();
        Path parent = this.dbFile.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        this.jdbcUrl = "jdbc:sqlite:" + this.dbFile;
        initializeSchema();
    }

    public Path getDbFile() {
        return dbFile;
    }

    /** Opens a new JDBC connection with SQLite foreign key enforcement enabled. */
    public Connection openConnection() throws SQLException {
        Connection conn = DriverManager.getConnection(jdbcUrl);
        try (Statement st = conn.createStatement()) {
            st.execute("PRAGMA foreign_keys = ON");
            st.execute("PRAGMA busy_timeout = 5000");
        }
        return conn;
    }

    private void initializeSchema() throws IOException {
        String[] ddl = {
            "CREATE TABLE IF NOT EXISTS employees ("
                    + "employee_id TEXT PRIMARY KEY, "
                    + "full_name TEXT NOT NULL, "
                    + "department TEXT NOT NULL, "
                    + "position TEXT NOT NULL, "
                    + "active INTEGER NOT NULL DEFAULT 1"
                    + ")",
            "CREATE TABLE IF NOT EXISTS virtual_cards ("
                    + "card_id TEXT PRIMARY KEY, "
                    + "employee_id TEXT NOT NULL REFERENCES employees(employee_id), "
                    + "status TEXT NOT NULL, "
                    + "pin_verified INTEGER NOT NULL DEFAULT 0, "
                    + "crypto_verified INTEGER NOT NULL DEFAULT 0, "
                    + "issued_at TEXT NOT NULL, "
                    + "photo_blob BLOB"
                    + ")",
            "CREATE TABLE IF NOT EXISTS areas ("
                    + "area_id TEXT PRIMARY KEY, "
                    + "area_code INTEGER NOT NULL UNIQUE, "
                    + "area_name TEXT NOT NULL, "
                    + "security_level INTEGER NOT NULL"
                    + ")",
            "CREATE TABLE IF NOT EXISTS access_rules ("
                    + "rule_id TEXT PRIMARY KEY, "
                    + "area_id TEXT NOT NULL REFERENCES areas(area_id), "
                    + "department TEXT, "
                    + "position TEXT, "
                    + "match_mode TEXT NOT NULL, "
                    + "enabled INTEGER NOT NULL DEFAULT 1"
                    + ")",
            "CREATE TABLE IF NOT EXISTS temporary_grants ("
                    + "grant_id TEXT PRIMARY KEY, "
                    + "employee_id TEXT NOT NULL REFERENCES employees(employee_id), "
                    + "area_id TEXT NOT NULL REFERENCES areas(area_id), "
                    + "start_time TEXT NOT NULL, "
                    + "end_time TEXT NOT NULL, "
                    + "revoked INTEGER NOT NULL DEFAULT 0, "
                    + "reason TEXT, "
                    + "effect TEXT NOT NULL DEFAULT 'ALLOW'"
                    + ")",
            "CREATE TABLE IF NOT EXISTS accounts ("
                    + "username TEXT PRIMARY KEY, "
                    + "role TEXT NOT NULL, "
                    + "iterations INTEGER NOT NULL, "
                    + "salt_b64 TEXT NOT NULL, "
                    + "hash_b64 TEXT NOT NULL, "
                    + "employee_id TEXT REFERENCES employees(employee_id)"
                    + ")",
            "CREATE TABLE IF NOT EXISTS attendance_records ("
                    + "seq INTEGER PRIMARY KEY AUTOINCREMENT, "
                    + "record_id TEXT NOT NULL UNIQUE, "
                    + "employee_id TEXT NOT NULL REFERENCES employees(employee_id), "
                    + "card_id TEXT NOT NULL, "
                    + "event_type TEXT NOT NULL, "
                    + "event_timestamp TEXT NOT NULL, "
                    + "source TEXT NOT NULL, "
                    + "note TEXT"
                    + ")",
            "CREATE TABLE IF NOT EXISTS access_logs ("
                    + "seq INTEGER PRIMARY KEY AUTOINCREMENT, "
                    + "log_id TEXT NOT NULL UNIQUE, "
                    + "card_id TEXT NOT NULL, "
                    + "employee_id TEXT, "
                    + "area_id TEXT NOT NULL, "
                    + "attempt_time TEXT NOT NULL, "
                    + "decision TEXT NOT NULL, "
                    + "reason_code TEXT NOT NULL, "
                    + "reason_detail TEXT NOT NULL, "
                    + "matched_rule_id TEXT"
                    + ")",
            "CREATE TABLE IF NOT EXISTS card_security_profiles ("
                    + "card_id TEXT PRIMARY KEY REFERENCES virtual_cards(card_id) ON DELETE CASCADE, "
                    + "pin_salt_b64 TEXT NOT NULL, "
                    + "pin_hash_b64 TEXT NOT NULL, "
                    + "pin_tries_remaining INTEGER NOT NULL DEFAULT 3, "
                    + "pin_locked INTEGER NOT NULL DEFAULT 0, "
                    + "aes_salt_b64 TEXT NOT NULL, "
                    + "wrapped_dek_iv_b64 TEXT NOT NULL, "
                    + "wrapped_dek_b64 TEXT NOT NULL, "
                    + "profile_iv_b64 TEXT NOT NULL, "
                    + "encrypted_profile_b64 TEXT NOT NULL, "
                    + "rsa_public_key_b64 TEXT NOT NULL, "
                    + "rsa_private_key_iv_b64 TEXT NOT NULL, "
                    + "rsa_private_key_wrapped_b64 TEXT NOT NULL, "
                    + "updated_at TEXT NOT NULL"
                    + ")",
            "CREATE TABLE IF NOT EXISTS security_test_logs ("
                    + "seq INTEGER PRIMARY KEY AUTOINCREMENT, "
                    + "log_id TEXT NOT NULL UNIQUE, "
                    + "card_id TEXT NOT NULL, "
                    + "operation TEXT NOT NULL, "
                    + "outcome TEXT NOT NULL, "
                    + "detail TEXT NOT NULL, "
                    + "created_at TEXT NOT NULL"
                    + ")",
            "CREATE TABLE IF NOT EXISTS departments ("
                    + "name TEXT PRIMARY KEY"
                    + ")",
            "CREATE TABLE IF NOT EXISTS positions ("
                    + "name TEXT PRIMARY KEY"
                    + ")",
            "CREATE INDEX IF NOT EXISTS idx_attendance_emp_time ON attendance_records(employee_id, event_timestamp)",
            "CREATE INDEX IF NOT EXISTS idx_access_logs_time ON access_logs(attempt_time)",
            "CREATE INDEX IF NOT EXISTS idx_security_logs_card_time ON security_test_logs(card_id, created_at)"
        };
        try (Connection conn = openConnection(); Statement st = conn.createStatement()) {
            for (String sql : ddl) {
                st.execute(sql);
            }
            ensureColumnExists(st, "temporary_grants", "effect", "TEXT NOT NULL DEFAULT 'ALLOW'");
        } catch (SQLException ex) {
            throw new IOException("Không thể khởi tạo CSDL SQLite tại " + dbFile + ": " + ex.getMessage(), ex);
        }
    }

    private static void ensureColumnExists(Statement st, String table, String column, String definition)
            throws SQLException {
        try {
            st.execute("ALTER TABLE " + table + " ADD COLUMN " + column + " " + definition);
        } catch (SQLException ex) {
            String msg = ex.getMessage();
            if (msg == null || !msg.toLowerCase().contains("duplicate column name")) {
                throw ex;
            }
        }
    }
}
