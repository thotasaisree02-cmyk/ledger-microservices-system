package dev.saisree.ledger.ingestion.domain.port.outbound;

import dev.saisree.ledger.ingestion.domain.IntakeRecord;

import java.util.List;
import java.util.Optional;

public interface IntakeRecordRepository {

    Optional<IntakeRecord> findByOriginEventId(String originEventId);

    List<IntakeRecord> findByAccountRefOrderByOccurredAtAsc(String accountRef);

    /** @throws dev.saisree.ledger.ingestion.domain.DuplicateEventRaceException on a lost race against a concurrent insert */
    IntakeRecord save(IntakeRecord record);
}
