package dev.saisree.ledger.core.domain;

public class LedgerNotFoundException extends RuntimeException {

    public LedgerNotFoundException(String ledgerId) {
        super("No ledger exists for id: " + ledgerId);
    }
}
