package dev.saisree.ledger.ingestion.adapter.out.client;

import java.math.BigDecimal;
import java.time.Instant;

record LedgerPostRequestPayload(
        String externalEventId,
        String movementType,
        BigDecimal amount,
        String currencyCode,
        Instant occurredAt
) {
}
