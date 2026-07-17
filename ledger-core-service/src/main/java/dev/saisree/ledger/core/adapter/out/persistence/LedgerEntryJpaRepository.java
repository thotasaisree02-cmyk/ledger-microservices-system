package dev.saisree.ledger.core.adapter.out.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

interface LedgerEntryJpaRepository extends JpaRepository<LedgerEntryJpaRecord, Long> {

    Optional<LedgerEntryJpaRecord> findByExternalEventId(String externalEventId);

    List<LedgerEntryJpaRecord> findTop50ByLedgerIdOrderByOccurredAtDesc(String ledgerId);
}
