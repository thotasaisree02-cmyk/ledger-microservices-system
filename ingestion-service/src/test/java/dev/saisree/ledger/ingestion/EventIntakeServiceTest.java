package dev.saisree.ledger.ingestion;

import dev.saisree.ledger.ingestion.application.EventIntakeService;
import dev.saisree.ledger.ingestion.domain.ConflictingDuplicateException;
import dev.saisree.ledger.ingestion.domain.IntakeRecord;
import dev.saisree.ledger.ingestion.domain.IntakeStatus;
import dev.saisree.ledger.ingestion.domain.LedgerUnavailableException;
import dev.saisree.ledger.ingestion.domain.MovementType;
import dev.saisree.ledger.ingestion.domain.port.inbound.SubmitEventCommand;
import dev.saisree.ledger.ingestion.domain.port.inbound.SubmitEventOutcome;
import dev.saisree.ledger.ingestion.domain.port.outbound.IntakeRecordRepository;
import dev.saisree.ledger.ingestion.domain.port.outbound.LedgerGateway;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit-level coverage for races that are impractical to reproduce deterministically over real
 * HTTP: a failed retry racing a concurrent confirmation of the same eventId, and a resubmission
 * with different transaction details for an eventId ingestion-service already has on file.
 */
class EventIntakeServiceTest {

    private final IntakeRecordRepository repository = mock(IntakeRecordRepository.class);
    private final LedgerGateway ledgerGateway = mock(LedgerGateway.class);
    private final EventIntakeService service = new EventIntakeService(repository, ledgerGateway, new SimpleMeterRegistry());

    @Test
    void failedRetryDoesNotDowngradeARecordConfirmedConcurrently() {
        Instant occurredAt = Instant.parse("2026-05-15T10:00:00Z");
        IntakeRecord unresolved = IntakeRecord.reconstitute(1L, "evt-race", "acct-1", MovementType.CREDIT,
                new BigDecimal("10.00"), "USD", occurredAt, Map.of(), IntakeStatus.UNRESOLVED,
                Instant.now(), Instant.now(), "previously unreachable");
        IntakeRecord confirmedByAnotherThread = IntakeRecord.reconstitute(1L, "evt-race", "acct-1", MovementType.CREDIT,
                new BigDecimal("10.00"), "USD", occurredAt, Map.of(), IntakeStatus.CONFIRMED,
                Instant.now(), Instant.now(), null);

        when(repository.findByOriginEventId("evt-race"))
                .thenReturn(Optional.of(unresolved))
                .thenReturn(Optional.of(confirmedByAnotherThread));
        when(ledgerGateway.postMovement(any())).thenThrow(new LedgerUnavailableException("timed out"));

        SubmitEventCommand command = new SubmitEventCommand("evt-race", "acct-1", MovementType.CREDIT,
                new BigDecimal("10.00"), "USD", occurredAt, Map.of());
        SubmitEventOutcome outcome = service.submit(command);

        assertThat(outcome.record().getStatus()).isEqualTo(IntakeStatus.CONFIRMED);
        verify(repository, never()).save(argThatHasStatus(IntakeStatus.UNRESOLVED));
    }

    @Test
    void resubmissionOfKnownEventIdWithDifferentPayloadIsRejected() {
        Instant occurredAt = Instant.parse("2026-05-15T10:00:00Z");
        IntakeRecord original = IntakeRecord.reconstitute(1L, "evt-known", "acct-1", MovementType.CREDIT,
                new BigDecimal("10.00"), "USD", occurredAt, Map.of(), IntakeStatus.CONFIRMED,
                Instant.now(), Instant.now(), null);
        when(repository.findByOriginEventId("evt-known")).thenReturn(Optional.of(original));

        SubmitEventCommand changedAmount = new SubmitEventCommand("evt-known", "acct-1", MovementType.CREDIT,
                new BigDecimal("99.00"), "USD", occurredAt, Map.of());

        assertThatThrownBy(() -> service.submit(changedAmount)).isInstanceOf(ConflictingDuplicateException.class);
    }

    private static IntakeRecord argThatHasStatus(IntakeStatus status) {
        return argThat(record -> record != null && record.getStatus() == status);
    }
}
