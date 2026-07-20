package dev.saisree.ledger.ingestion.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;

/**
 * The durable record of one upstream event as ingestion-service knows it. Its status tracks
 * whether ledger-core-service has confirmed the movement yet: a record that couldn't be
 * confirmed (ledger-core-service was unreachable) stays UNRESOLVED rather than being dropped,
 * so a resubmission of the same eventId can be retried instead of silently lost.
 */
public final class IntakeRecord {

    private final Long recordId;
    private final String originEventId;
    private final String accountRef;
    private final MovementType movementType;
    private final BigDecimal amount;
    private final String currencyCode;
    private final Instant occurredAt;
    private final Map<String, Object> context;
    private IntakeStatus status;
    private final Instant receivedAt;
    private Instant settledAt;
    private String unresolvedReason;

    private IntakeRecord(Long recordId, String originEventId, String accountRef, MovementType movementType,
                          BigDecimal amount, String currencyCode, Instant occurredAt, Map<String, Object> context,
                          IntakeStatus status, Instant receivedAt, Instant settledAt, String unresolvedReason) {
        this.recordId = recordId;
        this.originEventId = originEventId;
        this.accountRef = accountRef;
        this.movementType = movementType;
        this.amount = amount;
        this.currencyCode = currencyCode;
        this.occurredAt = occurredAt;
        this.context = context;
        this.status = status;
        this.receivedAt = receivedAt;
        this.settledAt = settledAt;
        this.unresolvedReason = unresolvedReason;
    }

    public static IntakeRecord receive(String originEventId, String accountRef, MovementType movementType,
                                        BigDecimal amount, String currencyCode, Instant occurredAt,
                                        Map<String, Object> context, Instant receivedAt) {
        return new IntakeRecord(null, originEventId, accountRef, movementType, amount, currencyCode,
                occurredAt, context, IntakeStatus.RECEIVED, receivedAt, null, null);
    }

    public static IntakeRecord reconstitute(Long recordId, String originEventId, String accountRef, MovementType movementType,
                                             BigDecimal amount, String currencyCode, Instant occurredAt, Map<String, Object> context,
                                             IntakeStatus status, Instant receivedAt, Instant settledAt, String unresolvedReason) {
        return new IntakeRecord(recordId, originEventId, accountRef, movementType, amount, currencyCode,
                occurredAt, context, status, receivedAt, settledAt, unresolvedReason);
    }

    public void markConfirmed(Instant at) {
        this.status = IntakeStatus.CONFIRMED;
        this.settledAt = at;
        this.unresolvedReason = null;
    }

    private static final int MAX_UNRESOLVED_REASON_LENGTH = 1000;

    public void markUnresolved(String reason, Instant at) {
        this.status = IntakeStatus.UNRESOLVED;
        this.settledAt = at;
        this.unresolvedReason = reason != null && reason.length() > MAX_UNRESOLVED_REASON_LENGTH
                ? reason.substring(0, MAX_UNRESOLVED_REASON_LENGTH)
                : reason;
    }

    public boolean isSettled() {
        return status == IntakeStatus.CONFIRMED;
    }

    public Long getRecordId() {
        return recordId;
    }

    public String getOriginEventId() {
        return originEventId;
    }

    public String getAccountRef() {
        return accountRef;
    }

    public MovementType getMovementType() {
        return movementType;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public String getCurrencyCode() {
        return currencyCode;
    }

    public Instant getOccurredAt() {
        return occurredAt;
    }

    public Map<String, Object> getContext() {
        return context;
    }

    public IntakeStatus getStatus() {
        return status;
    }

    public Instant getReceivedAt() {
        return receivedAt;
    }

    public Instant getSettledAt() {
        return settledAt;
    }

    public String getUnresolvedReason() {
        return unresolvedReason;
    }
}
