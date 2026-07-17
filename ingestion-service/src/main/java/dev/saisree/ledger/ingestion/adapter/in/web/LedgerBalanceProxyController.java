package dev.saisree.ledger.ingestion.adapter.in.web;

import dev.saisree.ledger.ingestion.adapter.in.web.dto.BalanceApiView;
import dev.saisree.ledger.ingestion.domain.port.inbound.QueryLedgerBalanceUseCase;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Not listed among the ingestion-service endpoints in the exercise brief's own table, but the
 * Graceful Degradation requirement expects a clear error from balance queries when the ledger
 * service is unreachable — and since ledger-core-service is internal-only, this has to be the
 * client's only way to reach it.
 */
@RestController
@RequestMapping("/accounts")
public class LedgerBalanceProxyController {

    private final QueryLedgerBalanceUseCase queryLedgerBalanceUseCase;

    public LedgerBalanceProxyController(QueryLedgerBalanceUseCase queryLedgerBalanceUseCase) {
        this.queryLedgerBalanceUseCase = queryLedgerBalanceUseCase;
    }

    @GetMapping("/{accountId}/balance")
    public BalanceApiView getBalance(@PathVariable String accountId) {
        return BalanceApiView.from(queryLedgerBalanceUseCase.fetchBalance(accountId));
    }
}
