package sn.parkimarket.admin.application;

import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.admin.domain.AuditLog;
import sn.parkimarket.admin.infrastructure.AuditLogRepository;
import sn.parkimarket.common.security.CurrentUser;

/**
 * Journal d'audit (F-ADM-53, SEC-10). L'écriture rejoint la transaction de l'action : pas d'action
 * sensible sans trace, pas de trace d'une action annulée.
 */
@Service
@RequiredArgsConstructor
public class AuditService {

    private final AuditLogRepository logs;

    /**
     * @param before valeurs avant l'action, sans secret
     * @param after valeurs après l'action, sans secret
     * @param ip adresse IP de l'appelant
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void record(
            String action,
            String entityType,
            UUID entityId,
            Map<String, Object> before,
            Map<String, Object> after,
            String ip) {
        logs.save(new AuditLog(CurrentUser.id().orElse(null), action, entityType, entityId, before, after, ip));
    }
}
