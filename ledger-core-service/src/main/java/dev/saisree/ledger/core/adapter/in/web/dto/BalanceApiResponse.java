package dev.saisree.ledger.core.adapter.in.web.dto;

import dev.saisree.ledger.core.domain.port.inbound.LedgerBalanceView;

import java.math.BigDecimal;
import java.time.Instant;

public record BalanceApiResponse(String ledgerId, BigDecimal balance, String currencyCode, Instant asOf) {

    public static BalanceApiResponse from(LedgerBalanceView view) {
        return new BalanceApiResponse(view.ledgerId(), view.balance(), view.currencyCode(), view.asOf());
    }
}
