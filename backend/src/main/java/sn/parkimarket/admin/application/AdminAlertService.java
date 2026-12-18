package sn.parkimarket.admin.application;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.admin.domain.AdminAlert;
import sn.parkimarket.admin.infrastructure.AdminAlertRepository;
import sn.parkimarket.common.error.ApiException;
import sn.parkimarket.common.error.ErrorCode;

/** Alertes « À traiter » (F-ADM-02) créées par les autres modules. */
@Service
@RequiredArgsConstructor
@Transactional
public class AdminAlertService {

    public static final String ALREADY_HANDLED = "ALERT_ALREADY_HANDLED";
    public static final String DECISION_REQUIRED = "ALERT_DECISION_REQUIRED";

    private final AdminAlertRepository alerts;
    private final java.time.Clock clock;
    private final AuditService audit;
    private final List<AlertDecision> decisions;
    private final ApplicationEventPublisher events;

    /** Une seule alerte ouverte par type et par élément : la rouvrir ne la double pas. */
    public void open(String type, String entityType, UUID entityId, UUID parkingId, String detail) {
        if (!alerts.existsByTypeAndEntityIdAndResolvedAtIsNull(type, entityId)) {
            alerts.save(new AdminAlert(type, entityType, entityId, parkingId, detail));
            events.publishEvent(new AdminAlertOpened(type));
        }
    }

    /** L'alerte ouverte de ce type pour cet élément est traitée. */
    public void resolve(String type, UUID entityId) {
        alerts.findByTypeAndEntityIdAndResolvedAtIsNull(type, entityId)
                .ifPresent(alert -> alert.resolve(
                        sn.parkimarket.common.security.CurrentUser.id().orElse(null), clock.instant()));
    }

    /**
     * F-ADM-02 : l'administrateur marque l'alerte comme traitée. La décision métier, quand le type en demande une, la
     * note et le journal d'audit sont enregistrés ensemble ou pas du tout.
     */
    public AdminAlert handle(UUID id, UUID adminId, String note, String choice, Long amount, String ip) {
        AdminAlert alert = alerts.lockById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, ErrorCode.NOT_FOUND, "Introuvable."));
        if (alert.getResolvedAt() != null) {
            throw new ApiException(HttpStatus.CONFLICT, ALREADY_HANDLED, "Cette alerte est déjà traitée.");
        }
        var decision = decisions.stream()
                .filter(candidate -> candidate.type().equals(alert.getType()))
                .findFirst();
        boolean valid = decision.map(found -> choice != null && found.choices().contains(choice))
                .orElse(choice == null);
        if (!valid) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST, DECISION_REQUIRED, "Choisissez la décision attendue pour cette alerte.");
        }
        decision.ifPresent(found -> found.apply(alert, choice, amount, note.strip()));
        alert.handle(adminId, clock.instant(), note.strip(), choice);
        Map<String, Object> after = new LinkedHashMap<>();
        after.put("type", alert.getType());
        after.put("note", note.strip());
        if (choice != null) {
            after.put("decision", choice);
        }
        if (amount != null) {
            after.put("amount", amount);
        }
        audit.record("ADMIN_ALERT_HANDLED", "ADMIN_ALERT", alert.getId(), null, after, ip);
        return alert;
    }

    @Transactional(readOnly = true)
    public Page<AdminAlert> handled(int page, int size) {
        return alerts.findByResolvedAtIsNotNullOrderByResolvedAtDesc(PageRequest.of(page - 1, size));
    }

    @Transactional(readOnly = true)
    public Page<AdminAlert> open(int page, int size) {
        return alerts.findByResolvedAtIsNullOrderByCreatedAtDesc(PageRequest.of(page - 1, size));
    }
}
