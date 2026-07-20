package dev.saisree.ledger.core.domain;

/** Raised when an already-posted {@code externalEventId} is resubmitted with different transaction details. */
public class ConflictingDuplicateException extends RuntimeException {

    public ConflictingDuplicateException(String externalEventId) {
        super("eventId " + externalEventId + " was already posted with different transaction details "
                + "(type/amount/currency/occurredAt must match exactly to be treated as a duplicate)");
    }
}
