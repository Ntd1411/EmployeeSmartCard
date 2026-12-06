package com.nhom11.smartcard.host.model;

/**
 * Security operations tracked for US07-US09 card lifecycle, PIN, and crypto verification.
 */
public enum SecurityOperation {
    ISSUE_CARD,
    VERIFY_PIN,
    CHANGE_PIN,
    UNBLOCK_PIN,
    AES_VERIFY,
    RSA_CHALLENGE,
    TAMPER_SIMULATION,
    PROFILE_SYNC,
    DELETE_CARD
}
