package dev.saisree.ledger.ingestion.domain.port.inbound;

import dev.saisree.ledger.ingestion.domain.IntakeRecord;

public record SubmitEventOutcome(IntakeRecord record, boolean duplicate) {
}
