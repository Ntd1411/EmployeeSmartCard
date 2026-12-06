package com.nhom11.smartcard.host.db;

import com.nhom11.smartcard.host.model.CardStatus;
import com.nhom11.smartcard.host.model.VirtualCard;
import com.nhom11.smartcard.host.provider.VirtualCardProvider;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * SQLite-backed VirtualCardProvider with live in-memory cache for fast UI/gateway access.
 * Ready for US03 (lifecycle), US07 (card issuance), and 16 KiB photo BLOB storage.
 */
public final class SqliteVirtualCardProvider implements VirtualCardProvider {

    private final SqliteDatabase db;
    private final Map<String, VirtualCard> cache = new LinkedHashMap<>();

    public SqliteVirtualCardProvider(SqliteDatabase db) {
        this.db = Objects.requireNonNull(db, "db");
        reloadCache();
    }

    public synchronized void reloadCache() {
        cache.clear();
        String sql = "SELECT card_id, employee_id, status, pin_verified, crypto_verified, issued_at "
                + "FROM virtual_cards ORDER BY card_id ASC";
        try (Connection conn = db.openConnection(); PreparedStatement ps = conn.prepareStatement(sql);
                ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                VirtualCard card = new VirtualCard(
                        rs.getString("card_id"),
                        rs.getString("employee_id"),
                        CardStatus.valueOf(rs.getString("status")),
                        rs.getInt("pin_verified") != 0,
                        rs.getInt("crypto_verified") != 0,
                        LocalDateTime.parse(rs.getString("issued_at")));
                cache.put(card.getCardId(), card);
            }
        } catch (SQLException ex) {
            throw new IllegalStateException("Lỗi tải danh sách thẻ từ SQLite: " + ex.getMessage(), ex);
        }
    }

    /** Inserts or updates a virtual card while preserving any existing photo_blob. */
    public synchronized void save(VirtualCard card) {
        Objects.requireNonNull(card, "card");
        String sql = "INSERT INTO virtual_cards(card_id, employee_id, status, pin_verified, crypto_verified, issued_at) "
                + "VALUES (?, ?, ?, ?, ?, ?) "
                + "ON CONFLICT(card_id) DO UPDATE SET "
                + "employee_id=excluded.employee_id, status=excluded.status, "
                + "pin_verified=excluded.pin_verified, crypto_verified=excluded.crypto_verified, "
                + "issued_at=excluded.issued_at";
        try (Connection conn = db.openConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, card.getCardId());
            ps.setString(2, card.getEmployeeId());
            ps.setString(3, card.getStatus().name());
            ps.setInt(4, card.isPinVerified() ? 1 : 0);
            ps.setInt(5, card.isCryptoVerified() ? 1 : 0);
            ps.setString(6, card.getIssuedAt().toString());
            ps.executeUpdate();
            cache.put(card.getCardId(), card);
        } catch (SQLException ex) {
            throw new IllegalStateException("Lỗi lưu thẻ ảo vào SQLite: " + ex.getMessage(), ex);
        }
    }

    public synchronized void updateStatus(String cardId, CardStatus status, boolean pinVerified) {
        VirtualCard existing = cache.get(cardId);
        boolean crypto = existing != null && status != CardStatus.REVOKED && existing.isCryptoVerified();
        String sql = "UPDATE virtual_cards SET status = ?, pin_verified = ?, crypto_verified = ? WHERE card_id = ?";
        try (Connection conn = db.openConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, status.name());
            ps.setInt(2, pinVerified ? 1 : 0);
            ps.setInt(3, crypto ? 1 : 0);
            ps.setString(4, cardId);
            ps.executeUpdate();
            if (existing != null) {
                existing.setStatus(status);
                existing.setPinVerified(pinVerified);
                existing.setCryptoVerified(crypto);
            }
        } catch (SQLException ex) {
            throw new IllegalStateException("Lỗi cập nhật trạng thái thẻ trong SQLite: " + ex.getMessage(), ex);
        }
    }

    /** Deletes a virtual card and cascades removal of its security profile while leaving historical logs intact. */
    public synchronized boolean deleteCard(String cardId) {
        if (cardId == null || cardId.isBlank()) {
            return false;
        }
        String key = cardId.trim();
        String sql = "DELETE FROM virtual_cards WHERE card_id = ?";
        try (Connection conn = db.openConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, key);
            int affected = ps.executeUpdate();
            cache.remove(key);
            return affected > 0;
        } catch (SQLException ex) {
            throw new IllegalStateException("Lỗi xóa thẻ ảo khỏi SQLite: " + ex.getMessage(), ex);
        }
    }

    /**
     * Persists PIN and AES/RSA verification flags for a card and updates the live cache.
     */
    public synchronized void updateVerificationFlags(String cardId, boolean pinVerified, boolean cryptoVerified) {
        if (cardId == null || cardId.isBlank()) {
            return;
        }
        String key = cardId.trim();
        String sql = "UPDATE virtual_cards SET pin_verified = ?, crypto_verified = ? WHERE card_id = ?";
        try (Connection conn = db.openConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, pinVerified ? 1 : 0);
            ps.setInt(2, cryptoVerified ? 1 : 0);
            ps.setString(3, key);
            ps.executeUpdate();
            VirtualCard existing = cache.get(key);
            if (existing != null) {
                existing.setPinVerified(pinVerified);
                existing.setCryptoVerified(cryptoVerified);
            }
        } catch (SQLException ex) {
            throw new IllegalStateException("Lỗi cập nhật cờ xác thực thẻ trong SQLite: " + ex.getMessage(), ex);
        }
    }

    public synchronized void savePhotoBlob(String cardId, byte[] jpegBytes) {
        String sql = "UPDATE virtual_cards SET photo_blob = ? WHERE card_id = ?";
        try (Connection conn = db.openConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setBytes(1, jpegBytes);
            ps.setString(2, cardId);
            ps.executeUpdate();
        } catch (SQLException ex) {
            throw new IllegalStateException("Lỗi lưu ảnh BLOB vào SQLite: " + ex.getMessage(), ex);
        }
    }

    public synchronized Optional<byte[]> loadPhotoBlob(String cardId) {
        String sql = "SELECT photo_blob FROM virtual_cards WHERE card_id = ?";
        try (Connection conn = db.openConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, cardId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    byte[] data = rs.getBytes("photo_blob");
                    if (data != null && data.length > 0) {
                        return Optional.of(data);
                    }
                }
                return Optional.empty();
            }
        } catch (SQLException ex) {
            throw new IllegalStateException("Lỗi đọc ảnh BLOB từ SQLite: " + ex.getMessage(), ex);
        }
    }

    @Override
    public synchronized Optional<VirtualCard> findByCardId(String cardId) {
        if (cardId == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(cache.get(cardId.trim()));
    }

    @Override
    public synchronized Optional<VirtualCard> findByEmployeeId(String employeeId) {
        if (employeeId == null) {
            return Optional.empty();
        }
        String key = employeeId.trim();
        for (VirtualCard vc : cache.values()) {
            if (key.equals(vc.getEmployeeId())) {
                return Optional.of(vc);
            }
        }
        return Optional.empty();
    }

    @Override
    public synchronized List<VirtualCard> findAll() {
        return new ArrayList<>(cache.values());
    }

    @Override
    public synchronized boolean isPinVerified(String cardId) {
        return findByCardId(cardId).map(VirtualCard::isPinVerified).orElse(false);
    }

    @Override
    public synchronized boolean isCryptoVerified(String cardId) {
        return findByCardId(cardId).map(VirtualCard::isCryptoVerified).orElse(false);
    }
}
