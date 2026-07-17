package dev.saisree.ledger.core.domain.port.inbound;

public interface ViewLedgerUseCase {

    LedgerBalanceView balanceOf(String ledgerId);

    LedgerHistoryView historyOf(String ledgerId);
}
