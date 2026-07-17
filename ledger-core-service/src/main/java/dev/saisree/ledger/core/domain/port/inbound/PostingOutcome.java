package dev.saisree.ledger.core.domain.port.inbound;

import dev.saisree.ledger.core.domain.LedgerEntry;

import java.math.BigDecimal;

public record PostingOutcome(LedgerEntry entry, BigDecimal balanceAfter, boolean alreadyPosted) {
}
