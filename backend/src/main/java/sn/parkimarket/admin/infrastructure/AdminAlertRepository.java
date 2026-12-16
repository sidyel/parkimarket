package sn.parkimarket.admin.infrastructure;

import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import sn.parkimarket.admin.domain.AdminAlert;

public interface AdminAlertRepository extends JpaRepository<AdminAlert, UUID> {

    boolean existsByTypeAndEntityIdAndResolvedAtIsNull(String type, UUID entityId);

    java.util.Optional<AdminAlert> findByTypeAndEntityIdAndResolvedAtIsNull(String type, UUID entityId);

    Page<AdminAlert> findByResolvedAtIsNullOrderByCreatedAtDesc(Pageable pageable);
}
