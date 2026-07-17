package dev.saisree.ledger.core.adapter.in.web.dto;

import dev.saisree.ledger.core.domain.EntryType;
import dev.saisree.ledger.core.domain.port.inbound.LedgerHistoryView;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record LedgerDetailApiResponse(String ledgerId, BigDecimal balance, String currencyCode, List<EntrySummary> recentEntries) {

    public record EntrySummary(String externalEventId, EntryType movementType, BigDecimal amount, Instant occurredAt) {
    }

    public static LedgerDetailApiResponse from(LedgerHistoryView view) {
        List<EntrySummary> entries = view.recentEntries().stream()
                .map(e -> new EntrySummary(e.getExternalEventId(), e.getType(), e.getAmount(), e.getOccurredAt()))
                .toList();
        return new LedgerDetailApiResponse(view.ledgerId(), view.balance(), view.currencyCode(), entries);
    }
}
