package dev.saisree.ledger.core.adapter.out.persistence;

import dev.saisree.ledger.core.domain.DuplicateEntryException;
import dev.saisree.ledger.core.domain.Ledger;
import dev.saisree.ledger.core.domain.LedgerEntry;
import dev.saisree.ledger.core.domain.port.outbound.LedgerStore;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * Adapter plugging the JPA/H2 world into the {@link LedgerStore} port. All domain <-> record
 * mapping lives here so nothing outside this package (or the application core) knows JPA exists.
 */
@Component
class JpaLedgerStoreAdapter implements LedgerStore {

    private final LedgerJpaRepository ledgerRepository;
    private final LedgerEntryJpaRepository entryRepository;

    JpaLedgerStoreAdapter(LedgerJpaRepository ledgerRepository, LedgerEntryJpaRepository entryRepository) {
        this.ledgerRepository = ledgerRepository;
        this.entryRepository = entryRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Ledger> findLedger(String ledgerId) {
        return ledgerRepository.findById(ledgerId).map(JpaLedgerStoreAdapter::toDomainLedger);
    }

    @Override
    @Transactional
    public Optional<Ledger> findLedgerForUpdate(String ledgerId) {
        return ledgerRepository.findWithLockByLedgerId(ledgerId).map(JpaLedgerStoreAdapter::toDomainLedger);
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void createLedgerIfAbsent(String ledgerId, String currencyCode, Instant at) {
        // Deliberately does not catch DataIntegrityViolationException here: once a flush fails,
        // Hibernate marks this transaction rollback-only regardless of whether the exception is
        // caught, so swallowing it here would still surface as UnexpectedRollbackException at
        // commit. Letting it propagate rolls back this isolated transaction cleanly; the caller
        // (running in its own, unaffected transaction) is what catches and ignores it.
        if (ledgerRepository.existsById(ledgerId)) {
            return;
        }
        ledgerRepository.saveAndFlush(new LedgerJpaRecord(ledgerId, BigDecimal.ZERO, currencyCode, at, at));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<LedgerEntry> findEntryByExternalEventId(String externalEventId) {
        return entryRepository.findByExternalEventId(externalEventId).map(JpaLedgerStoreAdapter::toDomainEntry);
    }

    @Override
    @Transactional(readOnly = true)
    public List<LedgerEntry> recentEntries(String ledgerId, int limit) {
        return entryRepository.findTop50ByLedgerIdOrderByOccurredAtDesc(ledgerId).stream()
                .map(JpaLedgerStoreAdapter::toDomainEntry)
                .toList();
    }

    @Override
    @Transactional
    public LedgerEntry commitMovement(Ledger ledger, LedgerEntry entry) {
        LedgerJpaRecord ledgerRecord = ledgerRepository.findById(ledger.getLedgerId())
                .orElseGet(() -> new LedgerJpaRecord(ledger.getLedgerId(), ledger.getBalance(),
                        ledger.getCurrencyCode(), ledger.getOpenedAt(), ledger.getLastMovementAt()));
        ledgerRecord.setBalance(ledger.getBalance());
        ledgerRecord.setLastMovementAt(ledger.getLastMovementAt());
        ledgerRepository.save(ledgerRecord);

        LedgerEntryJpaRecord entryRecord = new LedgerEntryJpaRecord(entry.getExternalEventId(), entry.getLedgerId(),
                entry.getType(), entry.getAmount(), entry.getCurrencyCode(), entry.getOccurredAt(), entry.getPostedAt());
        try {
            LedgerEntryJpaRecord saved = entryRepository.save(entryRecord);
            return toDomainEntry(saved);
        } catch (DataIntegrityViolationException ex) {
            throw new DuplicateEntryException(entry.getExternalEventId(), ex);
        }
    }

    private static Ledger toDomainLedger(LedgerJpaRecord record) {
        return Ledger.reconstitute(record.getLedgerId(), record.getBalance(), record.getCurrencyCode(),
                record.getOpenedAt(), record.getLastMovementAt());
    }

    private static LedgerEntry toDomainEntry(LedgerEntryJpaRecord record) {
        return new LedgerEntry(record.getSequence(), record.getExternalEventId(), record.getLedgerId(),
                record.getType(), record.getAmount(), record.getCurrencyCode(), record.getOccurredAt(), record.getPostedAt());
    }
}
