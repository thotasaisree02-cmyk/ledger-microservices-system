package dev.saisree.ledger.core.domain;

/** Raised when a transaction's currency differs from the currency an existing account was opened in. */
public class CurrencyMismatchException extends RuntimeException {

    public CurrencyMismatchException(String ledgerId, String accountCurrency, String requestedCurrency) {
        super("Account " + ledgerId + " is denominated in " + accountCurrency
                + " and cannot accept a " + requestedCurrency + " transaction");
    }
}
