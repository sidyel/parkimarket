package sn.parkimarket.admin.infrastructure;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import sn.parkimarket.admin.domain.AuditLog;

public interface AuditLogRepository extends JpaRepository<AuditLog, UUID> {}
