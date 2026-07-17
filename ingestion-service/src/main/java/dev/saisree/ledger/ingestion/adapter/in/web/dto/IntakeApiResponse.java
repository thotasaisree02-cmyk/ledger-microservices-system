package dev.saisree.ledger.ingestion.adapter.in.web.dto;

import dev.saisree.ledger.ingestion.domain.IntakeRecord;
import dev.saisree.ledger.ingestion.domain.IntakeStatus;
import dev.saisree.ledger.ingestion.domain.MovementType;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;

public record IntakeApiResponse(
        String eventId,
        String accountId,
        MovementType type,
        BigDecimal amount,
        String currency,
        Instant eventTimestamp,
        Map<String, Object> metadata,
        IntakeStatus status,
        Instant receivedAt,
        Instant settledAt,
        String unresolvedReason,
        boolean duplicate
) {
    public static IntakeApiResponse from(IntakeRecord record, boolean duplicate) {
        return new IntakeApiResponse(
                record.getOriginEventId(),
                record.getAccountRef(),
                record.getMovementType(),
                record.getAmount(),
                record.getCurrencyCode(),
                record.getOccurredAt(),
                record.getContext(),
                record.getStatus(),
                record.getReceivedAt(),
                record.getSettledAt(),
                record.getUnresolvedReason(),
                duplicate
        );
    }
}
