package dev.saisree.ledger.core.application;

import dev.saisree.ledger.core.domain.ConflictingDuplicateException;
import dev.saisree.ledger.core.domain.CurrencyMismatchException;
import dev.saisree.ledger.core.domain.DuplicateEntryException;
import dev.saisree.ledger.core.domain.EntryConflictException;
import dev.saisree.ledger.core.domain.Ledger;
import dev.saisree.ledger.core.domain.LedgerEntry;
import dev.saisree.ledger.core.domain.port.inbound.PostEntryCommand;
import dev.saisree.ledger.core.domain.port.inbound.PostLedgerEntryUseCase;
import dev.saisree.ledger.core.domain.port.inbound.PostingOutcome;
import dev.saisree.ledger.core.domain.port.outbound.LedgerStore;
import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;

@Service
public class LedgerPostingService implements PostLedgerEntryUseCase {

    private static final Logger log = LoggerFactory.getLogger(LedgerPostingService.class);

    private final LedgerStore store;
    private final MeterRegistry meterRegistry;

    public LedgerPostingService(LedgerStore store, MeterRegistry meterRegistry) {
        this.store = store;
        this.meterRegistry = meterRegistry;
    }

    @Override
    @Transactional
    public PostingOutcome post(PostEntryCommand command) {
        Optional<LedgerEntry> existing = store.findEntryByExternalEventId(command.externalEventId());
        if (existing.isPresent()) {
            log.info("eventId {} already posted, returning existing outcome", command.externalEventId());
            return outcomeForExisting(command, existing.get());
        }

        // Pessimistic write lock on the ledger row: concurrent posts against the same ledgerId
        // serialize on this lock for the rest of the transaction, so the balance read below is
        // never stale by the time it's written back - no lost updates, no retry loop needed.
        // A lock can only be taken on a row that exists, so a brand-new ledgerId is created (if
        // it isn't already there) in its own isolated transaction first - that keeps a lost
        // creation race between two concurrent first-ever postings from poisoning this one.
        Optional<Ledger> existingLedger = store.findLedgerForUpdate(command.ledgerId());
        Ledger ledger;
        if (existingLedger.isPresent()) {
            ledger = existingLedger.get();
        } else {
            try {
                store.createLedgerIfAbsent(command.ledgerId(), command.currencyCode(), Instant.now());
            } catch (DataIntegrityViolationException raceLost) {
                // a concurrent request created this ledger first in its own isolated transaction;
                // that transaction rolled back cleanly on its own and never touched this one, so
                // it's safe to just re-read the row it created below
            }
            ledger = store.findLedgerForUpdate(command.ledgerId())
                    .orElseThrow(() -> new IllegalStateException("ledger " + command.ledgerId() + " must exist after createLedgerIfAbsent"));
        }

        if (!ledger.getCurrencyCode().equals(command.currencyCode())) {
            throw new CurrencyMismatchException(command.ledgerId(), ledger.getCurrencyCode(), command.currencyCode());
        }

        Instant postedAt = Instant.now();
        ledger.apply(command.type(), command.amount(), postedAt);
        LedgerEntry candidate = new LedgerEntry(null, command.externalEventId(), command.ledgerId(),
                command.type(), command.amount(), command.currencyCode(), command.occurredAt(), postedAt);

        try {
            LedgerEntry committed = store.commitMovement(ledger, candidate);
            meterRegistry.counter("ledger.entries.posted", "type", command.type().name()).increment();
            log.info("posted entry eventId={} ledgerId={} type={} balanceAfter={}",
                    command.externalEventId(), command.ledgerId(), command.type(), ledger.getBalance());
            return new PostingOutcome(committed, ledger.getBalance(), false);
        } catch (DuplicateEntryException raceLost) {
            LedgerEntry winner = store.findEntryByExternalEventId(command.externalEventId())
                    .orElseThrow(() -> raceLost);
            return outcomeForExisting(command, winner);
        }
    }

    private PostingOutcome outcomeForExisting(PostEntryCommand command, LedgerEntry existing) {
        if (!existing.getLedgerId().equals(command.ledgerId())) {
            throw new EntryConflictException(existing.getExternalEventId(), existing.getLedgerId(), command.ledgerId());
        }
        if (!isExactDuplicate(existing, command)) {
            throw new ConflictingDuplicateException(existing.getExternalEventId());
        }
        meterRegistry.counter("ledger.entries.duplicate").increment();
        BigDecimal currentBalance = store.findLedger(command.ledgerId())
                .map(Ledger::getBalance)
                .orElse(BigDecimal.ZERO);
        return new PostingOutcome(existing, currentBalance, true);
    }

    private static boolean isExactDuplicate(LedgerEntry existing, PostEntryCommand command) {
        return existing.getType() == command.type()
                && existing.getAmount().compareTo(command.amount()) == 0
                && existing.getCurrencyCode().equals(command.currencyCode())
                && existing.getOccurredAt().equals(command.occurredAt());
    }
}
