package dev.saisree.ledger.core.domain.port.inbound;

import dev.saisree.ledger.core.domain.EntryType;

import java.math.BigDecimal;
import java.time.Instant;

public record PostEntryCommand(
        String ledgerId,
        String externalEventId,
        EntryType type,
        BigDecimal amount,
        String currencyCode,
        Instant occurredAt
) {
}
