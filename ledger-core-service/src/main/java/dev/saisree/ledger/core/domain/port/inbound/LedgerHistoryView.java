package dev.saisree.ledger.core.domain.port.inbound;

import dev.saisree.ledger.core.domain.LedgerEntry;

import java.math.BigDecimal;
import java.util.List;

public record LedgerHistoryView(String ledgerId, BigDecimal balance, String currencyCode, List<LedgerEntry> recentEntries) {
}
