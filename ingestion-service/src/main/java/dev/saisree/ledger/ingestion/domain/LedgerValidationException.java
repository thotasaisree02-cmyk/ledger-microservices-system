package dev.saisree.ledger.ingestion.domain;

/** Raised when ledger-core-service rejects a posting with 400 Bad Request (invalid payload). */
public class LedgerValidationException extends RuntimeException {

    public LedgerValidationException(String message) {
        super(message);
    }
}
