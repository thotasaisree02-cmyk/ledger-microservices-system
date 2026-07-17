package dev.saisree.ledger.core.domain.port.inbound;

import java.math.BigDecimal;
import java.time.Instant;

public record LedgerBalanceView(String ledgerId, BigDecimal balance, String currencyCode, Instant asOf) {
}
