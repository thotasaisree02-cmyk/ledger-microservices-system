package dev.saisree.ledger.ingestion.adapter.out.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

interface IntakeRecordJpaRepository extends JpaRepository<IntakeRecordJpaRecord, Long> {

    Optional<IntakeRecordJpaRecord> findByOriginEventId(String originEventId);

    List<IntakeRecordJpaRecord> findByAccountRefOrderByOccurredAtAsc(String accountRef);
}
