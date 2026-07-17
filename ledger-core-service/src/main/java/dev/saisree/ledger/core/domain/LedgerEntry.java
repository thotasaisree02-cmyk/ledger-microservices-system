package dev.saisree.ledger.core.domain;

import java.math.BigDecimal;
import java.time.Instant;

/** A single posted movement against a {@link Ledger}. Deduplicated by {@code externalEventId}. */
public final class LedgerEntry {

    private final Long sequence;
    private final String externalEventId;
    private final String ledgerId;
    private final EntryType type;
    private final BigDecimal amount;
    private final String currencyCode;
    private final Instant occurredAt;
    private final Instant postedAt;

    public LedgerEntry(Long sequence, String externalEventId, String ledgerId, EntryType type,
                        BigDecimal amount, String currencyCode, Instant occurredAt, Instant postedAt) {
        this.sequence = sequence;
        this.externalEventId = externalEventId;
        this.ledgerId = ledgerId;
        this.type = type;
        this.amount = amount;
        this.currencyCode = currencyCode;
        this.occurredAt = occurredAt;
        this.postedAt = postedAt;
    }

    public LedgerEntry withSequence(Long assignedSequence) {
        return new LedgerEntry(assignedSequence, externalEventId, ledgerId, type, amount, currencyCode, occurredAt, postedAt);
    }

    public Long getSequence() {
        return sequence;
    }

    public String getExternalEventId() {
        return externalEventId;
    }

    public String getLedgerId() {
        return ledgerId;
    }

    public EntryType getType() {
        return type;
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

    public Instant getPostedAt() {
        return postedAt;
    }
}
