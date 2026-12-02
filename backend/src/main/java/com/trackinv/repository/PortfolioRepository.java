package com.trackinv.repository;

import com.trackinv.model.Portfolio;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface PortfolioRepository extends JpaRepository<Portfolio, Long> {
    List<Portfolio> findByOwnerIdOrderByCreatedAtAscIdAsc(Long ownerId);
    Optional<Portfolio> findByIdAndOwnerId(Long id, Long ownerId);
}
