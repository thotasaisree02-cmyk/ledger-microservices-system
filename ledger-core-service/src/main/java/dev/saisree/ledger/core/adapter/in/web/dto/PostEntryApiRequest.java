package dev.saisree.ledger.core.adapter.in.web.dto;

import dev.saisree.ledger.core.domain.EntryType;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.Instant;

public record PostEntryApiRequest(
        @NotBlank(message = "externalEventId is required") String externalEventId,
        @NotNull(message = "movementType is required") EntryType movementType,
        @NotNull(message = "amount is required")
        @DecimalMin(value = "0.0", inclusive = false, message = "amount must be greater than 0") BigDecimal amount,
        @NotBlank(message = "currencyCode is required") String currencyCode,
        @NotNull(message = "occurredAt is required") Instant occurredAt
) {
}
