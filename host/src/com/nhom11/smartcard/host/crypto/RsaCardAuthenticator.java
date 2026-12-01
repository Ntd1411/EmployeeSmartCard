package com.nhom11.smartcard.host.crypto;

import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.SecureRandom;
import java.security.Signature;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;
import java.util.Locale;

/**
 * Simulated RSA-2048 challenge-response primitives for anti-counterfeit card verification (US09).
 */
public final class RsaCardAuthenticator {

    public static final int RSA_KEY_BITS = 2048;
    private static final SecureRandom RANDOM = new SecureRandom();

    private RsaCardAuthenticator() {
    }

    /** Generates a fresh RSA-2048 key pair for a newly issued card. */
    public static KeyPair generateKeyPair() {
        try {
            KeyPairGenerator gen = KeyPairGenerator.getInstance("RSA");
            gen.initialize(RSA_KEY_BITS, RANDOM);
            return gen.generateKeyPair();
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("Không thể sinh cặp khóa RSA: " + ex.getMessage(), ex);
        }
    }

    /** Encodes an X.509 public key as Base64 for storage on the host. */
    public static String encodePublicKey(PublicKey publicKey) {
        return Base64.getEncoder().encodeToString(publicKey.getEncoded());
    }

    /** Decodes a Base64 X.509 public key. */
    public static PublicKey decodePublicKey(String publicKeyB64) throws GeneralSecurityException {
        byte[] der = Base64.getDecoder().decode(publicKeyB64);
        return KeyFactory.getInstance("RSA").generatePublic(new X509EncodedKeySpec(der));
    }

    /** Decodes a PKCS#8 private key from decrypted bytes. */
    public static PrivateKey decodePrivateKey(byte[] pkcs8Bytes) throws GeneralSecurityException {
        return KeyFactory.getInstance("RSA").generatePrivate(new PKCS8EncodedKeySpec(pkcs8Bytes));
    }

    /** Signs a random challenge using SHA256withRSA. */
    public static byte[] signChallenge(PrivateKey privateKey, byte[] challenge) throws GeneralSecurityException {
        Signature sig = Signature.getInstance("SHA256withRSA");
        sig.initSign(privateKey, RANDOM);
        sig.update(challenge);
        return sig.sign();
    }

    /** Verifies a SHA256withRSA signature against a registered public key. */
    public static boolean verifyChallenge(PublicKey publicKey, byte[] challenge, byte[] signature)
            throws GeneralSecurityException {
        Signature sig = Signature.getInstance("SHA256withRSA");
        sig.initVerify(publicKey);
        sig.update(challenge);
        return sig.verify(signature);
    }

    /** Generates a 32-byte random challenge nonce. */
    public static byte[] newChallengeNonce() {
        return AesCardCipher.randomBytes(32);
    }

    /** Computes a short SHA-256 fingerprint for UI display. */
    public static String publicKeyFingerprint(String publicKeyB64) {
        try {
            byte[] der = Base64.getDecoder().decode(publicKeyB64);
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(der);
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < 8 && i < digest.length; i++) {
                if (i > 0) {
                    sb.append(':');
                }
                sb.append(String.format(Locale.ROOT, "%02X", digest[i] & 0xFF));
            }
            return sb.toString();
        } catch (Exception ex) {
            return "N/A";
        }
    }
}
