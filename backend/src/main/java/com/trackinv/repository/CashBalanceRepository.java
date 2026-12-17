package com.trackinv.repository;

import com.trackinv.model.CashBalance;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

public interface CashBalanceRepository extends JpaRepository<CashBalance, Long> {
    @Query("""
            select b from CashBalance b join fetch b.account a
            where a.owner.id = :ownerId
            order by a.institution, a.name, a.id, b.date desc
            """)
    List<CashBalance> findOwnerHistory(Long ownerId);

    List<CashBalance> findByAccountIdInAndDate(Collection<Long> accountIds, LocalDate date);
}
