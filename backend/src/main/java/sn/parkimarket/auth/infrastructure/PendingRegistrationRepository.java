package sn.parkimarket.auth.infrastructure;

import java.time.Instant;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import sn.parkimarket.auth.domain.PendingRegistration;

public interface PendingRegistrationRepository extends JpaRepository<PendingRegistration, UUID> {

    void deleteByPhone(String phone);

    void deleteByCreatedAtBefore(Instant limit);
}
