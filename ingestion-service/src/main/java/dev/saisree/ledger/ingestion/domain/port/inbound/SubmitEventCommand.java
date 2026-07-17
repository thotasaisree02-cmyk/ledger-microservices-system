package dev.saisree.ledger.ingestion.domain.port.inbound;

import dev.saisree.ledger.ingestion.domain.MovementType;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;

public record SubmitEventCommand(
        String originEventId,
        String accountRef,
        MovementType movementType,
        BigDecimal amount,
        String currencyCode,
        Instant occurredAt,
        Map<String, Object> context
) {
}
