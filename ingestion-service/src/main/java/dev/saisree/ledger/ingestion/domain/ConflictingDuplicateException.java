package dev.saisree.ledger.ingestion.domain;

/** Raised when an already-received {@code originEventId} is resubmitted with different event details. */
public class ConflictingDuplicateException extends RuntimeException {

    public ConflictingDuplicateException(String originEventId) {
        super("eventId " + originEventId + " was already received with different event details "
                + "(accountId/type/amount/currency/eventTimestamp must match exactly to be treated as a duplicate)");
    }
}
