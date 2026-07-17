package dev.saisree.ledger.ingestion.domain;

/** Mirrors the CREDIT/DEBIT contract values fixed by the upstream event payload spec. */
public enum MovementType {
    CREDIT,
    DEBIT
}
