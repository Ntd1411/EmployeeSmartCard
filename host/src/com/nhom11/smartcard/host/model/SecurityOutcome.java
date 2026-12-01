package com.nhom11.smartcard.host.model;

/**
 * Outcome classification for PIN and AES/RSA verification logs.
 */
public enum SecurityOutcome {
    SUCCESS,
    REJECTED,
    FORGERY_DETECTED
}
