package com.nhom11.smartcard.host.db;

import com.nhom11.smartcard.host.model.CardSecurityProfile;
import com.nhom11.smartcard.host.model.SecurityOperation;
import com.nhom11.smartcard.host.model.SecurityOutcome;
import com.nhom11.smartcard.host.model.SecurityTestLog;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * SQLite DAO managing {@code card_security_profiles} and {@code security_test_logs} for US07-US09.
 */
public final class SqliteCardSecurityRepository {

    private static final DateTimeFormatter LOG_TIME_FMT = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");
    private final SqliteDatabase db;

    public SqliteCardSecurityRepository(SqliteDatabase db) {
        this.db = Objects.requireNonNull(db, "db");
    }

    /** Inserts or updates a virtual card security profile atomically. */
    public synchronized void saveProfile(CardSecurityProfile profile) {
        Objects.requireNonNull(profile, "profile");
        String sql = "INSERT INTO card_security_profiles("
                + "card_id, pin_salt_b64, pin_hash_b64, pin_tries_remaining, pin_locked, "
                + "aes_salt_b64, wrapped_dek_iv_b64, wrapped_dek_b64, profile_iv_b64, encrypted_profile_b64, "
                + "rsa_public_key_b64, rsa_private_key_iv_b64, rsa_private_key_wrapped_b64, updated_at) "
                + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?) "
                + "ON CONFLICT(card_id) DO UPDATE SET "
                + "pin_salt_b64=excluded.pin_salt_b64, pin_hash_b64=excluded.pin_hash_b64, "
                + "pin_tries_remaining=excluded.pin_tries_remaining, pin_locked=excluded.pin_locked, "
                + "aes_salt_b64=excluded.aes_salt_b64, wrapped_dek_iv_b64=excluded.wrapped_dek_iv_b64, "
                + "wrapped_dek_b64=excluded.wrapped_dek_b64, profile_iv_b64=excluded.profile_iv_b64, "
                + "encrypted_profile_b64=excluded.encrypted_profile_b64, rsa_public_key_b64=excluded.rsa_public_key_b64, "
                + "rsa_private_key_iv_b64=excluded.rsa_private_key_iv_b64, "
                + "rsa_private_key_wrapped_b64=excluded.rsa_private_key_wrapped_b64, "
                + "updated_at=excluded.updated_at";
        try (Connection conn = db.openConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, profile.getCardId());
            ps.setString(2, profile.getPinSaltB64());
            ps.setString(3, profile.getPinHashB64());
            ps.setInt(4, profile.getPinTriesRemaining());
            ps.setInt(5, profile.isPinLocked() ? 1 : 0);
            ps.setString(6, profile.getAesSaltB64());
            ps.setString(7, profile.getWrappedDekIvB64());
            ps.setString(8, profile.getWrappedDekB64());
            ps.setString(9, profile.getProfileIvB64());
            ps.setString(10, profile.getEncryptedProfileB64());
            ps.setString(11, profile.getRsaPublicKeyB64());
            ps.setString(12, profile.getRsaPrivateKeyIvB64());
            ps.setString(13, profile.getRsaPrivateKeyWrappedB64());
            ps.setString(14, profile.getUpdatedAt().toString());
            ps.executeUpdate();
        } catch (SQLException ex) {
            throw new IllegalStateException("Lỗi lưu hồ sơ bảo mật thẻ vào SQLite: " + ex.getMessage(), ex);
        }
    }

    /** Loads a card security profile by card ID. */
    public synchronized Optional<CardSecurityProfile> findProfile(String cardId) {
        if (cardId == null || cardId.isBlank()) {
            return Optional.empty();
        }
        String sql = "SELECT card_id, pin_salt_b64, pin_hash_b64, pin_tries_remaining, pin_locked, "
                + "aes_salt_b64, wrapped_dek_iv_b64, wrapped_dek_b64, profile_iv_b64, encrypted_profile_b64, "
                + "rsa_public_key_b64, rsa_private_key_iv_b64, rsa_private_key_wrapped_b64, updated_at "
                + "FROM card_security_profiles WHERE card_id = ?";
        try (Connection conn = db.openConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, cardId.trim());
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(mapProfile(rs)) : Optional.empty();
            }
        } catch (SQLException ex) {
            throw new IllegalStateException("Lỗi đọc hồ sơ bảo mật thẻ từ SQLite: " + ex.getMessage(), ex);
        }
    }

    /** Updates only PIN retry counter and lock state in SQLite. */
    public synchronized void updatePinAttemptState(String cardId, int triesRemaining, boolean locked, LocalDateTime updatedAt) {
        String sql = "UPDATE card_security_profiles SET pin_tries_remaining = ?, pin_locked = ?, updated_at = ? "
                + "WHERE card_id = ?";
        try (Connection conn = db.openConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, triesRemaining);
            ps.setInt(2, locked ? 1 : 0);
            ps.setString(3, updatedAt.toString());
            ps.setString(4, cardId);
            ps.executeUpdate();
        } catch (SQLException ex) {
            throw new IllegalStateException("Lỗi cập nhật trạng thái thử PIN: " + ex.getMessage(), ex);
        }
    }

    /** Creates a unique log ID and appends an audit entry into {@code security_test_logs}. */
    public synchronized SecurityTestLog recordLog(
            String cardId,
            SecurityOperation operation,
            SecurityOutcome outcome,
            String detail) {
        LocalDateTime now = LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS);
        String logId = "SEC-" + now.format(LOG_TIME_FMT) + "-"
                + UUID.randomUUID().toString().replace("-", "").substring(0, 8).toUpperCase(Locale.ROOT);
        SecurityTestLog entry = new SecurityTestLog(logId, cardId, operation, outcome, detail, now);
        saveLog(entry);
        return entry;
    }

    /** Appends an audit entry into {@code security_test_logs}. */
    public synchronized void saveLog(SecurityTestLog log) {
        Objects.requireNonNull(log, "log");
        String sql = "INSERT INTO security_test_logs(log_id, card_id, operation, outcome, detail, created_at) "
                + "VALUES (?, ?, ?, ?, ?, ?)";
        try (Connection conn = db.openConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, log.getLogId());
            ps.setString(2, log.getCardId());
            ps.setString(3, log.getOperation().name());
            ps.setString(4, log.getOutcome().name());
            ps.setString(5, log.getDetail());
            ps.setString(6, log.getCreatedAt().toString());
            ps.executeUpdate();
        } catch (SQLException ex) {
            throw new IllegalStateException("Lỗi lưu nhật ký bảo mật thẻ: " + ex.getMessage(), ex);
        }
    }

    /** Lists all security logs ordered chronologically. */
    public synchronized List<SecurityTestLog> findAllLogs() {
        String sql = "SELECT log_id, card_id, operation, outcome, detail, created_at "
                + "FROM security_test_logs ORDER BY seq ASC";
        List<SecurityTestLog> result = new ArrayList<>();
        try (Connection conn = db.openConnection(); PreparedStatement ps = conn.prepareStatement(sql);
                ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                result.add(mapLog(rs));
            }
        } catch (SQLException ex) {
            throw new IllegalStateException("Lỗi đọc nhật ký bảo mật thẻ: " + ex.getMessage(), ex);
        }
        return result;
    }

    /** Lists security logs filtered to a specific virtual card. */
    public synchronized List<SecurityTestLog> findLogsByCard(String cardId) {
        if (cardId == null || cardId.isBlank()) {
            return List.of();
        }
        String sql = "SELECT log_id, card_id, operation, outcome, detail, created_at "
                + "FROM security_test_logs WHERE card_id = ? ORDER BY seq ASC";
        List<SecurityTestLog> result = new ArrayList<>();
        try (Connection conn = db.openConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, cardId.trim());
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    result.add(mapLog(rs));
                }
            }
        } catch (SQLException ex) {
            throw new IllegalStateException("Lỗi đọc nhật ký bảo mật theo thẻ: " + ex.getMessage(), ex);
        }
        return result;
    }

    private static CardSecurityProfile mapProfile(ResultSet rs) throws SQLException {
        return new CardSecurityProfile(
                rs.getString("card_id"),
                rs.getString("pin_salt_b64"),
                rs.getString("pin_hash_b64"),
                rs.getInt("pin_tries_remaining"),
                rs.getInt("pin_locked") != 0,
                rs.getString("aes_salt_b64"),
                rs.getString("wrapped_dek_iv_b64"),
                rs.getString("wrapped_dek_b64"),
                rs.getString("profile_iv_b64"),
                rs.getString("encrypted_profile_b64"),
                rs.getString("rsa_public_key_b64"),
                rs.getString("rsa_private_key_iv_b64"),
                rs.getString("rsa_private_key_wrapped_b64"),
                LocalDateTime.parse(rs.getString("updated_at")));
    }

    private static SecurityTestLog mapLog(ResultSet rs) throws SQLException {
        return new SecurityTestLog(
                rs.getString("log_id"),
                rs.getString("card_id"),
                SecurityOperation.valueOf(rs.getString("operation")),
                SecurityOutcome.valueOf(rs.getString("outcome")),
                rs.getString("detail"),
                LocalDateTime.parse(rs.getString("created_at")));
    }
}
