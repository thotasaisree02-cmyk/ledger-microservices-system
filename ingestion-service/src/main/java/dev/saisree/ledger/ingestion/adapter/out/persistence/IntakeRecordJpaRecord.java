package dev.saisree.ledger.ingestion.adapter.out.persistence;

import dev.saisree.ledger.ingestion.domain.IntakeStatus;
import dev.saisree.ledger.ingestion.domain.MovementType;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Lob;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;

@Entity
@Table(
        name = "intake_record",
        uniqueConstraints = @UniqueConstraint(name = "uq_origin_event_id", columnNames = "origin_event_id")
)
class IntakeRecordJpaRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long recordId;

    @Column(name = "origin_event_id", nullable = false)
    private String originEventId;

    @Column(name = "account_ref", nullable = false)
    private String accountRef;

    @Enumerated(EnumType.STRING)
    @Column(name = "movement_type", nullable = false)
    private MovementType movementType;

    @Column(nullable = false)
    private BigDecimal amount;

    @Column(name = "currency_code", nullable = false)
    private String currencyCode;

    @Column(name = "occurred_at", nullable = false)
    private Instant occurredAt;

    @Lob
    @Convert(converter = ContextJsonConverter.class)
    private Map<String, Object> context;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private IntakeStatus status;

    @Column(name = "received_at", nullable = false)
    private Instant receivedAt;

    @Column(name = "settled_at")
    private Instant settledAt;

    @Column(name = "unresolved_reason", length = 1000)
    private String unresolvedReason;

    protected IntakeRecordJpaRecord() {
    }

    IntakeRecordJpaRecord(Long recordId, String originEventId, String accountRef, MovementType movementType,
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

    Long getRecordId() {
        return recordId;
    }

    String getOriginEventId() {
        return originEventId;
    }

    String getAccountRef() {
        return accountRef;
    }

    MovementType getMovementType() {
        return movementType;
    }

    BigDecimal getAmount() {
        return amount;
    }

    String getCurrencyCode() {
        return currencyCode;
    }

    Instant getOccurredAt() {
        return occurredAt;
    }

    Map<String, Object> getContext() {
        return context;
    }

    IntakeStatus getStatus() {
        return status;
    }

    Instant getReceivedAt() {
        return receivedAt;
    }

    Instant getSettledAt() {
        return settledAt;
    }

    String getUnresolvedReason() {
        return unresolvedReason;
    }
}
