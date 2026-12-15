package sn.parkimarket.admin.application;

import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.admin.domain.AdminAlert;
import sn.parkimarket.admin.infrastructure.AdminAlertRepository;

/** Alertes « À traiter » (F-ADM-02) créées par les autres modules. */
@Service
@RequiredArgsConstructor
@Transactional
public class AdminAlertService {

    private final AdminAlertRepository alerts;

    /** Une seule alerte ouverte par type et par élément : la rouvrir ne la double pas. */
    public void open(String type, String entityType, UUID entityId, UUID parkingId, String detail) {
        if (!alerts.existsByTypeAndEntityIdAndResolvedAtIsNull(type, entityId)) {
            alerts.save(new AdminAlert(type, entityType, entityId, parkingId, detail));
        }
    }

    @Transactional(readOnly = true)
    public Page<AdminAlert> open(int page, int size) {
        return alerts.findByResolvedAtIsNullOrderByCreatedAtDesc(PageRequest.of(page - 1, size));
    }
}
