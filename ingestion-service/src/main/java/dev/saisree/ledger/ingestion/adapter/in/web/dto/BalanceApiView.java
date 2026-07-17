package dev.saisree.ledger.ingestion.adapter.in.web.dto;

import dev.saisree.ledger.ingestion.domain.port.inbound.LedgerBalanceSnapshot;

import java.math.BigDecimal;
import java.time.Instant;

public record BalanceApiView(String accountId, BigDecimal balance, String currency, Instant asOf) {

    public static BalanceApiView from(LedgerBalanceSnapshot snapshot) {
        return new BalanceApiView(snapshot.accountRef(), snapshot.balance(), snapshot.currencyCode(), snapshot.asOf());
    }
}
