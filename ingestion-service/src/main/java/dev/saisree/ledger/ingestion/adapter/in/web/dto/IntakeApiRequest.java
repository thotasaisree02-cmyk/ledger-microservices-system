package dev.saisree.ledger.ingestion.adapter.in.web.dto;

import dev.saisree.ledger.ingestion.domain.MovementType;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;

/** Field names here follow the fixed upstream event payload contract from the exercise brief. */
public record IntakeApiRequest(
        @NotBlank(message = "eventId is required") String eventId,
        @NotBlank(message = "accountId is required") String accountId,
        @NotNull(message = "type is required") MovementType type,
        @NotNull(message = "amount is required")
        @DecimalMin(value = "0.0", inclusive = false, message = "amount must be greater than 0") BigDecimal amount,
        @NotBlank(message = "currency is required") String currency,
        @NotNull(message = "eventTimestamp is required") Instant eventTimestamp,
        Map<String, Object> metadata
) {
}
