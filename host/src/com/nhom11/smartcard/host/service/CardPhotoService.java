package com.nhom11.smartcard.host.service;

import com.nhom11.smartcard.host.db.SqliteVirtualCardProvider;
import com.nhom11.smartcard.host.model.CardStatus;
import com.nhom11.smartcard.host.model.VirtualCard;
import com.nhom11.smartcard.host.provider.ApduSimulatorCardGateway;
import com.nhom11.smartcard.host.provider.CardGateway;
import com.nhom11.smartcard.host.provider.PhotoTransfer;
import com.nhom11.smartcard.host.provider.VirtualCardProvider;
import java.awt.Image;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Objects;
import java.util.Optional;
import javax.imageio.ImageIO;
import javax.swing.ImageIcon;

/**
 * Reusable photo storage service (max 16 KiB JPEG) for US05 (employee profile) and US07 (card management).
 * Syncs chip-first when jcsl is connected, and persists atomically under host/data/photos/ for virtual cards.
 * Note: Photo bytes are unencrypted; AES wrapping belongs to US09.
 */
public final class CardPhotoService {

    /** Optional hook for syncing prepared photo bytes to a chip before saving on host. */
    @FunctionalInterface
    public interface PhotoSyncHook {
        void syncWrite(String cardId, byte[] jpegBytes) throws IOException;
    }

    private final Path photoDir;
    private final SqliteVirtualCardProvider sqliteCards;
    private final VirtualCardProvider cards;
    private final Runnable requireAdmin;
    private final ApduSimulatorCardGateway simulatorGateway;

    public CardPhotoService(Path photoDir, VirtualCardProvider cards, Runnable requireAdmin) {
        this(photoDir, cards, requireAdmin, null);
    }

    public CardPhotoService(
            Path photoDir,
            VirtualCardProvider cards,
            Runnable requireAdmin,
            ApduSimulatorCardGateway simulatorGateway) {
        this.photoDir = Objects.requireNonNull(photoDir, "photoDir").toAbsolutePath();
        this.sqliteCards = null;
        this.cards = Objects.requireNonNull(cards, "cards");
        this.requireAdmin = Objects.requireNonNull(requireAdmin, "requireAdmin");
        this.simulatorGateway = simulatorGateway;
    }

    /** SQLite-backed photo service storing <= 16 KiB JPEG bytes in virtual_cards.photo_blob. */
    public CardPhotoService(
            SqliteVirtualCardProvider sqliteCards,
            Runnable requireAdmin,
            ApduSimulatorCardGateway simulatorGateway) {
        this.photoDir = null;
        this.sqliteCards = Objects.requireNonNull(sqliteCards, "sqliteCards");
        this.cards = sqliteCards;
        this.requireAdmin = Objects.requireNonNull(requireAdmin, "requireAdmin");
        this.simulatorGateway = simulatorGateway;
    }

    /** Compresses an image file into <= 16 KiB JPEG and saves it to the target card (chip + host). */
    public synchronized byte[] prepareAndSave(String cardId, Path imageFile) throws IOException {
        requireAdmin.run();
        VirtualCard card = requireWritableCard(cardId);
        byte[] jpegBytes = PhotoPreparation.prepare(imageFile);
        return savePreparedPhoto(card.getCardId(), jpegBytes);
    }

    /** Saves an already-prepared <= 16 KiB JPEG payload using the configured jcsl gateway (if connected). */
    public synchronized byte[] savePreparedPhoto(String cardId, byte[] jpegBytes) throws IOException {
        PhotoSyncHook syncHook = null;
        if (simulatorGateway != null && simulatorGateway.isConnected()) {
            syncHook = (id, data) -> {
                CardGateway.CardGatewayResult res = simulatorGateway.writeCardPhoto(id, data);
                if (!res.isSuccess()) {
                    throw new IllegalStateException("Không thể ghi ảnh xuống jcsl: " + res.getMessage());
                }
            };
        }
        return savePreparedPhoto(cardId, jpegBytes, syncHook);
    }

    /** Saves an already-prepared <= 16 KiB JPEG payload with an explicit chip sync hook (chip-first). */
    public synchronized byte[] savePreparedPhoto(String cardId, byte[] jpegBytes, PhotoSyncHook syncHook)
            throws IOException {
        requireAdmin.run();
        VirtualCard card = requireWritableCard(cardId);
        if (jpegBytes == null || jpegBytes.length < 1 || jpegBytes.length > PhotoTransfer.MAX_SIZE) {
            throw new IllegalArgumentException("Ảnh đã nén phải có dung lượng từ 1 đến " + PhotoTransfer.MAX_SIZE + " byte.");
        }
        if (syncHook != null) {
            syncHook.syncWrite(card.getCardId(), jpegBytes);
        }
        persistFile(card.getCardId(), jpegBytes);
        return jpegBytes.clone();
    }

    /**
     * Loads the photo for {@code cardId}.
     * When jcsl is connected, reads directly from the chip; otherwise reads from the host virtual store.
     */
    public synchronized Optional<byte[]> loadPhoto(String cardId) throws IOException {
        if (cardId == null || cardId.isBlank()) {
            return Optional.empty();
        }
        String normalized = cardId.trim();
        if (simulatorGateway != null && simulatorGateway.isConnected()) {
            Optional<byte[]> chipPhoto = simulatorGateway.readCardPhoto(normalized);
            if (chipPhoto.isPresent()) {
                persistFile(normalized, chipPhoto.get());
            }
            return chipPhoto;
        }
        return loadHostPhoto(normalized);
    }

    /** Reads the photo stored locally on host (SQLite BLOB or file store, without querying jcsl). */
    public synchronized Optional<byte[]> loadHostPhoto(String cardId) throws IOException {
        if (cardId == null || cardId.isBlank()) {
            return Optional.empty();
        }
        String normalized = cardId.trim();
        if (sqliteCards != null) {
            return sqliteCards.loadPhotoBlob(normalized);
        }
        Path file = resolvePhotoFile(normalized);
        if (Files.notExists(file)) {
            return Optional.empty();
        }
        long size = Files.size(file);
        if (size < 1 || size > PhotoTransfer.MAX_SIZE) {
            throw new IOException("File ảnh trên host vượt giới hạn 16 KiB hoặc rỗng: " + file);
        }
        return Optional.of(Files.readAllBytes(file));
    }

    /** Finds the preferred virtual card ID linked to an employee (ACTIVE > LOCKED > REVOKED). */
    public Optional<String> findCardIdForEmployee(String employeeId) {
        if (employeeId == null || employeeId.isBlank()) {
            return Optional.empty();
        }
        String target = employeeId.trim();
        String lockedFallback = null;
        String revokedFallback = null;
        for (VirtualCard card : cards.findAll()) {
            if (!target.equals(card.getEmployeeId())) {
                continue;
            }
            if (card.getStatus() == CardStatus.ACTIVE) {
                return Optional.of(card.getCardId());
            }
            if (card.getStatus() == CardStatus.LOCKED && lockedFallback == null) {
                lockedFallback = card.getCardId();
            } else if (revokedFallback == null) {
                revokedFallback = card.getCardId();
            }
        }
        return Optional.ofNullable(lockedFallback != null ? lockedFallback : revokedFallback);
    }

    /** Decodes JPEG bytes into a proportionally scaled Swing {@link ImageIcon}. */
    public static ImageIcon toPreviewIcon(byte[] jpegBytes, int maxWidth, int maxHeight) throws IOException {
        if (jpegBytes == null || jpegBytes.length == 0) {
            return null;
        }
        BufferedImage img = ImageIO.read(new ByteArrayInputStream(jpegBytes));
        if (img == null) {
            throw new IOException("Không giải mã được dữ liệu ảnh JPEG.");
        }
        double scale = Math.min((double) maxWidth / img.getWidth(), (double) maxHeight / img.getHeight());
        scale = Math.min(1.0, Math.max(0.05, scale));
        int w = Math.max(1, (int) Math.round(img.getWidth() * scale));
        int h = Math.max(1, (int) Math.round(img.getHeight() * scale));
        Image scaled = img.getScaledInstance(w, h, Image.SCALE_SMOOTH);
        return new ImageIcon(scaled);
    }

    private VirtualCard requireWritableCard(String cardId) {
        if (cardId == null || cardId.isBlank()) {
            throw new IllegalArgumentException("Chưa chọn mã thẻ.");
        }
        VirtualCard card = cards.findByCardId(cardId.trim())
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy thẻ: " + cardId));
        if (card.getStatus() == CardStatus.REVOKED) {
            throw new IllegalArgumentException("Thẻ đã thu hồi không thể ghi ảnh.");
        }
        return card;
    }

    private Path resolvePhotoFile(String cardId) {
        String safe = cardId.replaceAll("[^A-Za-z0-9_.-]", "_");
        return photoDir.resolve(safe + ".jpg");
    }

    private void persistFile(String cardId, byte[] bytes) throws IOException {
        if (sqliteCards != null) {
            sqliteCards.savePhotoBlob(cardId, bytes);
            return;
        }
        Files.createDirectories(photoDir);
        Path target = resolvePhotoFile(cardId);
        Path tmp = Files.createTempFile(photoDir, "photo-", ".tmp");
        try {
            Files.write(tmp, bytes);
            try {
                Files.move(tmp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException ex) {
                Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(tmp);
        }
    }
}
