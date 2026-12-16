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

    Page<AdminAlert> findByResolvedAtIsNotNullOrderByResolvedAtDesc(Pageable pageable);

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select a from AdminAlert a where a.id = :id")
    java.util.Optional<AdminAlert> lockById(@org.springframework.data.repository.query.Param("id") UUID id);
}
