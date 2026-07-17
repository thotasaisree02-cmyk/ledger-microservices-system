package dev.saisree.ledger.ingestion.application;

import dev.saisree.ledger.ingestion.domain.IntakeRecord;
import dev.saisree.ledger.ingestion.domain.IntakeRecordNotFoundException;
import dev.saisree.ledger.ingestion.domain.port.inbound.LedgerBalanceSnapshot;
import dev.saisree.ledger.ingestion.domain.port.inbound.QueryIntakeRecordsUseCase;
import dev.saisree.ledger.ingestion.domain.port.inbound.QueryLedgerBalanceUseCase;
import dev.saisree.ledger.ingestion.domain.port.outbound.IntakeRecordRepository;
import dev.saisree.ledger.ingestion.domain.port.outbound.LedgerGateway;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class IntakeQueryService implements QueryIntakeRecordsUseCase, QueryLedgerBalanceUseCase {

    private final IntakeRecordRepository repository;
    private final LedgerGateway ledgerGateway;

    public IntakeQueryService(IntakeRecordRepository repository, LedgerGateway ledgerGateway) {
        this.repository = repository;
        this.ledgerGateway = ledgerGateway;
    }

    @Override
    public IntakeRecord fetchByEventId(String eventId) {
        return repository.findByOriginEventId(eventId).orElseThrow(() -> new IntakeRecordNotFoundException(eventId));
    }

    @Override
    public List<IntakeRecord> listByAccount(String accountRef) {
        return repository.findByAccountRefOrderByOccurredAtAsc(accountRef);
    }

    @Override
    public LedgerBalanceSnapshot fetchBalance(String accountRef) {
        return ledgerGateway.fetchBalance(accountRef);
    }
}
