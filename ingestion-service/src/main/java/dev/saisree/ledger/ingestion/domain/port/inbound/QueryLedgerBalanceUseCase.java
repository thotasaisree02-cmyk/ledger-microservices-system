package dev.saisree.ledger.ingestion.domain.port.inbound;

public interface QueryLedgerBalanceUseCase {

    LedgerBalanceSnapshot fetchBalance(String accountRef);
}
