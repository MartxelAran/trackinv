package com.trackinv.repository;

import com.trackinv.model.Portfolio;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import java.util.List;
import java.util.Optional;

public interface PortfolioRepository extends JpaRepository<Portfolio, Long> {
    List<Portfolio> findByOwnerIdOrderByCreatedAtAscIdAsc(Long ownerId);
    Optional<Portfolio> findByIdAndOwnerId(Long id, Long ownerId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select portfolio from Portfolio portfolio where portfolio.id = :id and portfolio.owner.id = :ownerId")
    Optional<Portfolio> lockByIdAndOwnerId(Long id, Long ownerId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from Portfolio portfolio where portfolio.id = :id and portfolio.owner.id = :ownerId")
    void deleteByIdAndOwnerId(Long id, Long ownerId);
}
