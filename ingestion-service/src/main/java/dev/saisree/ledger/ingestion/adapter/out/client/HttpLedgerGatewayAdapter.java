package dev.saisree.ledger.ingestion.adapter.out.client;

import dev.saisree.ledger.ingestion.domain.IntakeRecord;
import dev.saisree.ledger.ingestion.domain.LedgerUnavailableException;
import dev.saisree.ledger.ingestion.domain.port.inbound.LedgerBalanceSnapshot;
import dev.saisree.ledger.ingestion.domain.port.outbound.LedgerGateway;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;

/**
 * Outbound adapter to ledger-core-service. The actual bulkhead/timeout-isolated HTTP calls live
 * in {@link LedgerHttpCaller}; this class just awaits them and translates the outcome for the
 * {@link LedgerGateway} port's synchronous contract.
 */
@Component
public class HttpLedgerGatewayAdapter implements LedgerGateway {

    private final LedgerHttpCaller caller;

    public HttpLedgerGatewayAdapter(LedgerHttpCaller caller) {
        this.caller = caller;
    }

    @Override
    public BigDecimal postMovement(IntakeRecord record) {
        return awaitOrTranslate(caller.postMovementAsync(record));
    }

    @Override
    public LedgerBalanceSnapshot fetchBalance(String accountRef) {
        return awaitOrTranslate(caller.fetchBalanceAsync(accountRef));
    }

    private <T> T awaitOrTranslate(CompletableFuture<T> future) {
        try {
            return future.get();
        } catch (ExecutionException e) {
            throw LedgerHttpCaller.translate(e.getCause());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new LedgerUnavailableException("interrupted while waiting on ledger-core-service", e);
        }
    }
}
