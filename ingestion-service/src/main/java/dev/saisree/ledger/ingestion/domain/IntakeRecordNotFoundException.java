package dev.saisree.ledger.ingestion.domain;

public class IntakeRecordNotFoundException extends RuntimeException {

    public IntakeRecordNotFoundException(String eventId) {
        super("No record was ever received for eventId: " + eventId);
    }
}
