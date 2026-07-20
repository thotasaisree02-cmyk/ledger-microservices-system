package dev.saisree.ledger.ingestion.domain;

/** Raised when ledger-core-service rejects a posting with 409 Conflict (duplicate mismatch or currency mismatch). */
public class LedgerConflictException extends RuntimeException {

    public LedgerConflictException(String message) {
        super(message);
    }
}
