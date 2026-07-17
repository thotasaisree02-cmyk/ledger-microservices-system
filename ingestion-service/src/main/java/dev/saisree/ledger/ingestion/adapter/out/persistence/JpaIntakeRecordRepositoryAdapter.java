package dev.saisree.ledger.ingestion.adapter.out.persistence;

import dev.saisree.ledger.ingestion.domain.DuplicateEventRaceException;
import dev.saisree.ledger.ingestion.domain.IntakeRecord;
import dev.saisree.ledger.ingestion.domain.port.outbound.IntakeRecordRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@Component
class JpaIntakeRecordRepositoryAdapter implements IntakeRecordRepository {

    private final IntakeRecordJpaRepository jpaRepository;

    JpaIntakeRecordRepositoryAdapter(IntakeRecordJpaRepository jpaRepository) {
        this.jpaRepository = jpaRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<IntakeRecord> findByOriginEventId(String originEventId) {
        return jpaRepository.findByOriginEventId(originEventId).map(JpaIntakeRecordRepositoryAdapter::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public List<IntakeRecord> findByAccountRefOrderByOccurredAtAsc(String accountRef) {
        return jpaRepository.findByAccountRefOrderByOccurredAtAsc(accountRef).stream()
                .map(JpaIntakeRecordRepositoryAdapter::toDomain)
                .toList();
    }

    @Override
    @Transactional
    public IntakeRecord save(IntakeRecord record) {
        IntakeRecordJpaRecord entity = new IntakeRecordJpaRecord(record.getRecordId(), record.getOriginEventId(),
                record.getAccountRef(), record.getMovementType(), record.getAmount(), record.getCurrencyCode(),
                record.getOccurredAt(), record.getContext(), record.getStatus(), record.getReceivedAt(),
                record.getSettledAt(), record.getUnresolvedReason());
        try {
            return toDomain(jpaRepository.save(entity));
        } catch (DataIntegrityViolationException ex) {
            throw new DuplicateEventRaceException(record.getOriginEventId(), ex);
        }
    }

    private static IntakeRecord toDomain(IntakeRecordJpaRecord entity) {
        return IntakeRecord.reconstitute(entity.getRecordId(), entity.getOriginEventId(), entity.getAccountRef(),
                entity.getMovementType(), entity.getAmount(), entity.getCurrencyCode(), entity.getOccurredAt(),
                entity.getContext(), entity.getStatus(), entity.getReceivedAt(), entity.getSettledAt(), entity.getUnresolvedReason());
    }
}
