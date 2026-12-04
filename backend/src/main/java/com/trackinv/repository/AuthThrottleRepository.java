package com.trackinv.repository;
import com.trackinv.model.AuthThrottle;
import org.springframework.data.jpa.repository.*;
import java.time.Instant;
public interface AuthThrottleRepository extends JpaRepository<AuthThrottle,String> {
    @Modifying @Query("delete from AuthThrottle bucket where bucket.windowStartedAt < :before")
    void deleteExpired(Instant before);
}
