package dev.saisree.ledger.ingestion.domain;

/** Raised by {@link dev.saisree.ledger.ingestion.domain.port.outbound.IntakeRecordRepository#save} on a lost race. */
public class DuplicateEventRaceException extends RuntimeException {

    public DuplicateEventRaceException(String originEventId, Throwable cause) {
        super("A record for eventId " + originEventId + " was already inserted by a concurrent request", cause);
    }
}
