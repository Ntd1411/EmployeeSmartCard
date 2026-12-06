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
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.security.KeyPair;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Service implementing US07: virtual card issuance, employee linking, and card catalog queries.
 */
public final class CardIssuanceService {

    public static final int DEFAULT_PIN_TRIES = 3;
    private static final Pattern CARD_NUMBER_PATTERN = Pattern.compile("^CARD-(\\d+)$");
    private static final Pattern CUSTOM_CARD_ID_PATTERN = Pattern.compile("^[A-Z0-9][A-Z0-9_-]{2,23}$");

    private final EmployeeProvider employeeProvider;
    private final SqliteVirtualCardProvider cardProvider;
    private final SqliteCardSecurityRepository securityRepository;
    private final CardPhotoService photoService;
    private final ApduSimulatorCardGateway simulatorGateway;
    private final Runnable requireAdmin;

    public CardIssuanceService(
            EmployeeProvider employeeProvider,
            SqliteVirtualCardProvider cardProvider,
            SqliteCardSecurityRepository securityRepository,
            CardPhotoService photoService,
            Runnable requireAdmin) {
        this(employeeProvider, cardProvider, securityRepository, photoService, null, requireAdmin);
    }

    public CardIssuanceService(
            EmployeeProvider employeeProvider,
            SqliteVirtualCardProvider cardProvider,
            SqliteCardSecurityRepository securityRepository,
            CardPhotoService photoService,
            ApduSimulatorCardGateway simulatorGateway,
            Runnable requireAdmin) {
        this.employeeProvider = Objects.requireNonNull(employeeProvider, "employeeProvider");
        this.cardProvider = Objects.requireNonNull(cardProvider, "cardProvider");
        this.securityRepository = Objects.requireNonNull(securityRepository, "securityRepository");
        this.photoService = photoService;
        this.simulatorGateway = simulatorGateway;
        this.requireAdmin = Objects.requireNonNull(requireAdmin, "requireAdmin");
    }

    /**
     * Issues a new simulated virtual card linked to an active employee with an initial PIN,
     * wrapped AES-GCM identity payload, RSA-2048 key pair, and optional <= 16 KiB photo.
     *
     * @param employeeId owner employee ID
     * @param customCardIdOrNull optional explicit card ID (auto-generated as CARD-NNN when blank)
     * @param initialPin initial 4-8 ASCII digit PIN (cleared after issuance)
     * @param optionalPhotoPath optional source image path to compress and store on the card
     * @return newly issued {@link VirtualCard}
     */
    public synchronized VirtualCard issueCard(
            String employeeId,
            String customCardIdOrNull,
            char[] initialPin,
            Path optionalPhotoPath) throws IOException {
        requireAdmin.run();
        char[] pinCopy = initialPin == null ? null : initialPin.clone();
        try {
            if (employeeId == null || employeeId.isBlank()) {
                throw new IllegalArgumentException("Vui lòng chọn nhân viên để gắn thẻ.");
            }
            String empId = employeeId.trim();
            Employee employee = employeeProvider.findById(empId)
                    .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy nhân viên: " + empId));
            if (!employee.isActive()) {
                throw new IllegalArgumentException("Nhân viên " + empId + " đã ngừng làm việc, không thể cấp thẻ mới.");
            }

            for (VirtualCard existing : cardProvider.findAll()) {
                if (empId.equals(existing.getEmployeeId()) && existing.getStatus() != CardStatus.REVOKED) {
                    throw new IllegalArgumentException(
                            "Nhân viên " + empId + " đang có thẻ " + existing.getCardId()
                                    + " (" + existing.getStatus() + "). Chỉ được cấp mới khi thẻ cũ đã thu hồi (REVOKED).");
                }
            }

            validatePinFormat(pinCopy);

            String cardId = resolveCardId(customCardIdOrNull);
            if (cardProvider.findByCardId(cardId).isPresent()) {
                throw new IllegalArgumentException("Mã thẻ đã tồn tại: " + cardId);
            }

            // Prepare photo before writing DB rows so invalid images abort cleanly without partial state.
            byte[] preparedPhoto = null;
            if (optionalPhotoPath != null) {
                preparedPhoto = PhotoPreparation.prepare(optionalPhotoPath);
            }

            LocalDateTime now = LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS);
            VirtualCard card = new VirtualCard(cardId, empId, CardStatus.ACTIVE, false, false, now);
            CardSecurityProfile profile = buildFreshSecurityProfile(cardId, employee, now, pinCopy, now);

            boolean provisionedOnChip = false;
            if (simulatorGateway != null && simulatorGateway.isConnected()) {
                Base64.Decoder dec = Base64.getDecoder();
                byte[] plainPayload = AesCardCipher.encodeProfilePayload(cardId, employee, now);
                CardGateway.CardGatewayResult chipRes = simulatorGateway.provisionNewCard(
                        cardId,
                        pinCopy,
                        dec.decode(profile.getProfileIvB64()),
                        dec.decode(profile.getEncryptedProfileB64()),
                        preparedPhoto,
                        plainPayload);
                if (!chipRes.isSuccess()) {
                    throw new IllegalStateException("Không thể cấp thẻ mới lên chip jcsl: " + chipRes.getMessage());
                }
                simulatorGateway.readRsaPublicKey(cardId).ifPresent(pubKey ->
                        profile.setRsaPublicKeyB64(RsaCardAuthenticator.encodePublicKey(pubKey)));
                provisionedOnChip = true;
            }

            cardProvider.save(card);
            securityRepository.saveProfile(profile);
            if (preparedPhoto != null && photoService != null) {
                photoService.savePreparedPhoto(cardId, preparedPhoto, null);
            }

            String targetNote = provisionedOnChip
                    ? " (đã cài instance AID "
                            + ApduSimulatorCardGateway.formatAidHex(
                                    ApduSimulatorCardGateway.resolveAppletAid(cardId))
                            + " lên chip jcsl + SQLite)."
                    : " (Thẻ ảo nội bộ / SQLite).";
            recordSecurityLog(
                    cardId,
                    SecurityOperation.ISSUE_CARD,
                    SecurityOutcome.SUCCESS,
                    "Cấp thẻ mới gắn nhân viên " + empId + " (" + employee.getFullName() + ")" + targetNote);
            return card;
        } finally {
            if (pinCopy != null) {
                Arrays.fill(pinCopy, '\0');
            }
            if (initialPin != null) {
                Arrays.fill(initialPin, '\0');
            }
        }
    }

    /**
     * Initializes default security profiles (AES-GCM + RSA-2048 + PIN hash) for any existing
     * virtual cards that do not yet have a {@code card_security_profiles} entry.
     *
     * @param defaultPinChars default demo PIN applied to uninitialized seed cards
     * @return number of profiles created
     */
    public synchronized int ensureSeedSecurityProfiles(char[] defaultPinChars) {
        char[] pinCopy = defaultPinChars == null ? null : defaultPinChars.clone();
        try {
            validatePinFormat(pinCopy);
            int created = 0;
            LocalDateTime now = LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS);
            for (VirtualCard card : cardProvider.findAll()) {
                if (securityRepository.findProfile(card.getCardId()).isPresent()) {
                    continue;
                }
                Employee emp = employeeProvider.findById(card.getEmployeeId())
                        .orElse(new Employee(card.getEmployeeId(), "Nhan vien " + card.getEmployeeId(),
                                "Mac dinh", "Nhan vien", true));
                CardSecurityProfile profile = buildFreshSecurityProfile(
                        card.getCardId(), emp, card.getIssuedAt(), pinCopy, now);
                securityRepository.saveProfile(profile);
                created++;
            }
            return created;
        } finally {
            if (pinCopy != null) {
                Arrays.fill(pinCopy, '\0');
            }
        }
    }

    /**
     * Builds a fresh {@link CardSecurityProfile} with PBKDF2 PIN hash, KEK-wrapped DEK,
     * AES-GCM encrypted identity payload, and RSA-2048 key pair.
     */
    public static CardSecurityProfile buildFreshSecurityProfile(
            String cardId,
            Employee employee,
            LocalDateTime issuedAt,
            char[] pinChars,
            LocalDateTime now) {
        Base64.Encoder enc = Base64.getEncoder();
        byte[] pinSalt = AesCardCipher.randomBytes(AesCardCipher.SALT_BYTES);
        byte[] pinHash = AesCardCipher.hashPin(pinChars, pinSalt);
        byte[] aesSalt = AesCardCipher.randomBytes(AesCardCipher.SALT_BYTES);
        byte[] kek = AesCardCipher.deriveKekFromPin(pinChars, aesSalt);
        byte[] dek = AesCardCipher.generateDek();
        byte[] privBytes = null;

        try {
            byte[] aad = cardId.getBytes(StandardCharsets.UTF_8);
            AesCardCipher.GcmEncrypted wrappedDek = AesCardCipher.encryptGcm(kek, dek, aad);

            byte[] payload = AesCardCipher.encodeProfilePayload(cardId, employee, issuedAt);
            AesCardCipher.GcmEncrypted encProfile = AesCardCipher.encryptGcm(dek, payload, aad);

            KeyPair rsaPair = RsaCardAuthenticator.generateKeyPair();
            privBytes = rsaPair.getPrivate().getEncoded();
            AesCardCipher.GcmEncrypted wrappedPriv = AesCardCipher.encryptGcm(dek, privBytes, aad);

            return new CardSecurityProfile(
                    cardId,
                    enc.encodeToString(pinSalt),
                    enc.encodeToString(pinHash),
                    DEFAULT_PIN_TRIES,
                    false,
                    enc.encodeToString(aesSalt),
                    enc.encodeToString(wrappedDek.getIv()),
                    enc.encodeToString(wrappedDek.getCiphertext()),
                    enc.encodeToString(encProfile.getIv()),
                    enc.encodeToString(encProfile.getCiphertext()),
                    RsaCardAuthenticator.encodePublicKey(rsaPair.getPublic()),
                    enc.encodeToString(wrappedPriv.getIv()),
                    enc.encodeToString(wrappedPriv.getCiphertext()),
                    now);
        } finally {
            AesCardCipher.zero(pinHash);
            AesCardCipher.zero(kek);
            AesCardCipher.zero(dek);
            AesCardCipher.zero(privBytes);
        }
    }

    /** Validates that a card PIN contains 4 to 8 ASCII digits. */
    public static void validatePinFormat(char[] pinChars) {
        if (pinChars == null || pinChars.length < 4 || pinChars.length > 8) {
            throw new IllegalArgumentException("Mã PIN thẻ phải gồm từ 4 đến 8 chữ số.");
        }
        for (char c : pinChars) {
            if (c < '0' || c > '9') {
                throw new IllegalArgumentException("Mã PIN thẻ chỉ được chứa chữ số (0-9).");
            }
        }
    }

    /**
     * Resolves the preferred card for an employee, prioritizing ACTIVE, then LOCKED, then REVOKED.
     */
    public Optional<VirtualCard> findPreferredCardForEmployee(String employeeId) {
        if (employeeId == null || employeeId.isBlank()) {
            return Optional.empty();
        }
        String empId = employeeId.trim();
        VirtualCard lockedFallback = null;
        VirtualCard revokedFallback = null;
        for (VirtualCard card : cardProvider.findAll()) {
            if (!empId.equals(card.getEmployeeId())) {
                continue;
            }
            if (card.getStatus() == CardStatus.ACTIVE) {
                return Optional.of(card);
            }
            if (card.getStatus() == CardStatus.LOCKED && lockedFallback == null) {
                lockedFallback = card;
            } else if (revokedFallback == null) {
                revokedFallback = card;
            }
        }
        return Optional.ofNullable(lockedFallback != null ? lockedFallback : revokedFallback);
    }

    /**
     * Permanently deletes a REVOKED virtual card along with its cryptographic profile and stored card photo.
     * Historical attendance and access attempt logs referencing the card ID are preserved for auditing.
     *
     * @param cardId revoked card identifier
     */
    public synchronized void deleteRevokedCard(String cardId) {
        requireAdmin.run();
        if (cardId == null || cardId.isBlank()) {
            throw new IllegalArgumentException("Vui lòng chọn thẻ cần xóa.");
        }
        String normalizedId = cardId.trim();
        VirtualCard card = cardProvider.findByCardId(normalizedId)
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy thẻ: " + normalizedId));
        if (card.getStatus() != CardStatus.REVOKED) {
            throw new IllegalStateException(
                    "Chỉ được xóa thẻ đã thu hồi (REVOKED). Hãy thu hồi thẻ " + normalizedId + " trước khi xóa.");
        }
        if (!cardProvider.deleteCard(normalizedId)) {
            throw new IllegalStateException("Không thể xóa thẻ " + normalizedId + " khỏi cơ sở dữ liệu.");
        }
        recordSecurityLog(
                normalizedId,
                SecurityOperation.DELETE_CARD,
                SecurityOutcome.SUCCESS,
                "Đã xóa vĩnh viễn thẻ đã thu hồi của nhân viên " + card.getEmployeeId() + ".");
    }

    /** Lists combined card, employee, and security summary rows for UI display. */
    public List<CardSummary> findCardSummaries() {
        List<CardSummary> result = new ArrayList<>();
        for (VirtualCard card : cardProvider.findAll()) {
            Employee emp = employeeProvider.findById(card.getEmployeeId()).orElse(null);
            CardSecurityProfile sec = securityRepository.findProfile(card.getCardId()).orElse(null);
            result.add(new CardSummary(card, emp, sec));
        }
        return result;
    }

    /** Returns chronological security logs, optionally filtered by card ID. */
    public List<SecurityTestLog> findSecurityLogs(String cardIdOrNull) {
        if (cardIdOrNull == null || cardIdOrNull.isBlank()) {
            return securityRepository.findAllLogs();
        }
        return securityRepository.findLogsByCard(cardIdOrNull);
    }

    /** Generates the next sequential CARD-NNN identifier. */
    public synchronized String nextAutoCardId() {
        int maxNum = 0;
        for (VirtualCard vc : cardProvider.findAll()) {
            Matcher m = CARD_NUMBER_PATTERN.matcher(vc.getCardId().toUpperCase(Locale.ROOT));
            if (m.matches()) {
                try {
                    int n = Integer.parseInt(m.group(1));
                    if (n > maxNum) {
                        maxNum = n;
                    }
                } catch (NumberFormatException ignored) {
                    // Ignore out-of-range numeric suffixes.
                }
            }
        }
        return String.format(Locale.ROOT, "CARD-%03d", maxNum + 1);
    }

    private String resolveCardId(String customCardIdOrNull) {
        if (customCardIdOrNull == null || customCardIdOrNull.isBlank()) {
            return nextAutoCardId();
        }
        String normalized = customCardIdOrNull.trim().toUpperCase(Locale.ROOT);
        if (!CUSTOM_CARD_ID_PATTERN.matcher(normalized).matches()) {
            throw new IllegalArgumentException(
                    "Mã thẻ phải dài 3-24 ký tự (chữ hoa, số, '-' hoặc '_', ví dụ CARD-006).");
        }
        return normalized;
    }

    private void recordSecurityLog(
            String cardId,
            SecurityOperation operation,
            SecurityOutcome outcome,
            String detail) {
        securityRepository.recordLog(cardId, operation, outcome, detail);
    }

    /** Joined view of a virtual card, its owner employee, and its security profile. */
    public static final class CardSummary {
        private final VirtualCard card;
        private final Employee employee;
        private final CardSecurityProfile securityProfile;

        public CardSummary(VirtualCard card, Employee employee, CardSecurityProfile securityProfile) {
            this.card = card;
            this.employee = employee;
            this.securityProfile = securityProfile;
        }

        public VirtualCard getCard() {
            return card;
        }

        public Employee getEmployee() {
            return employee;
        }

        public CardSecurityProfile getSecurityProfile() {
            return securityProfile;
        }
    }
}
