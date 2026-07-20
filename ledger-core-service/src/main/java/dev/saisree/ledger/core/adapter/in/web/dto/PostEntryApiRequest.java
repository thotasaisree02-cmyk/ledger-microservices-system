package dev.saisree.ledger.core.adapter.in.web.dto;

import dev.saisree.ledger.core.domain.EntryType;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

import java.math.BigDecimal;
import java.time.Instant;

public record PostEntryApiRequest(
        @NotBlank(message = "externalEventId is required") String externalEventId,
        @NotNull(message = "movementType is required") EntryType movementType,
        @NotNull(message = "amount is required")
        @DecimalMin(value = "0.0", inclusive = false, message = "amount must be greater than 0")
        @Digits(integer = 15, fraction = 2, message = "amount must have at most 15 integer digits and 2 decimal places")
        BigDecimal amount,
        @NotBlank(message = "currencyCode is required")
        @Pattern(regexp = "^[A-Z]{3}$", message = "currencyCode must be a 3-letter ISO 4217 code, e.g. USD")
        String currencyCode,
        @NotNull(message = "occurredAt is required") Instant occurredAt
) {
}
