package dev.saisree.ledger.core.domain;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * A single ledger's running balance. Balance is a fold over every posted {@link LedgerEntry}
 * (sum of CREDITs minus sum of DEBITs), which is commutative — the order entries are applied
 * in never affects the resulting balance, only the order they're later displayed in does.
 */
public final class Ledger {

    private final String ledgerId;
    private BigDecimal balance;
    private final String currencyCode;
    private final Instant openedAt;
    private Instant lastMovementAt;

    private Ledger(String ledgerId, BigDecimal balance, String currencyCode, Instant openedAt, Instant lastMovementAt) {
        this.ledgerId = ledgerId;
        this.balance = balance;
        this.currencyCode = currencyCode;
        this.openedAt = openedAt;
        this.lastMovementAt = lastMovementAt;
    }

    public static Ledger open(String ledgerId, String currencyCode, Instant at) {
        return new Ledger(ledgerId, BigDecimal.ZERO, currencyCode, at, at);
    }

    public static Ledger reconstitute(String ledgerId, BigDecimal balance, String currencyCode, Instant openedAt, Instant lastMovementAt) {
        return new Ledger(ledgerId, balance, currencyCode, openedAt, lastMovementAt);
    }

    public void apply(EntryType type, BigDecimal amount, Instant at) {
        BigDecimal delta = type == EntryType.CREDIT ? amount : amount.negate();
        this.balance = this.balance.add(delta);
        this.lastMovementAt = at;
    }

    public String getLedgerId() {
        return ledgerId;
    }

    public BigDecimal getBalance() {
        return balance;
    }

    public String getCurrencyCode() {
        return currencyCode;
    }

    public Instant getOpenedAt() {
        return openedAt;
    }

    public Instant getLastMovementAt() {
        return lastMovementAt;
    }
}
