package dev.saisree.ledger.ingestion.domain.port.outbound;

import dev.saisree.ledger.ingestion.domain.IntakeRecord;
import dev.saisree.ledger.ingestion.domain.LedgerUnavailableException;
import dev.saisree.ledger.ingestion.domain.port.inbound.LedgerBalanceSnapshot;

import java.math.BigDecimal;

/** Outbound port to ledger-core-service. The bulkhead/timeout resiliency lives in the adapter behind this. */
public interface LedgerGateway {

    /** @throws LedgerUnavailableException if the call can't complete */
    BigDecimal postMovement(IntakeRecord record);

    /** @throws LedgerUnavailableException if the call can't complete */
    LedgerBalanceSnapshot fetchBalance(String accountRef);
}
