package dev.saisree.ledger.core.adapter.out.persistence;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

interface LedgerJpaRepository extends JpaRepository<LedgerJpaRecord, String> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select l from LedgerJpaRecord l where l.ledgerId = :ledgerId")
    Optional<LedgerJpaRecord> findWithLockByLedgerId(@Param("ledgerId") String ledgerId);
}
