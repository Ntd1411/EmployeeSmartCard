package com.nhom11.smartcard.host.crypto;

import com.nhom11.smartcard.host.model.Employee;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Base64;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Simulated smart-card AES-GCM and PBKDF2-SHA256 key-derivation primitives for US07-US09.
 */
public final class AesCardCipher {

    public static final int PIN_HASH_ITERATIONS = 210_000;
    public static final int KEK_DERIVE_ITERATIONS = 100_000;
    public static final int AES_KEY_BITS = 128;
    public static final int SALT_BYTES = 16;
    public static final int GCM_IV_BYTES = 12;
    public static final int GCM_TAG_BITS = 128;

    private static final SecureRandom RANDOM = new SecureRandom();

    private AesCardCipher() {
    }

    /** Generates cryptographically strong random bytes. */
    public static byte[] randomBytes(int length) {
        byte[] out = new byte[length];
        RANDOM.nextBytes(out);
        return out;
    }

    /** Computes a 256-bit PBKDF2-HMAC-SHA256 hash of a cardholder PIN. */
    public static byte[] hashPin(char[] pinChars, byte[] salt) {
        return derivePbkdf2(pinChars, salt, PIN_HASH_ITERATIONS, 256);
    }

    /** Derives a 128-bit AES Key Encryption Key (KEK) from a cardholder PIN. */
    public static byte[] deriveKekFromPin(char[] pinChars, byte[] salt) {
        return derivePbkdf2(pinChars, salt, KEK_DERIVE_ITERATIONS, AES_KEY_BITS);
    }

    /** Generates a fresh random 128-bit Data Encryption Key (DEK). */
    public static byte[] generateDek() {
        try {
            KeyGenerator gen = KeyGenerator.getInstance("AES");
            gen.init(AES_KEY_BITS, RANDOM);
            return gen.generateKey().getEncoded();
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("Không thể sinh khóa AES-128: " + ex.getMessage(), ex);
        }
    }

    /** Constant-time byte array comparison. */
    public static boolean constantTimeEquals(byte[] expected, byte[] actual) {
        return expected != null && actual != null && MessageDigest.isEqual(expected, actual);
    }

    /** Encrypts plaintext using AES-GCM with a random 12-byte IV and optional AAD. */
    public static GcmEncrypted encryptGcm(byte[] key16, byte[] plaintext, byte[] aad) {
        byte[] iv = randomBytes(GCM_IV_BYTES);
        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key16, "AES"), new GCMParameterSpec(GCM_TAG_BITS, iv));
            if (aad != null && aad.length > 0) {
                cipher.updateAAD(aad);
            }
            byte[] ciphertext = cipher.doFinal(plaintext);
            return new GcmEncrypted(iv, ciphertext);
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("Lỗi mã hóa AES-GCM: " + ex.getMessage(), ex);
        }
    }

    /**
     * Decrypts AES-GCM ciphertext and verifies integrity tag and AAD.
     *
     * @throws GeneralSecurityException if key, IV, AAD, or ciphertext is invalid or tampered
     */
    public static byte[] decryptGcm(byte[] key16, byte[] iv, byte[] ciphertext, byte[] aad)
            throws GeneralSecurityException {
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(key16, "AES"), new GCMParameterSpec(GCM_TAG_BITS, iv));
        if (aad != null && aad.length > 0) {
            cipher.updateAAD(aad);
        }
        return cipher.doFinal(ciphertext);
    }

    /** Encodes cardholder identity fields into a canonical UTF-8 payload for AES encryption. */
    public static byte[] encodeProfilePayload(String cardId, Employee emp, LocalDateTime issuedAt) {
        Base64.Encoder enc = Base64.getEncoder();
        String joined = enc.encodeToString(cardId.getBytes(StandardCharsets.UTF_8)) + "\t"
                + enc.encodeToString(emp.getEmployeeId().getBytes(StandardCharsets.UTF_8)) + "\t"
                + enc.encodeToString(emp.getFullName().getBytes(StandardCharsets.UTF_8)) + "\t"
                + enc.encodeToString(emp.getDepartment().getBytes(StandardCharsets.UTF_8)) + "\t"
                + enc.encodeToString(emp.getPosition().getBytes(StandardCharsets.UTF_8)) + "\t"
                + enc.encodeToString(issuedAt.toString().getBytes(StandardCharsets.UTF_8));
        return joined.getBytes(StandardCharsets.UTF_8);
    }

    /** Decodes a decrypted card profile payload back into structured fields. */
    public static CardProfilePayload decodeProfilePayload(byte[] plaintext) {
        String raw = new String(plaintext, StandardCharsets.UTF_8);
        String[] parts = raw.split("\t", -1);
        if (parts.length != 6) {
            throw new IllegalArgumentException("Định dạng dữ liệu giải mã thẻ không hợp lệ.");
        }
        Base64.Decoder dec = Base64.getDecoder();
        return new CardProfilePayload(
                new String(dec.decode(parts[0]), StandardCharsets.UTF_8),
                new String(dec.decode(parts[1]), StandardCharsets.UTF_8),
                new String(dec.decode(parts[2]), StandardCharsets.UTF_8),
                new String(dec.decode(parts[3]), StandardCharsets.UTF_8),
                new String(dec.decode(parts[4]), StandardCharsets.UTF_8),
                LocalDateTime.parse(new String(dec.decode(parts[5]), StandardCharsets.UTF_8)));
    }

    /** Best-effort memory zeroing for sensitive byte buffers. */
    public static void zero(byte[] sensitive) {
        if (sensitive != null) {
            Arrays.fill(sensitive, (byte) 0);
        }
    }

    private static byte[] derivePbkdf2(char[] pinChars, byte[] salt, int iterations, int keyBits) {
        PBEKeySpec spec = new PBEKeySpec(pinChars, salt, iterations, keyBits);
        try {
            SecretKeyFactory factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256");
            return factory.generateSecret(spec).getEncoded();
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("PBKDF2WithHmacSHA256 không khả dụng: " + ex.getMessage(), ex);
        } finally {
            spec.clearPassword();
        }
    }

    /** AES-GCM ciphertext paired with its 12-byte IV. */
    public static final class GcmEncrypted {
        private final byte[] iv;
        private final byte[] ciphertext;

        public GcmEncrypted(byte[] iv, byte[] ciphertext) {
            this.iv = iv;
            this.ciphertext = ciphertext;
        }

        public byte[] getIv() {
            return iv;
        }

        public byte[] getCiphertext() {
            return ciphertext;
        }
    }

    /** Decrypted identity payload stored inside the virtual card. */
    public static final class CardProfilePayload {
        private final String cardId;
        private final String employeeId;
        private final String fullName;
        private final String department;
        private final String position;
        private final LocalDateTime issuedAt;

        public CardProfilePayload(
                String cardId,
                String employeeId,
                String fullName,
                String department,
                String position,
                LocalDateTime issuedAt) {
            this.cardId = cardId;
            this.employeeId = employeeId;
            this.fullName = fullName;
            this.department = department;
            this.position = position;
            this.issuedAt = issuedAt;
        }

        public String getCardId() {
            return cardId;
        }

        public String getEmployeeId() {
            return employeeId;
        }

        public String getFullName() {
            return fullName;
        }

        public String getDepartment() {
            return department;
        }

        public String getPosition() {
            return position;
        }

        public LocalDateTime getIssuedAt() {
            return issuedAt;
        }
    }
}
