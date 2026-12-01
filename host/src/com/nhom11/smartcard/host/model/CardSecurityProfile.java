package com.nhom11.smartcard.host.model;

import java.time.LocalDateTime;
import java.util.Objects;

/**
 * Simulated card-side PIN verifier and KEK-DEK AES/RSA cryptographic profile for a virtual card.
 */
public final class CardSecurityProfile {

    private final String cardId;
    private String pinSaltB64;
    private String pinHashB64;
    private int pinTriesRemaining;
    private boolean pinLocked;
    private String aesSaltB64;
    private String wrappedDekIvB64;
    private String wrappedDekB64;
    private String profileIvB64;
    private String encryptedProfileB64;
    private String rsaPublicKeyB64;
    private String rsaPrivateKeyIvB64;
    private String rsaPrivateKeyWrappedB64;
    private LocalDateTime updatedAt;

    /**
     * Constructs a full security profile for a virtual card.
     */
    public CardSecurityProfile(
            String cardId,
            String pinSaltB64,
            String pinHashB64,
            int pinTriesRemaining,
            boolean pinLocked,
            String aesSaltB64,
            String wrappedDekIvB64,
            String wrappedDekB64,
            String profileIvB64,
            String encryptedProfileB64,
            String rsaPublicKeyB64,
            String rsaPrivateKeyIvB64,
            String rsaPrivateKeyWrappedB64,
            LocalDateTime updatedAt) {
        this.cardId = Objects.requireNonNull(cardId, "cardId");
        this.pinSaltB64 = Objects.requireNonNull(pinSaltB64, "pinSaltB64");
        this.pinHashB64 = Objects.requireNonNull(pinHashB64, "pinHashB64");
        this.pinTriesRemaining = pinTriesRemaining;
        this.pinLocked = pinLocked;
        this.aesSaltB64 = Objects.requireNonNull(aesSaltB64, "aesSaltB64");
        this.wrappedDekIvB64 = Objects.requireNonNull(wrappedDekIvB64, "wrappedDekIvB64");
        this.wrappedDekB64 = Objects.requireNonNull(wrappedDekB64, "wrappedDekB64");
        this.profileIvB64 = Objects.requireNonNull(profileIvB64, "profileIvB64");
        this.encryptedProfileB64 = Objects.requireNonNull(encryptedProfileB64, "encryptedProfileB64");
        this.rsaPublicKeyB64 = Objects.requireNonNull(rsaPublicKeyB64, "rsaPublicKeyB64");
        this.rsaPrivateKeyIvB64 = Objects.requireNonNull(rsaPrivateKeyIvB64, "rsaPrivateKeyIvB64");
        this.rsaPrivateKeyWrappedB64 = Objects.requireNonNull(rsaPrivateKeyWrappedB64, "rsaPrivateKeyWrappedB64");
        this.updatedAt = Objects.requireNonNull(updatedAt, "updatedAt");
    }

    public String getCardId() {
        return cardId;
    }

    public String getPinSaltB64() {
        return pinSaltB64;
    }

    public void setPinSaltB64(String pinSaltB64) {
        this.pinSaltB64 = Objects.requireNonNull(pinSaltB64, "pinSaltB64");
    }

    public String getPinHashB64() {
        return pinHashB64;
    }

    public void setPinHashB64(String pinHashB64) {
        this.pinHashB64 = Objects.requireNonNull(pinHashB64, "pinHashB64");
    }

    public int getPinTriesRemaining() {
        return pinTriesRemaining;
    }

    public void setPinTriesRemaining(int pinTriesRemaining) {
        this.pinTriesRemaining = pinTriesRemaining;
    }

    public boolean isPinLocked() {
        return pinLocked;
    }

    public void setPinLocked(boolean pinLocked) {
        this.pinLocked = pinLocked;
    }

    public String getAesSaltB64() {
        return aesSaltB64;
    }

    public void setAesSaltB64(String aesSaltB64) {
        this.aesSaltB64 = Objects.requireNonNull(aesSaltB64, "aesSaltB64");
    }

    public String getWrappedDekIvB64() {
        return wrappedDekIvB64;
    }

    public void setWrappedDekIvB64(String wrappedDekIvB64) {
        this.wrappedDekIvB64 = Objects.requireNonNull(wrappedDekIvB64, "wrappedDekIvB64");
    }

    public String getWrappedDekB64() {
        return wrappedDekB64;
    }

    public void setWrappedDekB64(String wrappedDekB64) {
        this.wrappedDekB64 = Objects.requireNonNull(wrappedDekB64, "wrappedDekB64");
    }

    public String getProfileIvB64() {
        return profileIvB64;
    }

    public void setProfileIvB64(String profileIvB64) {
        this.profileIvB64 = Objects.requireNonNull(profileIvB64, "profileIvB64");
    }

    public String getEncryptedProfileB64() {
        return encryptedProfileB64;
    }

    public void setEncryptedProfileB64(String encryptedProfileB64) {
        this.encryptedProfileB64 = Objects.requireNonNull(encryptedProfileB64, "encryptedProfileB64");
    }

    public String getRsaPublicKeyB64() {
        return rsaPublicKeyB64;
    }

    public void setRsaPublicKeyB64(String rsaPublicKeyB64) {
        this.rsaPublicKeyB64 = Objects.requireNonNull(rsaPublicKeyB64, "rsaPublicKeyB64");
    }

    public String getRsaPrivateKeyIvB64() {
        return rsaPrivateKeyIvB64;
    }

    public void setRsaPrivateKeyIvB64(String rsaPrivateKeyIvB64) {
        this.rsaPrivateKeyIvB64 = Objects.requireNonNull(rsaPrivateKeyIvB64, "rsaPrivateKeyIvB64");
    }

    public String getRsaPrivateKeyWrappedB64() {
        return rsaPrivateKeyWrappedB64;
    }

    public void setRsaPrivateKeyWrappedB64(String rsaPrivateKeyWrappedB64) {
        this.rsaPrivateKeyWrappedB64 = Objects.requireNonNull(rsaPrivateKeyWrappedB64, "rsaPrivateKeyWrappedB64");
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(LocalDateTime updatedAt) {
        this.updatedAt = Objects.requireNonNull(updatedAt, "updatedAt");
    }
}
