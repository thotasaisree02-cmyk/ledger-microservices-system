package dev.saisree.ledger.core.domain.port.outbound;

import dev.saisree.ledger.core.domain.DuplicateEntryException;
import dev.saisree.ledger.core.domain.Ledger;
import dev.saisree.ledger.core.domain.LedgerEntry;

import java.util.List;
import java.util.Optional;

/**
 * Persistence SPI the application layer depends on, implemented by an adapter (JPA/H2 today).
 * The application core has no idea what's on the other side of this interface.
 */
public interface LedgerStore {

    Optional<Ledger> findLedger(String ledgerId);

    Optional<LedgerEntry> findEntryByExternalEventId(String externalEventId);

    List<LedgerEntry> recentEntries(String ledgerId, int limit);

    /**
     * Persists the ledger's new balance and the entry that produced it as one atomic unit.
     *
     * @throws DuplicateEntryException if a concurrent request already committed this eventId
     */
    LedgerEntry commitMovement(Ledger ledger, LedgerEntry entry);
}
