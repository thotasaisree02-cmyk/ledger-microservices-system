package dev.saisree.ledger.core.application;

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
import org.springframework.stereotype.Service;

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
    public PostingOutcome post(PostEntryCommand command) {
        Optional<LedgerEntry> existing = store.findEntryByExternalEventId(command.externalEventId());
        if (existing.isPresent()) {
            log.info("eventId {} already posted, returning existing outcome", command.externalEventId());
            return outcomeForExisting(command.ledgerId(), existing.get());
        }

        Ledger ledger = store.findLedger(command.ledgerId())
                .orElseGet(() -> Ledger.open(command.ledgerId(), command.currencyCode(), Instant.now()));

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
            return outcomeForExisting(command.ledgerId(), winner);
        }
    }

    private PostingOutcome outcomeForExisting(String requestedLedgerId, LedgerEntry existing) {
        if (!existing.getLedgerId().equals(requestedLedgerId)) {
            throw new EntryConflictException(existing.getExternalEventId(), existing.getLedgerId(), requestedLedgerId);
        }
        meterRegistry.counter("ledger.entries.duplicate").increment();
        BigDecimal currentBalance = store.findLedger(requestedLedgerId)
                .map(Ledger::getBalance)
                .orElse(BigDecimal.ZERO);
        return new PostingOutcome(existing, currentBalance, true);
    }
}
