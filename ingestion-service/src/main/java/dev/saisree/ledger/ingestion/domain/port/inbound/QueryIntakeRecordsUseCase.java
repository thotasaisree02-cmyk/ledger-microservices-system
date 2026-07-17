package dev.saisree.ledger.ingestion.domain.port.inbound;

import dev.saisree.ledger.ingestion.domain.IntakeRecord;

import java.util.List;

public interface QueryIntakeRecordsUseCase {

    IntakeRecord fetchByEventId(String eventId);

    List<IntakeRecord> listByAccount(String accountRef);
}
