package dev.saisree.ledger.core.adapter.out.persistence;

import dev.saisree.ledger.core.domain.EntryType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(
        name = "ledger_entry",
        uniqueConstraints = @UniqueConstraint(name = "uq_external_event_id", columnNames = "external_event_id")
)
class LedgerEntryJpaRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long sequence;

    @Column(name = "external_event_id", nullable = false)
    private String externalEventId;

    @Column(name = "ledger_id", nullable = false)
    private String ledgerId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private EntryType type;

    @Column(nullable = false)
    private BigDecimal amount;

    @Column(name = "currency_code", nullable = false)
    private String currencyCode;

    @Column(name = "occurred_at", nullable = false)
    private Instant occurredAt;

    @Column(name = "posted_at", nullable = false)
    private Instant postedAt;

    protected LedgerEntryJpaRecord() {
    }

    LedgerEntryJpaRecord(String externalEventId, String ledgerId, EntryType type, BigDecimal amount,
                          String currencyCode, Instant occurredAt, Instant postedAt) {
        this.externalEventId = externalEventId;
        this.ledgerId = ledgerId;
        this.type = type;
        this.amount = amount;
        this.currencyCode = currencyCode;
        this.occurredAt = occurredAt;
        this.postedAt = postedAt;
    }

    Long getSequence() {
        return sequence;
    }

    String getExternalEventId() {
        return externalEventId;
    }

    String getLedgerId() {
        return ledgerId;
    }

    EntryType getType() {
        return type;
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

    Instant getPostedAt() {
        return postedAt;
    }
}
