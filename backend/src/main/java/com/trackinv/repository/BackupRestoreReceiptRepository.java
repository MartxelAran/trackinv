package com.trackinv.repository;
import com.trackinv.model.BackupRestoreReceipt;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import java.util.Optional;
public interface BackupRestoreReceiptRepository extends JpaRepository<BackupRestoreReceipt,Long> {
    Optional<BackupRestoreReceipt> findByOwnerIdAndDigest(Long ownerId,String digest);

    @Modifying
    @Query("delete from BackupRestoreReceipt receipt where receipt.portfolio.id = :portfolioId and receipt.owner.id = :ownerId")
    void deleteForPortfolio(Long portfolioId, Long ownerId);
}
