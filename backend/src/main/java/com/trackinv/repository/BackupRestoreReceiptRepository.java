package com.trackinv.repository;
import com.trackinv.model.BackupRestoreReceipt;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;
public interface BackupRestoreReceiptRepository extends JpaRepository<BackupRestoreReceipt,Long> {
    Optional<BackupRestoreReceipt> findByOwnerIdAndDigest(Long ownerId,String digest);
}
