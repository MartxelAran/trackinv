package com.trackinv.repository;

import com.trackinv.model.CashAccount;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.util.Collection;
import java.util.List;

public interface CashAccountRepository extends JpaRepository<CashAccount, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from CashAccount a where a.owner.id = :ownerId and a.id in :ids order by a.id")
    List<CashAccount> lockOwnedAccounts(Long ownerId, Collection<Long> ids);
}
