package dev.saisree.ledger.core.application;

import dev.saisree.ledger.core.domain.Ledger;
import dev.saisree.ledger.core.domain.LedgerEntry;
import dev.saisree.ledger.core.domain.LedgerNotFoundException;
import dev.saisree.ledger.core.domain.port.inbound.LedgerBalanceView;
import dev.saisree.ledger.core.domain.port.inbound.LedgerHistoryView;
import dev.saisree.ledger.core.domain.port.inbound.ViewLedgerUseCase;
import dev.saisree.ledger.core.domain.port.outbound.LedgerStore;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;

@Service
public class LedgerViewService implements ViewLedgerUseCase {

    private final LedgerStore store;

    public LedgerViewService(LedgerStore store) {
        this.store = store;
    }

    @Override
    public LedgerBalanceView balanceOf(String ledgerId) {
        Ledger ledger = requireLedger(ledgerId);
        return new LedgerBalanceView(ledger.getLedgerId(), ledger.getBalance(), ledger.getCurrencyCode(), Instant.now());
    }

    @Override
    public LedgerHistoryView historyOf(String ledgerId) {
        Ledger ledger = requireLedger(ledgerId);
        List<LedgerEntry> entries = store.recentEntries(ledgerId, 50);
        return new LedgerHistoryView(ledger.getLedgerId(), ledger.getBalance(), ledger.getCurrencyCode(), entries);
    }

    private Ledger requireLedger(String ledgerId) {
        return store.findLedger(ledgerId).orElseThrow(() -> new LedgerNotFoundException(ledgerId));
    }
}
