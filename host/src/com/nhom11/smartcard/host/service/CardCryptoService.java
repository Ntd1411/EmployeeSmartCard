package com.nhom11.smartcard.host.service;

import com.nhom11.smartcard.host.crypto.AesCardCipher;
import com.nhom11.smartcard.host.crypto.RsaCardAuthenticator;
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
import java.security.KeyPair;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;

/**
 * Service implementing US09: simulated AES-GCM card payload verification, RSA-2048 challenge-response,
 * employee profile resynchronization, and tamper/forgery detection scenarios.
 */
public final class CardCryptoService {

    private final SqliteVirtualCardProvider cardProvider;
    private final SqliteCardSecurityRepository securityRepository;
    private final EmployeeProvider employeeProvider;
    private final ApduSimulatorCardGateway simulatorGateway;
    private final Runnable requireAdmin;

    public CardCryptoService(
            SqliteVirtualCardProvider cardProvider,
            SqliteCardSecurityRepository securityRepository,
            EmployeeProvider employeeProvider,
            Runnable requireAdmin) {
        this(cardProvider, securityRepository, employeeProvider, null, requireAdmin);
    }

    public CardCryptoService(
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

    /** Returns non-sensitive cryptographic metadata for UI inspection. */
    public Optional<CryptoInspectionView> inspectCard(String cardId) {
        if (cardId == null || cardId.isBlank()) {
            return Optional.empty();
        }
        Optional<VirtualCard> cardOpt = cardProvider.findByCardId(cardId.trim());
        Optional<CardSecurityProfile> profOpt = securityRepository.findProfile(cardId.trim());
        if (cardOpt.isEmpty() || profOpt.isEmpty()) {
            return Optional.empty();
        }
        VirtualCard card = cardOpt.get();
        CardSecurityProfile prof = profOpt.get();
        return Optional.of(new CryptoInspectionView(
                card.getCardId(),
                card.getStatus(),
                card.isPinVerified(),
                card.isCryptoVerified(),
                RsaCardAuthenticator.publicKeyFingerprint(prof.getRsaPublicKeyB64()),
                abbreviate(prof.getRsaPublicKeyB64(), 36),
                prof.getProfileIvB64(),
                abbreviate(prof.getEncryptedProfileB64(), 44),
                prof.getUpdatedAt()));
    }

    /**
     * Performs full two-layer verification:
     * (1) unwraps DEK using PIN-derived KEK and decrypts AES-GCM card payload with AAD=cardId;
     * (2) signs a fresh 32-byte challenge nonce with card RSA private key and verifies using registered public key.
     */
    public synchronized CryptoVerificationResult verifyCardSecurity(String cardId, char[] pinChars) {
        char[] pinCopy = pinChars == null ? null : pinChars.clone();
        byte[] kek = null;
        byte[] dek = null;
        byte[] privBytes = null;
        byte[] pinCheckHash = null;

        try {
            if (cardId == null || cardId.isBlank()) {
                return CryptoVerificationResult.rejected(null, "Vui lòng chọn thẻ ảo.");
            }
            String id = cardId.trim();
            Optional<VirtualCard> cardOpt = cardProvider.findByCardId(id);
            if (cardOpt.isEmpty()) {
                return CryptoVerificationResult.rejected(id, "Không tìm thấy thẻ: " + id);
            }
            VirtualCard card = cardOpt.get();
            if (card.getStatus() != CardStatus.ACTIVE) {
                return CryptoVerificationResult.rejected(id,
                        "Thẻ đang ở trạng thái " + card.getStatus() + ", không thể xác minh bảo mật.");
            }
            if (!card.isPinVerified()) {
                return CryptoVerificationResult.rejected(id,
                        "Thẻ chưa xác thực mã PIN (US08). Vui lòng xác thực PIN trước khi kiểm tra AES/RSA.");
            }
            if (pinCopy == null || pinCopy.length < 4 || pinCopy.length > 8) {
                return CryptoVerificationResult.rejected(id, "Vui lòng nhập mã PIN thẻ (4-8 chữ số) để mở khóa AES/RSA.");
            }

            CardSecurityProfile profile = securityRepository.findProfile(id)
                    .orElseThrow(() -> new IllegalStateException("Thẻ " + id + " chưa khởi tạo hồ sơ bảo mật."));
            if (profile.isPinLocked()) {
                return CryptoVerificationResult.rejected(id, "PIN thẻ đang bị khóa.");
            }

            Base64.Decoder dec = Base64.getDecoder();
            pinCheckHash = AesCardCipher.hashPin(pinCopy, dec.decode(profile.getPinSaltB64()));
            if (!AesCardCipher.constantTimeEquals(dec.decode(profile.getPinHashB64()), pinCheckHash)) {
                securityRepository.recordLog(id, SecurityOperation.AES_VERIFY, SecurityOutcome.REJECTED,
                        "Nhập sai mã PIN khi mở khóa lớp bảo mật AES/RSA.");
                return CryptoVerificationResult.rejected(id, "Mã PIN nhập vào không đúng với thẻ " + id + ".");
            }

            byte[] aad = id.getBytes(StandardCharsets.UTF_8);
            kek = AesCardCipher.deriveKekFromPin(pinCopy, dec.decode(profile.getAesSaltB64()));
            try {
                dek = AesCardCipher.decryptGcm(
                        kek,
                        dec.decode(profile.getWrappedDekIvB64()),
                        dec.decode(profile.getWrappedDekB64()),
                        aad);
            } catch (GeneralSecurityException ex) {
                cardProvider.updateVerificationFlags(id, card.isPinVerified(), false);
                securityRepository.recordLog(id, SecurityOperation.AES_VERIFY, SecurityOutcome.FORGERY_DETECTED,
                        "Giải bọc khóa DEK AES thất bại — phát hiện chỉnh sửa dữ liệu khóa.");
                return CryptoVerificationResult.forgery(id,
                        "PHÁT HIỆN GIẢ MẠO: Khóa bọc AES (DEK) bị sai lệch toàn vẹn!");
            }

            AesCardCipher.CardProfilePayload decoded;
            byte[] plainProfile;
            try {
                plainProfile = AesCardCipher.decryptGcm(
                        dek,
                        dec.decode(profile.getProfileIvB64()),
                        dec.decode(profile.getEncryptedProfileB64()),
                        aad);
                decoded = AesCardCipher.decodeProfilePayload(plainProfile);
            } catch (GeneralSecurityException | RuntimeException ex) {
                cardProvider.updateVerificationFlags(id, card.isPinVerified(), false);
                securityRepository.recordLog(id, SecurityOperation.AES_VERIFY, SecurityOutcome.FORGERY_DETECTED,
                        "Giải mã AES-GCM hồ sơ thẻ thất bại — phát hiện bản mã bị chỉnh sửa hoặc tráo đổi.");
                return CryptoVerificationResult.forgery(id,
                        "PHÁT HIỆN GIẢ MẠO: Bản mã dữ liệu AES trên thẻ bị chỉnh sửa hoặc không thuộc thẻ " + id + "!");
            }

            if (!id.equals(decoded.getCardId()) || !card.getEmployeeId().equals(decoded.getEmployeeId())) {
                cardProvider.updateVerificationFlags(id, card.isPinVerified(), false);
                securityRepository.recordLog(id, SecurityOperation.AES_VERIFY, SecurityOutcome.FORGERY_DETECTED,
                        "Dữ liệu giải mã AES không khớp định danh thẻ/nhân viên gốc.");
                return CryptoVerificationResult.forgery(id,
                        "PHÁT HIỆN GIẢ MẠO: Định danh giải mã AES không khớp thẻ " + id + "!");
            }

            boolean readFromChip = false;
            boolean verifiedOnChip = false;
            int chipPlainLen = 0;
            String chipCiphertextPreview = "-";
            if (simulatorGateway != null && simulatorGateway.isConnected()) {
                CardGateway.CardGatewayResult chipPinRes = simulatorGateway.verifyPin(id, pinCopy);
                if (!chipPinRes.isSuccess()) {
                    return CryptoVerificationResult.rejected(id, chipPinRes.getMessage());
                }
                Optional<byte[]> chipPlainOpt;
                try {
                    chipPlainOpt = simulatorGateway.readChipDecryptedProfile(id);
                    if (chipPlainOpt.isEmpty() && plainProfile.length <= ApduSimulatorCardGateway.CHIP_PROFILE_PLAIN_MAX) {
                        CardGateway.CardGatewayResult pushRes = simulatorGateway.writeChipPlaintextProfile(id, plainProfile);
                        if (!pushRes.isSuccess()) {
                            return CryptoVerificationResult.rejected(id, pushRes.getMessage());
                        }
                        chipPlainOpt = simulatorGateway.readChipDecryptedProfile(id);
                    }
                    Optional<byte[]> rawCtOpt = simulatorGateway.readChipRawCiphertextProfile(id);
                    if (rawCtOpt.isPresent()) {
                        byte[] rawCt = rawCtOpt.get();
                        chipCiphertextPreview = toHexPrefix(rawCt, 20) + " (" + rawCt.length + " bytes AES-CBC trên chip)";
                    }
                } catch (IllegalStateException ex) {
                    return CryptoVerificationResult.rejected(id, ex.getMessage());
                }
                if (chipPlainOpt.isEmpty()) {
                    return CryptoVerificationResult.rejected(id, "Không đọc được hồ sơ AES giải mã từ chip jcsl.");
                }

                byte[] chipPlain = chipPlainOpt.get();
                chipPlainLen = chipPlain.length;
                AesCardCipher.CardProfilePayload chipDecoded;
                try {
                    chipDecoded = AesCardCipher.decodeProfilePayload(chipPlain);
                } catch (RuntimeException ex) {
                    cardProvider.updateVerificationFlags(id, card.isPinVerified(), false);
                    securityRepository.recordLog(id, SecurityOperation.AES_VERIFY, SecurityOutcome.FORGERY_DETECTED,
                            "Giải mã AES-128-CBC trên chip jcsl không hợp lệ.");
                    return CryptoVerificationResult.forgery(id,
                            "PHÁT HIỆN GIẢ MẠO: Dữ liệu giải mã AES trên chip jcsl bị sai lệch!");
                }
                if (!id.equals(chipDecoded.getCardId()) || !card.getEmployeeId().equals(chipDecoded.getEmployeeId())) {
                    cardProvider.updateVerificationFlags(id, card.isPinVerified(), false);
                    securityRepository.recordLog(id, SecurityOperation.AES_VERIFY, SecurityOutcome.FORGERY_DETECTED,
                            "Định danh hồ sơ giải mã từ chip jcsl không khớp thẻ/nhân viên gốc.");
                    return CryptoVerificationResult.forgery(id,
                            "PHÁT HIỆN GIẢ MẠO: Định danh giải mã AES trên chip jcsl không khớp thẻ " + id + "!");
                }
                decoded = chipDecoded;
                readFromChip = true;
            }

            // Check whether US05 employee record changed since last card encryption (sync warning, not forgery).
            boolean outOfSync = false;
            Optional<Employee> empOpt = employeeProvider.findById(card.getEmployeeId());
            if (empOpt.isPresent()) {
                Employee emp = empOpt.get();
                outOfSync = !emp.getFullName().equals(decoded.getFullName())
                        || !emp.getDepartment().equals(decoded.getDepartment())
                        || !emp.getPosition().equals(decoded.getPosition());
            }

            // Layer 2: RSA challenge-response verification (on-chip RSA-1024 when jcsl connected, virtual RSA-2048 fallback)
            byte[] challenge = RsaCardAuthenticator.newChallengeNonce();
            byte[] signature;
            boolean rsaValid;
            String activePubKeyB64 = profile.getRsaPublicKeyB64();
            try {
                if (readFromChip) {
                    Optional<PublicKey> chipPubOpt = simulatorGateway.readRsaPublicKey(id);
                    if (chipPubOpt.isEmpty()) {
                        CardGateway.CardGatewayResult genRes = simulatorGateway.generateRsaKeyPair(id);
                        if (!genRes.isSuccess()) {
                            return CryptoVerificationResult.rejected(id, genRes.getMessage());
                        }
                        chipPubOpt = simulatorGateway.readRsaPublicKey(id);
                    }
                    PublicKey chipPubKey = chipPubOpt.orElseThrow(() ->
                            new IllegalStateException("Không đọc được RSA Public Key từ chip jcsl."));
                    String chipPubB64 = RsaCardAuthenticator.encodePublicKey(chipPubKey);
                    if (!chipPubB64.equals(activePubKeyB64)) {
                        profile.setRsaPublicKeyB64(chipPubB64);
                        profile.setUpdatedAt(LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS));
                        securityRepository.saveProfile(profile);
                        activePubKeyB64 = chipPubB64;
                    }
                    signature = simulatorGateway.signChallengeOnChip(id, challenge);
                    rsaValid = RsaCardAuthenticator.verifyChallenge(chipPubKey, challenge, signature);
                    verifiedOnChip = true;
                } else {
                    privBytes = AesCardCipher.decryptGcm(
                            dek,
                            dec.decode(profile.getRsaPrivateKeyIvB64()),
                            dec.decode(profile.getRsaPrivateKeyWrappedB64()),
                            aad);
                    PrivateKey privateKey = RsaCardAuthenticator.decodePrivateKey(privBytes);
                    PublicKey publicKey = RsaCardAuthenticator.decodePublicKey(activePubKeyB64);
                    signature = RsaCardAuthenticator.signChallenge(privateKey, challenge);
                    rsaValid = RsaCardAuthenticator.verifyChallenge(publicKey, challenge, signature);
                }
            } catch (GeneralSecurityException | IllegalStateException ex) {
                cardProvider.updateVerificationFlags(id, card.isPinVerified(), false);
                securityRepository.recordLog(id, SecurityOperation.RSA_CHALLENGE, SecurityOutcome.FORGERY_DETECTED,
                        "Lỗi khóa riêng RSA hoặc chữ ký challenge không hợp lệ.");
                return CryptoVerificationResult.forgery(id,
                        "PHÁT HIỆN GIẢ MẠO: Không thể xác minh chữ ký RSA của thẻ " + id + "!");
            }

            if (!rsaValid) {
                cardProvider.updateVerificationFlags(id, card.isPinVerified(), false);
                securityRepository.recordLog(id, SecurityOperation.RSA_CHALLENGE, SecurityOutcome.FORGERY_DETECTED,
                        "Xác minh chữ ký RSA challenge thất bại — nghi ngờ thẻ giả mạo.");
                return CryptoVerificationResult.forgery(id,
                        "PHÁT HIỆN GIẢ MẠO: Chữ ký RSA không khớp khóa công khai đã đăng ký!");
            }

            cardProvider.updateVerificationFlags(id, true, true);
            String chipNote = verifiedOnChip
                    ? " (trực tiếp trên chip jcsl: AES-128-CBC " + chipPlainLen + "B + RSA-1024)"
                    : "";
            String msg = outOfSync
                    ? "Xác minh AES & RSA thành công" + chipNote
                            + "! Lưu ý: Hồ sơ nhân sự (US05) mới hơn dữ liệu trên thẻ, nên đồng bộ lại."
                    : "Xác minh AES & RSA thành công" + chipNote
                            + "! Dữ liệu nguyên vẹn và thẻ xác thực hợp lệ.";
            securityRepository.recordLog(id, SecurityOperation.RSA_CHALLENGE, SecurityOutcome.SUCCESS,
                    "Xác minh toàn vẹn AES" + chipNote + " và Challenge-Response RSA thành công.");
            return CryptoVerificationResult.success(
                    id,
                    decoded,
                    outOfSync,
                    verifiedOnChip,
                    chipCiphertextPreview,
                    RsaCardAuthenticator.publicKeyFingerprint(activePubKeyB64),
                    toHexPrefix(challenge, 8),
                    toHexPrefix(signature, 12),
                    msg);
        } finally {
            AesCardCipher.zero(kek);
            AesCardCipher.zero(dek);
            AesCardCipher.zero(privBytes);
            AesCardCipher.zero(pinCheckHash);
            if (pinCopy != null) Arrays.fill(pinCopy, '\0');
            if (pinChars != null) Arrays.fill(pinChars, '\0');
        }
    }

    /**
     * Re-encrypts the card's AES-GCM identity payload with the latest employee profile from {@link EmployeeProvider}
     * (used after US05 updates or to restore a card after a tamper simulation).
     */
    public synchronized CryptoVerificationResult syncCardProfileWithEmployee(String cardId, char[] pinChars) {
        requireAdmin.run();
        char[] pinCopy = pinChars == null ? null : pinChars.clone();
        byte[] kek = null;
        byte[] dek = null;
        byte[] pinCheckHash = null;

        try {
            if (cardId == null || cardId.isBlank()) {
                return CryptoVerificationResult.rejected(null, "Vui lòng chọn thẻ.");
            }
            String id = cardId.trim();
            VirtualCard card = cardProvider.findByCardId(id)
                    .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy thẻ: " + id));
            if (card.getStatus() == CardStatus.REVOKED) {
                return CryptoVerificationResult.rejected(id, "Thẻ đã thu hồi không thể cập nhật dữ liệu.");
            }
            Employee emp = employeeProvider.findById(card.getEmployeeId())
                    .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy nhân viên gắn với thẻ."));
            CardSecurityProfile profile = securityRepository.findProfile(id)
                    .orElseThrow(() -> new IllegalStateException("Thẻ chưa khởi tạo hồ sơ bảo mật."));
            if (pinCopy == null || pinCopy.length < 4 || pinCopy.length > 8) {
                return CryptoVerificationResult.rejected(id, "Cần nhập mã PIN hợp lệ của thẻ để đồng bộ bản mã AES.");
            }

            Base64.Decoder dec = Base64.getDecoder();
            Base64.Encoder enc = Base64.getEncoder();
            pinCheckHash = AesCardCipher.hashPin(pinCopy, dec.decode(profile.getPinSaltB64()));
            if (!AesCardCipher.constantTimeEquals(dec.decode(profile.getPinHashB64()), pinCheckHash)) {
                return CryptoVerificationResult.rejected(id, "Mã PIN không đúng, từ chối đồng bộ bản mã AES.");
            }

            byte[] aad = id.getBytes(StandardCharsets.UTF_8);
            kek = AesCardCipher.deriveKekFromPin(pinCopy, dec.decode(profile.getAesSaltB64()));
            try {
                dek = AesCardCipher.decryptGcm(
                        kek, dec.decode(profile.getWrappedDekIvB64()), dec.decode(profile.getWrappedDekB64()), aad);
            } catch (GeneralSecurityException ex) {
                return CryptoVerificationResult.forgery(id, "Không giải bọc được DEK để đồng bộ dữ liệu thẻ.");
            }

            byte[] payload = AesCardCipher.encodeProfilePayload(id, emp, card.getIssuedAt());
            AesCardCipher.GcmEncrypted reEncrypted = AesCardCipher.encryptGcm(dek, payload, aad);
            boolean syncedToChip = false;
            if (simulatorGateway != null && simulatorGateway.isConnected()) {
                CardGateway.CardGatewayResult chipPinRes = simulatorGateway.verifyPin(id, pinCopy);
                if (!chipPinRes.isSuccess()) {
                    return CryptoVerificationResult.rejected(id, chipPinRes.getMessage());
                }
                if (payload.length <= ApduSimulatorCardGateway.CHIP_PROFILE_PLAIN_MAX) {
                    CardGateway.CardGatewayResult chipPlainRes = simulatorGateway.writeChipPlaintextProfile(id, payload);
                    if (!chipPlainRes.isSuccess()) {
                        return CryptoVerificationResult.rejected(id, chipPlainRes.getMessage());
                    }
                }
                CardGateway.CardGatewayResult chipWriteRes = simulatorGateway.writeEncryptedProfile(
                        id, reEncrypted.getIv(), reEncrypted.getCiphertext());
                if (!chipWriteRes.isSuccess()) {
                    return CryptoVerificationResult.rejected(id, chipWriteRes.getMessage());
                }
                syncedToChip = true;
            }

            LocalDateTime now = LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS);

            profile.setProfileIvB64(enc.encodeToString(reEncrypted.getIv()));
            profile.setEncryptedProfileB64(enc.encodeToString(reEncrypted.getCiphertext()));
            profile.setUpdatedAt(now);
            securityRepository.saveProfile(profile);

            String syncNote = syncedToChip ? " (đã ghi lên chip jcsl và SQLite)" : "";
            securityRepository.recordLog(id, SecurityOperation.PROFILE_SYNC, SecurityOutcome.SUCCESS,
                    "Đã mã hóa lại và đồng bộ hồ sơ nhân viên " + emp.getEmployeeId() + " lên thẻ bằng AES-GCM" + syncNote + ".");
            return CryptoVerificationResult.success(
                    id,
                    AesCardCipher.decodeProfilePayload(payload),
                    false,
                    RsaCardAuthenticator.publicKeyFingerprint(profile.getRsaPublicKeyB64()),
                    "-",
                    "-",
                    "Đã đồng bộ & mã hóa lại hồ sơ nhân viên lên thẻ " + id + syncNote + ".");
        } finally {
            AesCardCipher.zero(kek);
            AesCardCipher.zero(dek);
            AesCardCipher.zero(pinCheckHash);
            if (pinCopy != null) Arrays.fill(pinCopy, '\0');
            if (pinChars != null) Arrays.fill(pinChars, '\0');
        }
    }

    /**
     * Simulation scenario 1 (US09): signs a challenge with a rogue RSA key pair and confirms host detects the forgery.
     */
    public synchronized CryptoVerificationResult simulateRsaForgeryAttack(String cardId) {
        requireAdmin.run();
        if (cardId == null || cardId.isBlank()) {
            return CryptoVerificationResult.rejected(null, "Vui lòng chọn thẻ để chạy thử nghiệm.");
        }
        String id = cardId.trim();
        VirtualCard card = cardProvider.findByCardId(id)
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy thẻ: " + id));
        CardSecurityProfile profile = securityRepository.findProfile(id)
                .orElseThrow(() -> new IllegalStateException("Thẻ chưa khởi tạo hồ sơ bảo mật."));

        try {
            KeyPair roguePair = RsaCardAuthenticator.generateKeyPair();
            byte[] challenge = RsaCardAuthenticator.newChallengeNonce();
            byte[] rogueSig = RsaCardAuthenticator.signChallenge(roguePair.getPrivate(), challenge);
            PublicKey registeredPub = RsaCardAuthenticator.decodePublicKey(profile.getRsaPublicKeyB64());
            boolean verified = RsaCardAuthenticator.verifyChallenge(registeredPub, challenge, rogueSig);

            if (!verified) {
                cardProvider.updateVerificationFlags(id, card.isPinVerified(), false);
                securityRepository.recordLog(id, SecurityOperation.TAMPER_SIMULATION, SecurityOutcome.FORGERY_DETECTED,
                        "Kịch bản giả mạo RSA: chữ ký từ khóa riêng giả bị từ chối khi đối chiếu Public Key thật.");
                return CryptoVerificationResult.forgery(id,
                        "Kịch bản giả mạo RSA thành công: Phát hiện chữ ký thẻ giả không khớp Public Key (cryptoVerified = false)!");
            }
            return CryptoVerificationResult.rejected(id, "Cảnh báo: Chữ ký giả không bị phát hiện.");
        } catch (GeneralSecurityException ex) {
            cardProvider.updateVerificationFlags(id, card.isPinVerified(), false);
            return CryptoVerificationResult.forgery(id, "Phát hiện lỗi xác minh RSA: " + ex.getMessage());
        }
    }

    /**
     * Simulation scenario 2 (US09): flips 1 bit in the stored AES-GCM ciphertext so subsequent verification fails integrity.
     */
    public synchronized CryptoVerificationResult simulateAesTamperAttack(String cardId) {
        requireAdmin.run();
        if (cardId == null || cardId.isBlank()) {
            return CryptoVerificationResult.rejected(null, "Vui lòng chọn thẻ để chạy thử nghiệm.");
        }
        String id = cardId.trim();
        VirtualCard card = cardProvider.findByCardId(id)
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy thẻ: " + id));
        CardSecurityProfile profile = securityRepository.findProfile(id)
                .orElseThrow(() -> new IllegalStateException("Thẻ chưa khởi tạo hồ sơ bảo mật."));

        byte[] tampered = Base64.getDecoder().decode(profile.getEncryptedProfileB64());
        tampered[0] = (byte) (tampered[0] ^ 0x01);
        profile.setEncryptedProfileB64(Base64.getEncoder().encodeToString(tampered));
        profile.setUpdatedAt(LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS));
        securityRepository.saveProfile(profile);

        if (simulatorGateway != null && simulatorGateway.isConnected()) {
            try {
                simulatorGateway.writeEncryptedProfile(
                        id,
                        Base64.getDecoder().decode(profile.getProfileIvB64()),
                        tampered);
            } catch (Exception ignored) {
                // Chip write requires cached/verified PIN; SQLite tamper still flags verification failure.
            }
        }

        cardProvider.updateVerificationFlags(id, card.isPinVerified(), false);
        securityRepository.recordLog(id, SecurityOperation.TAMPER_SIMULATION, SecurityOutcome.FORGERY_DETECTED,
                "Kịch bản sửa đổi AES: đã đảo 1 bit trong bản mã hồ sơ; xác minh kế tiếp sẽ báo lỗi toàn vẹn.");
        return CryptoVerificationResult.forgery(id,
                "Kịch bản sửa 1 bit bản mã AES đã kích hoạt: thẻ " + id
                        + " bị gắn cryptoVerified = false. Hãy bấm 'Xác minh AES & RSA' hoặc sang US10/US12 để kiểm chứng chặn.");
    }

    /**
     * Simulation scenario 3 (US09): attempts to decrypt another card's AES ciphertext under the target card's DEK & AAD.
     */
    public synchronized CryptoVerificationResult simulateCrossCardSwapAttack(
            String sourceCardId,
            String targetCardId,
            char[] targetPinChars) {
        requireAdmin.run();
        char[] pinCopy = targetPinChars == null ? null : targetPinChars.clone();
        byte[] kek = null;
        byte[] dek = null;
        try {
            if (sourceCardId == null || targetCardId == null || sourceCardId.trim().equals(targetCardId.trim())) {
                return CryptoVerificationResult.rejected(targetCardId, "Chọn 2 thẻ khác nhau để chạy thử nghiệm tráo bản mã.");
            }
            String srcId = sourceCardId.trim();
            String tgtId = targetCardId.trim();
            VirtualCard targetCard = cardProvider.findByCardId(tgtId)
                    .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy thẻ đích: " + tgtId));
            CardSecurityProfile srcProfile = securityRepository.findProfile(srcId)
                    .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy hồ sơ bảo mật thẻ nguồn: " + srcId));
            CardSecurityProfile tgtProfile = securityRepository.findProfile(tgtId)
                    .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy hồ sơ bảo mật thẻ đích: " + tgtId));

            Base64.Decoder dec = Base64.getDecoder();
            byte[] tgtAad = tgtId.getBytes(StandardCharsets.UTF_8);
            kek = AesCardCipher.deriveKekFromPin(pinCopy, dec.decode(tgtProfile.getAesSaltB64()));
            dek = AesCardCipher.decryptGcm(
                    kek, dec.decode(tgtProfile.getWrappedDekIvB64()), dec.decode(tgtProfile.getWrappedDekB64()), tgtAad);

            try {
                AesCardCipher.decryptGcm(
                        dek,
                        dec.decode(srcProfile.getProfileIvB64()),
                        dec.decode(srcProfile.getEncryptedProfileB64()),
                        tgtAad);
                return CryptoVerificationResult.rejected(tgtId, "Cảnh báo: Không phát hiện tráo bản mã.");
            } catch (GeneralSecurityException expected) {
                cardProvider.updateVerificationFlags(tgtId, targetCard.isPinVerified(), false);
                securityRepository.recordLog(tgtId, SecurityOperation.TAMPER_SIMULATION, SecurityOutcome.FORGERY_DETECTED,
                        "Kịch bản tráo thẻ: phát hiện bản mã từ " + srcId + " không khớp DEK/AAD của " + tgtId + ".");
                return CryptoVerificationResult.forgery(tgtId,
                        "Kịch bản tráo dữ liệu thành công: Phát hiện bản mã của " + srcId
                                + " không thuộc thẻ " + tgtId + " (lỗi AEADTag/AAD)!");
            }
        } catch (GeneralSecurityException ex) {
            return CryptoVerificationResult.rejected(targetCardId,
                    "Không mở khóa được DEK thẻ đích để chạy kịch bản tráo thẻ (kiểm tra PIN thẻ đích).");
        } finally {
            AesCardCipher.zero(kek);
            AesCardCipher.zero(dek);
            if (pinCopy != null) Arrays.fill(pinCopy, '\0');
            if (targetPinChars != null) Arrays.fill(targetPinChars, '\0');
        }
    }

    /**
     * Best-effort push of SQLite's AES-GCM encrypted employee profile onto the connected jcsl chip.
     */
    public synchronized boolean pushProfileToChipIfConnected(String cardId, char[] pinChars) {
        if (simulatorGateway == null || !simulatorGateway.isConnected() || cardId == null || cardId.isBlank()) {
            return false;
        }
        String id = cardId.trim();
        Optional<VirtualCard> cardOpt = cardProvider.findByCardId(id);
        Optional<CardSecurityProfile> profOpt = securityRepository.findProfile(id);
        if (cardOpt.isEmpty() || profOpt.isEmpty() || cardOpt.get().getStatus() != CardStatus.ACTIVE) {
            return false;
        }
        char[] pinCopy = pinChars == null ? null : pinChars.clone();
        try {
            if (pinCopy == null || pinCopy.length < 4 || pinCopy.length > 8) {
                return false;
            }
            CardGateway.CardGatewayResult pinRes = simulatorGateway.verifyPin(id, pinCopy);
            if (!pinRes.isSuccess()) {
                return false;
            }
            Base64.Decoder dec = Base64.getDecoder();
            byte[] dek = null;
            byte[] kek = null;
            try {
                byte[] aad = id.getBytes(StandardCharsets.UTF_8);
                kek = AesCardCipher.deriveKekFromPin(pinCopy, dec.decode(profOpt.get().getAesSaltB64()));
                dek = AesCardCipher.decryptGcm(
                        kek, dec.decode(profOpt.get().getWrappedDekIvB64()), dec.decode(profOpt.get().getWrappedDekB64()), aad);
                byte[] plain = AesCardCipher.decryptGcm(
                        dek, dec.decode(profOpt.get().getProfileIvB64()), dec.decode(profOpt.get().getEncryptedProfileB64()), aad);
                if (plain.length <= ApduSimulatorCardGateway.CHIP_PROFILE_PLAIN_MAX) {
                    simulatorGateway.writeChipPlaintextProfile(id, plain);
                }
            } catch (Exception ignored) {
                // Best-effort push of plaintext for on-chip AES encryption.
            } finally {
                AesCardCipher.zero(kek);
                AesCardCipher.zero(dek);
            }
            CardGateway.CardGatewayResult writeRes = simulatorGateway.writeEncryptedProfile(
                    id,
                    dec.decode(profOpt.get().getProfileIvB64()),
                    dec.decode(profOpt.get().getEncryptedProfileB64()));
            return writeRes.isSuccess();
        } finally {
            if (pinCopy != null) {
                Arrays.fill(pinCopy, '\0');
            }
        }
    }

    public List<SecurityTestLog> findLogs(String cardIdOrNull) {
        if (cardIdOrNull == null || cardIdOrNull.isBlank()) {
            return securityRepository.findAllLogs();
        }
        return securityRepository.findLogsByCard(cardIdOrNull);
    }

    private static String abbreviate(String s, int maxLen) {
        if (s == null || s.length() <= maxLen) {
            return s == null ? "-" : s;
        }
        return s.substring(0, maxLen) + "... (" + s.length() + " chars)";
    }

    private static String toHexPrefix(byte[] bytes, int maxBytes) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < Math.min(bytes.length, maxBytes); i++) {
            sb.append(String.format(Locale.ROOT, "%02X", bytes[i] & 0xFF));
        }
        if (bytes.length > maxBytes) {
            sb.append("...");
        }
        return sb.toString();
    }

    /** Non-sensitive cryptographic inspection snapshot for UI display. */
    public static final class CryptoInspectionView {
        private final String cardId;
        private final CardStatus cardStatus;
        private final boolean pinVerified;
        private final boolean cryptoVerified;
        private final String rsaFingerprint;
        private final String rsaPublicKeyPreview;
        private final String profileIvB64;
        private final String encryptedProfilePreview;
        private final LocalDateTime updatedAt;

        public CryptoInspectionView(
                String cardId,
                CardStatus cardStatus,
                boolean pinVerified,
                boolean cryptoVerified,
                String rsaFingerprint,
                String rsaPublicKeyPreview,
                String profileIvB64,
                String encryptedProfilePreview,
                LocalDateTime updatedAt) {
            this.cardId = cardId;
            this.cardStatus = cardStatus;
            this.pinVerified = pinVerified;
            this.cryptoVerified = cryptoVerified;
            this.rsaFingerprint = rsaFingerprint;
            this.rsaPublicKeyPreview = rsaPublicKeyPreview;
            this.profileIvB64 = profileIvB64;
            this.encryptedProfilePreview = encryptedProfilePreview;
            this.updatedAt = updatedAt;
        }

        public String getCardId() {
            return cardId;
        }

        public CardStatus getCardStatus() {
            return cardStatus;
        }

        public boolean isPinVerified() {
            return pinVerified;
        }

        public boolean isCryptoVerified() {
            return cryptoVerified;
        }

        public String getRsaFingerprint() {
            return rsaFingerprint;
        }

        public String getRsaPublicKeyPreview() {
            return rsaPublicKeyPreview;
        }

        public String getProfileIvB64() {
            return profileIvB64;
        }

        public String getEncryptedProfilePreview() {
            return encryptedProfilePreview;
        }

        public LocalDateTime getUpdatedAt() {
            return updatedAt;
        }
    }

    /** Outcome of AES/RSA verification or forgery simulation. */
    public static final class CryptoVerificationResult {
        private final boolean success;
        private final boolean forgeryDetected;
        private final boolean profileOutOfSync;
        private final boolean verifiedOnChip;
        private final String chipCiphertextPreview;
        private final String cardId;
        private final AesCardCipher.CardProfilePayload decryptedPayload;
        private final String rsaFingerprint;
        private final String challengeHex;
        private final String signatureHex;
        private final String message;

        private CryptoVerificationResult(
                boolean success,
                boolean forgeryDetected,
                boolean profileOutOfSync,
                boolean verifiedOnChip,
                String chipCiphertextPreview,
                String cardId,
                AesCardCipher.CardProfilePayload decryptedPayload,
                String rsaFingerprint,
                String challengeHex,
                String signatureHex,
                String message) {
            this.success = success;
            this.forgeryDetected = forgeryDetected;
            this.profileOutOfSync = profileOutOfSync;
            this.verifiedOnChip = verifiedOnChip;
            this.chipCiphertextPreview = chipCiphertextPreview;
            this.cardId = cardId;
            this.decryptedPayload = decryptedPayload;
            this.rsaFingerprint = rsaFingerprint;
            this.challengeHex = challengeHex;
            this.signatureHex = signatureHex;
            this.message = message;
        }

        public static CryptoVerificationResult success(
                String cardId,
                AesCardCipher.CardProfilePayload payload,
                boolean outOfSync,
                String rsaFingerprint,
                String challengeHex,
                String signatureHex,
                String message) {
            return success(cardId, payload, outOfSync, false, "-", rsaFingerprint, challengeHex, signatureHex, message);
        }

        public static CryptoVerificationResult success(
                String cardId,
                AesCardCipher.CardProfilePayload payload,
                boolean outOfSync,
                boolean verifiedOnChip,
                String chipCiphertextPreview,
                String rsaFingerprint,
                String challengeHex,
                String signatureHex,
                String message) {
            return new CryptoVerificationResult(
                    true, false, outOfSync, verifiedOnChip, chipCiphertextPreview,
                    cardId, payload, rsaFingerprint, challengeHex, signatureHex, message);
        }

        public static CryptoVerificationResult forgery(String cardId, String message) {
            return new CryptoVerificationResult(
                    false, true, false, false, "-", cardId, null, "-", "-", "-", message);
        }

        public static CryptoVerificationResult rejected(String cardId, String message) {
            return new CryptoVerificationResult(
                    false, false, false, false, "-", cardId, null, "-", "-", "-", message);
        }

        public boolean isSuccess() {
            return success;
        }

        public boolean isForgeryDetected() {
            return forgeryDetected;
        }

        public boolean isProfileOutOfSync() {
            return profileOutOfSync;
        }

        public boolean isVerifiedOnChip() {
            return verifiedOnChip;
        }

        public String getChipCiphertextPreview() {
            return chipCiphertextPreview;
        }

        public String getCardId() {
            return cardId;
        }

        public AesCardCipher.CardProfilePayload getDecryptedPayload() {
            return decryptedPayload;
        }

        public String getRsaFingerprint() {
            return rsaFingerprint;
        }

        public String getChallengeHex() {
            return challengeHex;
        }

        public String getSignatureHex() {
            return signatureHex;
        }

        public String getMessage() {
            return message;
        }
    }
}
