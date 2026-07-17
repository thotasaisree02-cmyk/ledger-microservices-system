package dev.saisree.ledger.core.domain;

/** Raised when an {@code eventId} that was already committed against one ledger is resubmitted for another. */
public class EntryConflictException extends RuntimeException {

    public EntryConflictException(String externalEventId, String originalLedgerId, String requestedLedgerId) {
        super("eventId " + externalEventId + " already belongs to ledger " + originalLedgerId
                + " and cannot be reused for ledger " + requestedLedgerId);
    }
}
