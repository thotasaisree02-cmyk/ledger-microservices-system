package dev.saisree.ledger.core.adapter.out.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "ledger")
class LedgerJpaRecord {

    @Id
    @Column(name = "ledger_id")
    private String ledgerId;

    @Column(nullable = false)
    private BigDecimal balance;

    @Column(name = "currency_code", nullable = false)
    private String currencyCode;

    @Column(name = "opened_at", nullable = false)
    private Instant openedAt;

    @Column(name = "last_movement_at", nullable = false)
    private Instant lastMovementAt;

    @Version
    private Long version;

    protected LedgerJpaRecord() {
    }

    LedgerJpaRecord(String ledgerId, BigDecimal balance, String currencyCode, Instant openedAt, Instant lastMovementAt) {
        this.ledgerId = ledgerId;
        this.balance = balance;
        this.currencyCode = currencyCode;
        this.openedAt = openedAt;
        this.lastMovementAt = lastMovementAt;
    }

    String getLedgerId() {
        return ledgerId;
    }

    BigDecimal getBalance() {
        return balance;
    }

    void setBalance(BigDecimal balance) {
        this.balance = balance;
    }

    String getCurrencyCode() {
        return currencyCode;
    }

    Instant getOpenedAt() {
        return openedAt;
    }

    Instant getLastMovementAt() {
        return lastMovementAt;
    }

    void setLastMovementAt(Instant lastMovementAt) {
        this.lastMovementAt = lastMovementAt;
    }
}
