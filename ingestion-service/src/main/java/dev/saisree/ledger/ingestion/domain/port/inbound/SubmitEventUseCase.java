package dev.saisree.ledger.ingestion.domain.port.inbound;

public interface SubmitEventUseCase {

    SubmitEventOutcome submit(SubmitEventCommand command);
}
