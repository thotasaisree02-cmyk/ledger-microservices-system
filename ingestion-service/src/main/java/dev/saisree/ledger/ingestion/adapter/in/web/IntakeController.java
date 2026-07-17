package dev.saisree.ledger.ingestion.adapter.in.web;

import dev.saisree.ledger.ingestion.adapter.in.web.dto.IntakeApiRequest;
import dev.saisree.ledger.ingestion.adapter.in.web.dto.IntakeApiResponse;
import dev.saisree.ledger.ingestion.domain.port.inbound.QueryIntakeRecordsUseCase;
import dev.saisree.ledger.ingestion.domain.port.inbound.SubmitEventCommand;
import dev.saisree.ledger.ingestion.domain.port.inbound.SubmitEventOutcome;
import dev.saisree.ledger.ingestion.domain.port.inbound.SubmitEventUseCase;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/events")
public class IntakeController {

    private final SubmitEventUseCase submitEventUseCase;
    private final QueryIntakeRecordsUseCase queryIntakeRecordsUseCase;

    public IntakeController(SubmitEventUseCase submitEventUseCase, QueryIntakeRecordsUseCase queryIntakeRecordsUseCase) {
        this.submitEventUseCase = submitEventUseCase;
        this.queryIntakeRecordsUseCase = queryIntakeRecordsUseCase;
    }

    @PostMapping
    public ResponseEntity<IntakeApiResponse> submitEvent(@Valid @RequestBody IntakeApiRequest request) {
        SubmitEventCommand command = new SubmitEventCommand(request.eventId(), request.accountId(), request.type(),
                request.amount(), request.currency(), request.eventTimestamp(), request.metadata());
        SubmitEventOutcome outcome = submitEventUseCase.submit(command);
        HttpStatus status = outcome.duplicate() ? HttpStatus.OK : HttpStatus.CREATED;
        return ResponseEntity.status(status).body(IntakeApiResponse.from(outcome.record(), outcome.duplicate()));
    }

    @GetMapping("/{eventId}")
    public IntakeApiResponse getEvent(@PathVariable String eventId) {
        return IntakeApiResponse.from(queryIntakeRecordsUseCase.fetchByEventId(eventId), false);
    }

    @GetMapping
    public List<IntakeApiResponse> listEvents(@RequestParam("account") String accountId) {
        return queryIntakeRecordsUseCase.listByAccount(accountId).stream()
                .map(record -> IntakeApiResponse.from(record, false))
                .toList();
    }
}
