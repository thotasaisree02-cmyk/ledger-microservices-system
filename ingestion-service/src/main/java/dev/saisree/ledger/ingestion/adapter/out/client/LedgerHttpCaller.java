package dev.saisree.ledger.ingestion.adapter.out.client;

import dev.saisree.ledger.ingestion.domain.IntakeRecord;
import dev.saisree.ledger.ingestion.domain.LedgerAccountNotFoundException;
import dev.saisree.ledger.ingestion.domain.LedgerConflictException;
import dev.saisree.ledger.ingestion.domain.LedgerUnavailableException;
import dev.saisree.ledger.ingestion.domain.LedgerValidationException;
import dev.saisree.ledger.ingestion.domain.port.inbound.LedgerBalanceSnapshot;
import io.github.resilience4j.bulkhead.annotation.Bulkhead;
import io.github.resilience4j.timelimiter.annotation.TimeLimiter;
import io.micrometer.context.ContextSnapshot;
import io.micrometer.context.ContextSnapshotFactory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.util.concurrent.CompletableFuture;

/**
 * Holds the actual bulkhead/timeout-wrapped calls as a bean separate from
 * {@link HttpLedgerGatewayAdapter}. Resilience4j's annotations are applied via a Spring AOP
 * proxy, which only intercepts calls that arrive from *outside* the bean - keeping these methods
 * on their own bean (rather than called via {@code this.} from the adapter) is what makes the
 * bulkhead and timeout actually take effect instead of silently no-op'ing.
 */
@Component
class LedgerHttpCaller {

    private static final Logger log = LoggerFactory.getLogger(LedgerHttpCaller.class);
    private static final String RESILIENCE_INSTANCE = "ledgerGateway";
    private static final ContextSnapshotFactory CONTEXT_SNAPSHOTS = ContextSnapshotFactory.builder().build();

    private final RestClient restClient;

    LedgerHttpCaller(RestClient ledgerCoreRestClient) {
        this.restClient = ledgerCoreRestClient;
    }

    @Bulkhead(name = RESILIENCE_INSTANCE, type = Bulkhead.Type.THREADPOOL, fallbackMethod = "postMovementFallback")
    @TimeLimiter(name = RESILIENCE_INSTANCE, fallbackMethod = "postMovementFallback")
    public CompletableFuture<BigDecimal> postMovementAsync(IntakeRecord record) {
        // The bulkhead runs this on its own worker thread, not the request thread, so the active
        // trace context has to be captured here and restored inside the task or the outbound call
        // to ledger-core-service would start a disconnected trace instead of a child span.
        ContextSnapshot snapshot = CONTEXT_SNAPSHOTS.captureAll();
        return CompletableFuture.supplyAsync(() -> {
            try (ContextSnapshot.Scope ignored = snapshot.setThreadLocals()) {
                LedgerPostRequestPayload payload = new LedgerPostRequestPayload(record.getOriginEventId(),
                        record.getMovementType().name(), record.getAmount(), record.getCurrencyCode(), record.getOccurredAt());
                LedgerPostResponsePayload response = restClient.post()
                        .uri("/accounts/{accountId}/transactions", record.getAccountRef())
                        .body(payload)
                        .retrieve()
                        .body(LedgerPostResponsePayload.class);
                return response.balance();
            } catch (HttpClientErrorException.Conflict conflict) {
                throw new LedgerConflictException(messageFrom(conflict));
            } catch (HttpClientErrorException.BadRequest badRequest) {
                throw new LedgerValidationException(messageFrom(badRequest));
            }
        });
    }

    private static String messageFrom(HttpClientErrorException ex) {
        String body = ex.getResponseBodyAsString();
        return (body == null || body.isBlank()) ? ex.getMessage() : body;
    }

    @SuppressWarnings("unused")
    private CompletableFuture<BigDecimal> postMovementFallback(IntakeRecord record, Throwable t) {
        return failedFuture(record.getAccountRef(), t);
    }

    @Bulkhead(name = RESILIENCE_INSTANCE, type = Bulkhead.Type.THREADPOOL, fallbackMethod = "fetchBalanceFallback")
    @TimeLimiter(name = RESILIENCE_INSTANCE, fallbackMethod = "fetchBalanceFallback")
    public CompletableFuture<LedgerBalanceSnapshot> fetchBalanceAsync(String accountRef) {
        ContextSnapshot snapshot = CONTEXT_SNAPSHOTS.captureAll();
        return CompletableFuture.supplyAsync(() -> {
            try (ContextSnapshot.Scope ignored = snapshot.setThreadLocals()) {
                LedgerBalanceResponsePayload response = restClient.get()
                        .uri("/accounts/{accountId}/balance", accountRef)
                        .retrieve()
                        .body(LedgerBalanceResponsePayload.class);
                return new LedgerBalanceSnapshot(response.ledgerId(), response.balance(), response.currencyCode(), response.asOf());
            } catch (HttpClientErrorException.NotFound notFound) {
                throw new LedgerAccountNotFoundException(accountRef);
            }
        });
    }

    @SuppressWarnings("unused")
    private CompletableFuture<LedgerBalanceSnapshot> fetchBalanceFallback(String accountRef, Throwable t) {
        return failedFuture(accountRef, t);
    }

    private <T> CompletableFuture<T> failedFuture(String accountRef, Throwable t) {
        log.warn("ledger-core-service call did not complete for accountRef={}: {}", accountRef, t.toString());
        CompletableFuture<T> failed = new CompletableFuture<>();
        failed.completeExceptionally(translate(t));
        return failed;
    }

    static RuntimeException translate(Throwable t) {
        if (t instanceof LedgerAccountNotFoundException notFound) {
            return notFound;
        }
        if (t instanceof LedgerConflictException conflict) {
            return conflict;
        }
        if (t instanceof LedgerValidationException invalid) {
            return invalid;
        }
        // already translated by a previous call on this same failure (e.g. the bulkhead fallback
        // translating it before it comes back around through ExecutionException) - pass it through
        // as-is instead of re-wrapping and compounding the message on every hop
        if (t instanceof LedgerUnavailableException unavailable) {
            return unavailable;
        }
        return new LedgerUnavailableException("ledger-core-service is unavailable: " + t.getMessage(), t);
    }
}
