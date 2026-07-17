package dev.saisree.ledger.ingestion.application;

import dev.saisree.ledger.ingestion.domain.DuplicateEventRaceException;
import dev.saisree.ledger.ingestion.domain.IntakeRecord;
import dev.saisree.ledger.ingestion.domain.LedgerUnavailableException;
import dev.saisree.ledger.ingestion.domain.port.inbound.SubmitEventCommand;
import dev.saisree.ledger.ingestion.domain.port.inbound.SubmitEventOutcome;
import dev.saisree.ledger.ingestion.domain.port.inbound.SubmitEventUseCase;
import dev.saisree.ledger.ingestion.domain.port.outbound.IntakeRecordRepository;
import dev.saisree.ledger.ingestion.domain.port.outbound.LedgerGateway;
import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;

@Service
public class EventIntakeService implements SubmitEventUseCase {

    private static final Logger log = LoggerFactory.getLogger(EventIntakeService.class);

    private final IntakeRecordRepository repository;
    private final LedgerGateway ledgerGateway;
    private final MeterRegistry meterRegistry;

    public EventIntakeService(IntakeRecordRepository repository, LedgerGateway ledgerGateway, MeterRegistry meterRegistry) {
        this.repository = repository;
        this.ledgerGateway = ledgerGateway;
        this.meterRegistry = meterRegistry;
    }

    @Override
    public SubmitEventOutcome submit(SubmitEventCommand command) {
        Optional<IntakeRecord> existing = repository.findByOriginEventId(command.originEventId());
        if (existing.isPresent()) {
            return retryOrAcknowledgeDuplicate(existing.get());
        }

        IntakeRecord fresh = IntakeRecord.receive(command.originEventId(), command.accountRef(), command.movementType(),
                command.amount(), command.currencyCode(), command.occurredAt(), command.context(), Instant.now());

        IntakeRecord persisted;
        try {
            persisted = repository.save(fresh);
        } catch (DuplicateEventRaceException raceLost) {
            IntakeRecord winner = repository.findByOriginEventId(command.originEventId()).orElseThrow(() -> raceLost);
            return retryOrAcknowledgeDuplicate(winner);
        }

        meterRegistry.counter("intake.events.received").increment();
        return new SubmitEventOutcome(settle(persisted), false);
    }

    private SubmitEventOutcome retryOrAcknowledgeDuplicate(IntakeRecord record) {
        if (record.isSettled()) {
            meterRegistry.counter("intake.events.duplicate").increment();
            log.info("duplicate eventId={} accountRef={}", record.getOriginEventId(), record.getAccountRef());
            return new SubmitEventOutcome(record, true);
        }
        log.info("retrying unresolved intake eventId={} accountRef={} priorStatus={}",
                record.getOriginEventId(), record.getAccountRef(), record.getStatus());
        return new SubmitEventOutcome(settle(record), true);
    }

    private IntakeRecord settle(IntakeRecord record) {
        try {
            BigDecimal balanceAfter = ledgerGateway.postMovement(record);
            record.markConfirmed(Instant.now());
            IntakeRecord saved = repository.save(record);
            meterRegistry.counter("intake.events.confirmed").increment();
            log.info("confirmed eventId={} accountRef={} balanceAfter={}",
                    record.getOriginEventId(), record.getAccountRef(), balanceAfter);
            return saved;
        } catch (LedgerUnavailableException unresolved) {
            record.markUnresolved(unresolved.getMessage(), Instant.now());
            repository.save(record);
            meterRegistry.counter("intake.events.unresolved").increment();
            log.warn("could not confirm eventId={} accountRef={}: {}",
                    record.getOriginEventId(), record.getAccountRef(), unresolved.toString());
            throw unresolved;
        }
    }
}
