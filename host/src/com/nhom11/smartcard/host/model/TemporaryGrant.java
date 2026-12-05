package com.nhom11.smartcard.host.model;

import java.time.LocalDateTime;
import java.util.Objects;

/**
 * Time-bounded temporary access grant assigned to an employee for an area.
 */
public final class TemporaryGrant {

    /** Policy effect: ALLOW grants temporary access; DENY explicitly overrides permanent/temporary ALLOW. */
    public enum Effect {
        ALLOW,
        DENY
    }

    private final String grantId;
    private final String employeeId;
    private final String areaId;
    private final LocalDateTime startTime;
    private final LocalDateTime endTime;
    private final boolean revoked;
    private final String reason;
    private final Effect effect;

    /**
     * Creates a temporary ALLOW access grant (backward-compatible overload).
     */
    public TemporaryGrant(
            String grantId,
            String employeeId,
            String areaId,
            LocalDateTime startTime,
            LocalDateTime endTime,
            boolean revoked,
            String reason) {
        this(grantId, employeeId, areaId, startTime, endTime, revoked, reason, Effect.ALLOW);
    }

    /**
     * Creates a temporary access rule with explicit ALLOW or DENY effect.
     */
    public TemporaryGrant(
            String grantId,
            String employeeId,
            String areaId,
            LocalDateTime startTime,
            LocalDateTime endTime,
            boolean revoked,
            String reason,
            Effect effect) {
        this.grantId = Objects.requireNonNull(grantId, "grantId");
        this.employeeId = Objects.requireNonNull(employeeId, "employeeId");
        this.areaId = Objects.requireNonNull(areaId, "areaId");
        this.startTime = Objects.requireNonNull(startTime, "startTime");
        this.endTime = Objects.requireNonNull(endTime, "endTime");
        if (endTime.isBefore(startTime)) {
            throw new IllegalArgumentException("endTime must not precede startTime");
        }
        this.revoked = revoked;
        this.reason = reason == null ? "" : reason;
        this.effect = effect == null ? Effect.ALLOW : effect;
    }

    public String getGrantId() {
        return grantId;
    }

    public String getEmployeeId() {
        return employeeId;
    }

    public String getAreaId() {
        return areaId;
    }

    public LocalDateTime getStartTime() {
        return startTime;
    }

    public LocalDateTime getEndTime() {
        return endTime;
    }

    public boolean isRevoked() {
        return revoked;
    }

    public String getReason() {
        return reason;
    }

    public Effect getEffect() {
        return effect;
    }

    /**
     * Checks whether the grant is active at the given timestamp (inclusive bounds).
     *
     * @param attemptTime evaluation timestamp
     * @return true when not revoked and within [startTime, endTime]
     */
    public boolean isActiveAt(LocalDateTime attemptTime) {
        if (revoked || attemptTime == null) {
            return false;
        }
        return !attemptTime.isBefore(startTime) && !attemptTime.isAfter(endTime);
    }
}
