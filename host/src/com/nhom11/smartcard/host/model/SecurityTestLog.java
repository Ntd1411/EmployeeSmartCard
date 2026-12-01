package com.nhom11.smartcard.host.model;

import java.time.LocalDateTime;
import java.util.Objects;

/**
 * Audit entry recording PIN verification, issuance, AES/RSA checks, and tamper simulations.
 */
public final class SecurityTestLog {

    private final String logId;
    private final String cardId;
    private final SecurityOperation operation;
    private final SecurityOutcome outcome;
    private final String detail;
    private final LocalDateTime createdAt;

    public SecurityTestLog(
            String logId,
            String cardId,
            SecurityOperation operation,
            SecurityOutcome outcome,
            String detail,
            LocalDateTime createdAt) {
        this.logId = Objects.requireNonNull(logId, "logId");
        this.cardId = Objects.requireNonNull(cardId, "cardId");
        this.operation = Objects.requireNonNull(operation, "operation");
        this.outcome = Objects.requireNonNull(outcome, "outcome");
        this.detail = Objects.requireNonNull(detail, "detail");
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt");
    }

    public String getLogId() {
        return logId;
    }

    public String getCardId() {
        return cardId;
    }

    public SecurityOperation getOperation() {
        return operation;
    }

    public SecurityOutcome getOutcome() {
        return outcome;
    }

    public String getDetail() {
        return detail;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }
}
