package dev.saisree.ledger.ingestion.adapter.out.client;

import java.math.BigDecimal;
import java.time.Instant;

record LedgerBalanceResponsePayload(String ledgerId, BigDecimal balance, String currencyCode, Instant asOf) {
}
