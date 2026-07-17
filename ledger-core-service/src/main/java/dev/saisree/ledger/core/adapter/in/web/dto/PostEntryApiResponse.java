package dev.saisree.ledger.core.adapter.in.web.dto;

import dev.saisree.ledger.core.domain.EntryType;
import dev.saisree.ledger.core.domain.port.inbound.PostingOutcome;

import java.math.BigDecimal;

public record PostEntryApiResponse(
        String externalEventId,
        String ledgerId,
        EntryType movementType,
        BigDecimal amount,
        String currencyCode,
        BigDecimal balance,
        boolean alreadyPosted
) {
    public static PostEntryApiResponse from(PostingOutcome outcome) {
        return new PostEntryApiResponse(
                outcome.entry().getExternalEventId(),
                outcome.entry().getLedgerId(),
                outcome.entry().getType(),
                outcome.entry().getAmount(),
                outcome.entry().getCurrencyCode(),
                outcome.balanceAfter(),
                outcome.alreadyPosted()
        );
    }
}
