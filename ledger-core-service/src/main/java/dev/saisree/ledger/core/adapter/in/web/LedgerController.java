package dev.saisree.ledger.core.adapter.in.web;

import dev.saisree.ledger.core.adapter.in.web.dto.BalanceApiResponse;
import dev.saisree.ledger.core.adapter.in.web.dto.LedgerDetailApiResponse;
import dev.saisree.ledger.core.adapter.in.web.dto.PostEntryApiRequest;
import dev.saisree.ledger.core.adapter.in.web.dto.PostEntryApiResponse;
import dev.saisree.ledger.core.domain.port.inbound.PostEntryCommand;
import dev.saisree.ledger.core.domain.port.inbound.PostLedgerEntryUseCase;
import dev.saisree.ledger.core.domain.port.inbound.PostingOutcome;
import dev.saisree.ledger.core.domain.port.inbound.ViewLedgerUseCase;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Inbound adapter: translates HTTP to use-case calls. Path shapes here follow the Account
 * Service contract from the exercise brief (`/accounts/{accountId}/...`) even though the
 * domain itself talks about "ledgers" rather than "accounts".
 */
@RestController
@RequestMapping("/accounts")
public class LedgerController {

    private final PostLedgerEntryUseCase postLedgerEntryUseCase;
    private final ViewLedgerUseCase viewLedgerUseCase;

    public LedgerController(PostLedgerEntryUseCase postLedgerEntryUseCase, ViewLedgerUseCase viewLedgerUseCase) {
        this.postLedgerEntryUseCase = postLedgerEntryUseCase;
        this.viewLedgerUseCase = viewLedgerUseCase;
    }

    @PostMapping("/{accountId}/transactions")
    public ResponseEntity<PostEntryApiResponse> postTransaction(@PathVariable String accountId,
                                                                  @Valid @RequestBody PostEntryApiRequest request) {
        PostEntryCommand command = new PostEntryCommand(accountId, request.externalEventId(), request.movementType(),
                request.amount(), request.currencyCode(), request.occurredAt());
        PostingOutcome outcome = postLedgerEntryUseCase.post(command);
        HttpStatus status = outcome.alreadyPosted() ? HttpStatus.OK : HttpStatus.CREATED;
        return ResponseEntity.status(status).body(PostEntryApiResponse.from(outcome));
    }

    @GetMapping("/{accountId}/balance")
    public BalanceApiResponse getBalance(@PathVariable String accountId) {
        return BalanceApiResponse.from(viewLedgerUseCase.balanceOf(accountId));
    }

    @GetMapping("/{accountId}")
    public LedgerDetailApiResponse getLedger(@PathVariable String accountId) {
        return LedgerDetailApiResponse.from(viewLedgerUseCase.historyOf(accountId));
    }
}
