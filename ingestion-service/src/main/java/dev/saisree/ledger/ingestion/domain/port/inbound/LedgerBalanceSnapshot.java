package dev.saisree.ledger.ingestion.domain.port.inbound;

import java.math.BigDecimal;
import java.time.Instant;

public record LedgerBalanceSnapshot(String accountRef, BigDecimal balance, String currencyCode, Instant asOf) {
}
