package dev.saisree.ledger.ingestion.domain;

public class LedgerAccountNotFoundException extends RuntimeException {

    public LedgerAccountNotFoundException(String accountRef) {
        super("Ledger account not found: " + accountRef);
    }
}
