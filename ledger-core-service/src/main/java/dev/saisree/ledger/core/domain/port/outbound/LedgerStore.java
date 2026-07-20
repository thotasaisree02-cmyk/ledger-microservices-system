package dev.saisree.ledger.core.domain.port.outbound;

import dev.saisree.ledger.core.domain.DuplicateEntryException;
import dev.saisree.ledger.core.domain.Ledger;
import dev.saisree.ledger.core.domain.LedgerEntry;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * Persistence SPI the application layer depends on, implemented by an adapter (JPA/H2 today).
 * The application core has no idea what's on the other side of this interface.
 */
public interface LedgerStore {

    Optional<Ledger> findLedger(String ledgerId);

    /**
     * Same as {@link #findLedger(String)} but takes a pessimistic write lock on the row for the
     * duration of the caller's transaction, so concurrent postings against the same ledger
     * serialize instead of racing on a stale in-memory balance.
     */
    Optional<Ledger> findLedgerForUpdate(String ledgerId);

    /**
     * Ensures a ledger row exists for {@code ledgerId}, creating it with a zero balance if it
     * doesn't. Runs in its own transaction: if two first-ever postings for the same brand-new
     * ledgerId race on the insert, the loser simply discovers the winner's row already exists
     * instead of failing - and, being isolated, that race never poisons the caller's transaction.
     */
    void createLedgerIfAbsent(String ledgerId, String currencyCode, Instant at);

    Optional<LedgerEntry> findEntryByExternalEventId(String externalEventId);

    List<LedgerEntry> recentEntries(String ledgerId, int limit);

    /**
     * Persists the ledger's new balance and the entry that produced it as one atomic unit.
     *
     * @throws DuplicateEntryException if a concurrent request already committed this eventId
     */
    LedgerEntry commitMovement(Ledger ledger, LedgerEntry entry);
}
