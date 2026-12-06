package sn.parkimarket.auth.infrastructure;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import sn.parkimarket.auth.domain.EmailChange;

public interface EmailChangeRepository extends JpaRepository<EmailChange, UUID> {

    Optional<EmailChange> findByUserId(UUID userId);
}
