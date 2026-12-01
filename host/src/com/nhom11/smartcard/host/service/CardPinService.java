package com.nhom11.smartcard.host.service;

import com.nhom11.smartcard.host.crypto.AesCardCipher;
import com.nhom11.smartcard.host.db.SqliteCardSecurityRepository;
import com.nhom11.smartcard.host.db.SqliteVirtualCardProvider;
import com.nhom11.smartcard.host.model.CardSecurityProfile;
import com.nhom11.smartcard.host.model.CardStatus;
import com.nhom11.smartcard.host.model.Employee;
import com.nhom11.smartcard.host.model.SecurityOperation;
import com.nhom11.smartcard.host.model.SecurityOutcome;
import com.nhom11.smartcard.host.model.SecurityTestLog;
import com.nhom11.smartcard.host.model.VirtualCard;
import com.nhom11.smartcard.host.provider.ApduSimulatorCardGateway;
import com.nhom11.smartcard.host.provider.CardGateway;
import com.nhom11.smartcard.host.provider.EmployeeProvider;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.Base64;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;

/**
 * Service implementing US08: card PIN verification with 3-retry lockout, PIN change (with KEK re-wrap),
 * admin PIN unblock/reset, and session lock.
 */
public final class CardPinService {

    private final SqliteVirtualCardProvider cardProvider;
    private final SqliteCardSecurityRepository securityRepository;
    private final EmployeeProvider employeeProvider;
    private final ApduSimulatorCardGateway simulatorGateway;
    private final Runnable requireAdmin;

    public CardPinService(
            SqliteVirtualCardProvider cardProvider,
            SqliteCardSecurityRepository securityRepository,
            EmployeeProvider employeeProvider,
            ApduSimulatorCardGateway simulatorGateway,
            Runnable requireAdmin) {
        this.cardProvider = Objects.requireNonNull(cardProvider, "cardProvider");
        this.securityRepository = Objects.requireNonNull(securityRepository, "securityRepository");
        this.employeeProvider = Objects.requireNonNull(employeeProvider, "employeeProvider");
        this.simulatorGateway = simulatorGateway;
        this.requireAdmin = Objects.requireNonNull(requireAdmin, "requireAdmin");
    }

    /**
     * Verifies the cardholder PIN against jcsl (when connected) or the SQLite security profile.
     * Enforces a 3-attempt retry counter and locks PIN verification when attempts reach zero.
     */
    public synchronized PinActionResult verifyPin(String cardId, char[] pinChars) {
        char[] pinCopy = pinChars == null ? null : pinChars.clone();
        try {
            if (cardId == null || cardId.isBlank()) {
                return PinActionResult.failure(CardGateway.SW_WRONG_DATA, 0, false, "Vui lòng chọn thẻ ảo.");
            }
            String id = cardId.trim();
            Optional<VirtualCard> cardOpt = cardProvider.findByCardId(id);
            if (cardOpt.isEmpty()) {
                return PinActionResult.failure(CardGateway.SW_WRONG_DATA, 0, false, "Không tìm thấy thẻ: " + id);
            }
            VirtualCard card = cardOpt.get();
            if (card.getStatus() != CardStatus.ACTIVE) {
                log(id, SecurityOperation.VERIFY_PIN, SecurityOutcome.REJECTED,
                        "Từ chối xác thực PIN vì thẻ đang ở trạng thái " + card.getStatus() + ".");
                return PinActionResult.failure(CardGateway.SW_CARD_LOCKED_OR_REVOKED, 0, true,
                        "Thẻ đang " + card.getStatus() + ", không thể xác thực PIN.");
            }
            if (pinCopy == null || pinCopy.length < 4 || pinCopy.length > 8) {
                return PinActionResult.failure(0x6700, getTriesRemaining(id), isPinLocked(id),
                        "Mã PIN phải gồm từ 4 đến 8 chữ số.");
            }
            for (char c : pinCopy) {
                if (c < '0' || c > '9') {
                    return PinActionResult.failure(CardGateway.SW_WRONG_DATA, getTriesRemaining(id), isPinLocked(id),
                            "Mã PIN chỉ được chứa chữ số (0-9).");
                }
            }

            if (simulatorGateway != null && simulatorGateway.isConnected()) {
                return verifyOnSimulator(card, pinCopy);
            }
            return verifyOnVirtualProfile(card, pinCopy);
        } finally {
            if (pinCopy != null) {
                Arrays.fill(pinCopy, '\0');
            }
            if (pinChars != null) {
                Arrays.fill(pinChars, '\0');
            }
        }
    }

    /**
     * Changes a cardholder PIN after verifying the current PIN, and re-wraps the card's AES DEK
     * under the new PIN-derived KEK so encrypted card data remains intact.
     */
    public synchronized PinActionResult changePin(
            String cardId,
            char[] oldPinChars,
            char[] newPinChars,
            char[] confirmPinChars) {
        char[] oldCopy = oldPinChars == null ? null : oldPinChars.clone();
        char[] newCopy = newPinChars == null ? null : newPinChars.clone();
        char[] confirmCopy = confirmPinChars == null ? null : confirmPinChars.clone();
        byte[] oldKek = null;
        byte[] newKek = null;
        byte[] dek = null;
        byte[] newHash = null;

        try {
            if (cardId == null || cardId.isBlank()) {
                return PinActionResult.failure(CardGateway.SW_WRONG_DATA, 0, false, "Vui lòng chọn thẻ ảo.");
            }
            String id = cardId.trim();
            Optional<VirtualCard> cardOpt = cardProvider.findByCardId(id);
            if (cardOpt.isEmpty()) {
                return PinActionResult.failure(CardGateway.SW_WRONG_DATA, 0, false, "Không tìm thấy thẻ: " + id);
            }
            VirtualCard card = cardOpt.get();
            if (card.getStatus() != CardStatus.ACTIVE) {
                return PinActionResult.failure(CardGateway.SW_CARD_LOCKED_OR_REVOKED, 0, true,
                        "Thẻ đang " + card.getStatus() + ", không thể đổi PIN.");
            }

            try {
                CardIssuanceService.validatePinFormat(newCopy);
            } catch (IllegalArgumentException ex) {
                return PinActionResult.failure(CardGateway.SW_WRONG_DATA, getTriesRemaining(id), isPinLocked(id),
                        ex.getMessage());
            }
            if (confirmCopy == null || !Arrays.equals(newCopy, confirmCopy)) {
                return PinActionResult.failure(CardGateway.SW_WRONG_DATA, getTriesRemaining(id), isPinLocked(id),
                        "Xác nhận mã PIN mới không khớp.");
            }
            if (oldCopy != null && Arrays.equals(oldCopy, newCopy)) {
                return PinActionResult.failure(CardGateway.SW_WRONG_DATA, getTriesRemaining(id), isPinLocked(id),
                        "Mã PIN mới phải khác mã PIN hiện tại.");
            }

            CardSecurityProfile profile = securityRepository.findProfile(id)
                    .orElseThrow(() -> new IllegalStateException("Thẻ " + id + " chưa khởi tạo hồ sơ bảo mật."));
            if (profile.isPinLocked() || profile.getPinTriesRemaining() <= 0) {
                log(id, SecurityOperation.CHANGE_PIN, SecurityOutcome.REJECTED,
                        "Từ chối đổi PIN vì PIN thẻ đã bị khóa.");
                return PinActionResult.failure(CardGateway.SW_CARD_LOCKED_OR_REVOKED, 0, true,
                        "PIN thẻ đang bị khóa do nhập sai quá 3 lần. Liên hệ Quản trị viên để đặt lại PIN.");
            }

            if (oldCopy == null || !matchesPinHash(oldCopy, profile)) {
                int nextTries = Math.max(0, profile.getPinTriesRemaining() - 1);
                boolean locked = nextTries == 0;
                LocalDateTime now = LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS);
                securityRepository.updatePinAttemptState(id, nextTries, locked, now);
                if (locked) {
                    cardProvider.updateVerificationFlags(id, false, false);
                }
                int sw = locked ? CardGateway.SW_CARD_LOCKED_OR_REVOKED : (0x63C0 | (nextTries & 0x0F));
                log(id, SecurityOperation.CHANGE_PIN, SecurityOutcome.REJECTED,
                        "Đổi PIN thất bại do nhập sai PIN cũ (còn " + nextTries + " lần).");
                return PinActionResult.failure(sw, nextTries, locked,
                        locked ? "Sai PIN cũ 3 lần — PIN thẻ đã bị khóa."
                                : "PIN hiện tại không đúng. Còn " + nextTries + " lần thử.");
            }

            // Re-wrap DEK under new PIN KEK. If jcsl is connected, change PIN on chip first.
            if (simulatorGateway != null && simulatorGateway.isConnected()) {
                CardGateway.CardGatewayResult chipRes = simulatorGateway.changePin(id, oldCopy, newCopy);
                if (!chipRes.isSuccess()) {
                    log(id, SecurityOperation.CHANGE_PIN, SecurityOutcome.REJECTED,
                            "Chip jcsl từ chối đổi PIN: " + chipRes.getMessage());
                    return PinActionResult.failure(chipRes.getStatusWord(), profile.getPinTriesRemaining(),
                            false, chipRes.getMessage());
                }
            }

            Base64.Decoder dec = Base64.getDecoder();
            Base64.Encoder enc = Base64.getEncoder();
            byte[] oldAesSalt = dec.decode(profile.getAesSaltB64());
            oldKek = AesCardCipher.deriveKekFromPin(oldCopy, oldAesSalt);
            byte[] aad = id.getBytes(StandardCharsets.UTF_8);
            try {
                dek = AesCardCipher.decryptGcm(
                        oldKek,
                        dec.decode(profile.getWrappedDekIvB64()),
                        dec.decode(profile.getWrappedDekB64()),
                        aad);
            } catch (GeneralSecurityException ex) {
                log(id, SecurityOperation.CHANGE_PIN, SecurityOutcome.FORGERY_DETECTED,
                        "Không thể giải bọc DEK khi đổi PIN — dữ liệu khóa bị sai lệch.");
                cardProvider.updateVerificationFlags(id, false, false);
                return PinActionResult.failure(CardGateway.SW_SECURITY_STATUS_NOT_SATISFIED,
                        profile.getPinTriesRemaining(), false,
                        "Lỗi toàn vẹn khóa AES khi đổi PIN. Vui lòng nhờ Quản trị viên đặt lại PIN.");
            }

            byte[] newPinSalt = AesCardCipher.randomBytes(AesCardCipher.SALT_BYTES);
            newHash = AesCardCipher.hashPin(newCopy, newPinSalt);
            byte[] newAesSalt = AesCardCipher.randomBytes(AesCardCipher.SALT_BYTES);
            newKek = AesCardCipher.deriveKekFromPin(newCopy, newAesSalt);
            AesCardCipher.GcmEncrypted rewrappedDek = AesCardCipher.encryptGcm(newKek, dek, aad);
            LocalDateTime now = LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS);

            profile.setPinSaltB64(enc.encodeToString(newPinSalt));
            profile.setPinHashB64(enc.encodeToString(newHash));
            profile.setPinTriesRemaining(CardIssuanceService.DEFAULT_PIN_TRIES);
            profile.setPinLocked(false);
            profile.setAesSaltB64(enc.encodeToString(newAesSalt));
            profile.setWrappedDekIvB64(enc.encodeToString(rewrappedDek.getIv()));
            profile.setWrappedDekB64(enc.encodeToString(rewrappedDek.getCiphertext()));
            profile.setUpdatedAt(now);
            securityRepository.saveProfile(profile);

            // Require fresh verification after PIN change.
            cardProvider.updateVerificationFlags(id, false, false);
            log(id, SecurityOperation.CHANGE_PIN, SecurityOutcome.SUCCESS,
                    "Đổi mã PIN và bọc lại khóa DEK AES thành công (yêu cầu xác thực lại PIN mới).");
            return PinActionResult.success(CardIssuanceService.DEFAULT_PIN_TRIES,
                    "Đổi mã PIN thành công! Vui lòng xác thực lại bằng mã PIN mới.");
        } finally {
            AesCardCipher.zero(oldKek);
            AesCardCipher.zero(newKek);
            AesCardCipher.zero(dek);
            AesCardCipher.zero(newHash);
            if (oldCopy != null) Arrays.fill(oldCopy, '\0');
            if (newCopy != null) Arrays.fill(newCopy, '\0');
            if (confirmCopy != null) Arrays.fill(confirmCopy, '\0');
            if (oldPinChars != null) Arrays.fill(oldPinChars, '\0');
            if (newPinChars != null) Arrays.fill(newPinChars, '\0');
            if (confirmPinChars != null) Arrays.fill(confirmPinChars, '\0');
        }
    }

    /**
     * Unblocks/resets a card PIN (admin only) and refreshes its security profile.
     */
    public synchronized PinActionResult adminResetPin(String cardId, char[] newPinChars) {
        requireAdmin.run();
        char[] pinCopy = newPinChars == null ? null : newPinChars.clone();
        try {
            if (cardId == null || cardId.isBlank()) {
                return PinActionResult.failure(CardGateway.SW_WRONG_DATA, 0, false, "Vui lòng chọn thẻ.");
            }
            String id = cardId.trim();
            VirtualCard card = cardProvider.findByCardId(id)
                    .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy thẻ: " + id));
            if (card.getStatus() == CardStatus.REVOKED) {
                return PinActionResult.failure(CardGateway.SW_CARD_LOCKED_OR_REVOKED, 0, true,
                        "Thẻ đã thu hồi (REVOKED) không thể đặt lại PIN.");
            }
            CardIssuanceService.validatePinFormat(pinCopy);

            if (simulatorGateway != null && simulatorGateway.isConnected()) {
                CardGateway.CardGatewayResult chipRes = simulatorGateway.unblockPin(id, pinCopy);
                if (!chipRes.isSuccess()) {
                    log(id, SecurityOperation.UNBLOCK_PIN, SecurityOutcome.REJECTED,
                            "Chip jcsl từ chối đặt lại PIN: " + chipRes.getMessage());
                    return PinActionResult.failure(chipRes.getStatusWord(), 0, true, chipRes.getMessage());
                }
            }

            Employee emp = employeeProvider.findById(card.getEmployeeId())
                    .orElse(new Employee(card.getEmployeeId(), "Nhan vien " + card.getEmployeeId(),
                            "Mac dinh", "Nhan vien", true));
            LocalDateTime now = LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS);
            CardSecurityProfile refreshed = CardIssuanceService.buildFreshSecurityProfile(
                    id, emp, card.getIssuedAt(), pinCopy, now);
            securityRepository.saveProfile(refreshed);
            cardProvider.updateVerificationFlags(id, false, false);
            log(id, SecurityOperation.UNBLOCK_PIN, SecurityOutcome.SUCCESS,
                    "Quản trị viên đã mở khóa và đặt lại mã PIN mới cho thẻ.");
            return PinActionResult.success(CardIssuanceService.DEFAULT_PIN_TRIES,
                    "Đã mở khóa và đặt lại PIN mới cho thẻ " + id + ".");
        } finally {
            if (pinCopy != null) Arrays.fill(pinCopy, '\0');
            if (newPinChars != null) Arrays.fill(newPinChars, '\0');
        }
    }

    /** Clears PIN and crypto session verification flags for the given card. */
    public synchronized void lockSession(String cardId) {
        if (cardId == null || cardId.isBlank()) {
            return;
        }
        String id = cardId.trim();
        cardProvider.updateVerificationFlags(id, false, false);
        if (simulatorGateway != null) {
            simulatorGateway.clearCachedPin(id);
        }
        log(id, SecurityOperation.VERIFY_PIN, SecurityOutcome.SUCCESS, "Đã khóa phiên xác thực thẻ (reset PIN/Crypto).");
    }

    public int getTriesRemaining(String cardId) {
        return securityRepository.findProfile(cardId)
                .map(CardSecurityProfile::getPinTriesRemaining)
                .orElse(CardIssuanceService.DEFAULT_PIN_TRIES);
    }

    public boolean isPinLocked(String cardId) {
        return securityRepository.findProfile(cardId)
                .map(CardSecurityProfile::isPinLocked)
                .orElse(false);
    }

    private PinActionResult verifyOnVirtualProfile(VirtualCard card, char[] pinChars) {
        String id = card.getCardId();
        CardSecurityProfile profile = securityRepository.findProfile(id)
                .orElseThrow(() -> new IllegalStateException("Thẻ " + id + " chưa khởi tạo hồ sơ PIN."));
        if (profile.isPinLocked() || profile.getPinTriesRemaining() <= 0) {
            cardProvider.updateVerificationFlags(id, false, false);
            log(id, SecurityOperation.VERIFY_PIN, SecurityOutcome.REJECTED,
                    "Từ chối xác thực vì PIN thẻ đã bị khóa (0 lần thử còn lại).");
            return PinActionResult.failure(CardGateway.SW_CARD_LOCKED_OR_REVOKED, 0, true,
                    "PIN thẻ đã bị khóa do nhập sai 3 lần. Liên hệ Quản trị viên để đặt lại PIN.");
        }

        LocalDateTime now = LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS);
        if (!matchesPinHash(pinChars, profile)) {
            int remaining = Math.max(0, profile.getPinTriesRemaining() - 1);
            boolean locked = remaining == 0;
            securityRepository.updatePinAttemptState(id, remaining, locked, now);
            cardProvider.updateVerificationFlags(id, false, false);
            int sw = locked ? CardGateway.SW_CARD_LOCKED_OR_REVOKED : (0x63C0 | (remaining & 0x0F));
            String msg = locked
                    ? "Sai mã PIN lần thứ 3! PIN thẻ đã bị khóa (SW=0x6983)."
                    : "Sai mã PIN! Còn " + remaining + " lần thử (SW=0x"
                            + String.format(Locale.ROOT, "%04X", sw) + ").";
            log(id, SecurityOperation.VERIFY_PIN, SecurityOutcome.REJECTED, msg);
            return PinActionResult.failure(sw, remaining, locked, msg);
        }

        securityRepository.updatePinAttemptState(id, CardIssuanceService.DEFAULT_PIN_TRIES, false, now);
        cardProvider.updateVerificationFlags(id, true, card.isCryptoVerified());
        log(id, SecurityOperation.VERIFY_PIN, SecurityOutcome.SUCCESS,
                "Xác thực mã PIN thành công (SW=0x9000).");
        return PinActionResult.success(CardIssuanceService.DEFAULT_PIN_TRIES,
                "Xác thực mã PIN thành công cho thẻ " + id + " (SW=0x9000).");
    }

    private PinActionResult verifyOnSimulator(VirtualCard card, char[] pinChars) {
        String id = card.getCardId();
        CardGateway.CardGatewayResult chipRes = simulatorGateway.verifyPin(id, pinChars);
        LocalDateTime now = LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS);
        int sw = chipRes.getStatusWord();

        if (chipRes.isSuccess()) {
            if (securityRepository.findProfile(id).isPresent()) {
                securityRepository.updatePinAttemptState(id, CardIssuanceService.DEFAULT_PIN_TRIES, false, now);
            }
            cardProvider.updateVerificationFlags(id, true, card.isCryptoVerified());
            log(id, SecurityOperation.VERIFY_PIN, SecurityOutcome.SUCCESS,
                    "Xác thực PIN trên Simulator jcsl thành công (SW=0x9000).");
            return PinActionResult.success(CardIssuanceService.DEFAULT_PIN_TRIES, chipRes.getMessage());
        }

        int remaining = (sw & 0xFFF0) == 0x63C0 ? (sw & 0x000F) : 0;
        boolean locked = sw == CardGateway.SW_CARD_LOCKED_OR_REVOKED || remaining == 0;
        if (securityRepository.findProfile(id).isPresent()) {
            securityRepository.updatePinAttemptState(id, remaining, locked, now);
        }
        cardProvider.updateVerificationFlags(id, false, false);
        log(id, SecurityOperation.VERIFY_PIN, SecurityOutcome.REJECTED,
                "Simulator jcsl từ chối PIN: " + chipRes.getMessage());
        return PinActionResult.failure(sw, remaining, locked, chipRes.getMessage());
    }

    private static boolean matchesPinHash(char[] pinChars, CardSecurityProfile profile) {
        byte[] salt = Base64.getDecoder().decode(profile.getPinSaltB64());
        byte[] expected = Base64.getDecoder().decode(profile.getPinHashB64());
        byte[] actual = AesCardCipher.hashPin(pinChars, salt);
        try {
            return AesCardCipher.constantTimeEquals(expected, actual);
        } finally {
            AesCardCipher.zero(actual);
        }
    }

    private void log(String cardId, SecurityOperation op, SecurityOutcome outcome, String detail) {
        securityRepository.recordLog(cardId, op, outcome, detail);
    }

    /** Immutable result for PIN verification, change, and reset actions. */
    public static final class PinActionResult {
        private final boolean success;
        private final int statusWord;
        private final int triesRemaining;
        private final boolean pinLocked;
        private final String message;

        private PinActionResult(boolean success, int statusWord, int triesRemaining, boolean pinLocked, String message) {
            this.success = success;
            this.statusWord = statusWord;
            this.triesRemaining = triesRemaining;
            this.pinLocked = pinLocked;
            this.message = message;
        }

        public static PinActionResult success(int triesRemaining, String message) {
            return new PinActionResult(true, CardGateway.SW_NO_ERROR, triesRemaining, false, message);
        }

        public static PinActionResult failure(int statusWord, int triesRemaining, boolean pinLocked, String message) {
            return new PinActionResult(false, statusWord, triesRemaining, pinLocked, message);
        }

        public boolean isSuccess() {
            return success;
        }

        public int getStatusWord() {
            return statusWord;
        }

        public int getTriesRemaining() {
            return triesRemaining;
        }

        public boolean isPinLocked() {
            return pinLocked;
        }

        public String getMessage() {
            return message;
        }
    }
}
