package dev.saisree.ledger.core.adapter.out.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

interface LedgerJpaRepository extends JpaRepository<LedgerJpaRecord, String> {
}
