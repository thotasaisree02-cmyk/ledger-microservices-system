package dev.saisree.ledger.core.domain;

/** Raised by the outbound store adapter when a concurrent post loses a race on {@code externalEventId}. */
public class DuplicateEntryException extends RuntimeException {

    public DuplicateEntryException(String externalEventId, Throwable cause) {
        super("A movement for eventId " + externalEventId + " was already committed by a concurrent request", cause);
    }
}
