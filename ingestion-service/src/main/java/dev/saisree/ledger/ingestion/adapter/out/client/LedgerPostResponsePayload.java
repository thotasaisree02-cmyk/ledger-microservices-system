package dev.saisree.ledger.ingestion.adapter.out.client;

import java.math.BigDecimal;

record LedgerPostResponsePayload(
        String externalEventId,
        String ledgerId,
        String movementType,
        BigDecimal amount,
        String currencyCode,
        BigDecimal balance,
        boolean alreadyPosted
) {
}
