package sn.parkimarket.vehicle.application;

import java.time.Clock;
import java.time.LocalDate;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.admin.application.SettingService;
import sn.parkimarket.common.time.BusinessTime;
import sn.parkimarket.vehicle.domain.Vehicle;
import sn.parkimarket.vehicle.domain.VehicleDocument;
import sn.parkimarket.vehicle.domain.VehicleDocumentType;
import sn.parkimarket.vehicle.infrastructure.VehicleDocumentRepository;
import sn.parkimarket.vehicle.infrastructure.VehicleRepository;

/**
 * F-PRO-13, 13.2 : alerte le propriétaire 30 puis 7 jours (réglables) avant l'expiration de l'assurance ou de la visite
 * technique, une seule fois chacune. Une assurance expirée suspend les annonces de location du véhicule ; les documents
 * ne bloquent rien d'autre (règle de simplicité).
 */
@Service
@RequiredArgsConstructor
@Transactional
public class DocumentExpiryService {

    private static final int BATCH = 200;

    /** @param alerts alertes envoyées ; @param expired documents expirés signalés */
    public record Result(int alerts, int expired) {}

    private final VehicleDocumentRepository documents;
    private final VehicleRepository vehicles;
    private final VehicleNotices notices;
    private final SettingService settings;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    public Result run() {
        var now = clock.instant();
        LocalDate today = LocalDate.ofInstant(now, BusinessTime.ZONE);
        int first = settings.getInt("vehicle.document_alert_first_days");
        int second = settings.getInt("vehicle.document_alert_second_days");
        int alerts = 0;
        int expired = 0;
        for (VehicleDocument document : documents.expiringBefore(today.plusDays(first), PageRequest.of(0, BATCH))) {
            long days = document.daysLeft(today).orElseThrow();
            Vehicle vehicle = vehicles.findById(document.getVehicleId()).orElse(null);
            if (vehicle == null || vehicle.getDeletedAt() != null) {
                continue;
            }
            if (days < 0) {
                document.alertedExpired(now);
                boolean insurance = document.getType() == VehicleDocumentType.ASSURANCE;
                notices.documentExpired(vehicle, document, insurance);
                if (insurance) {
                    events.publishEvent(new VehicleInsuranceChecked(vehicle.getId(), false));
                }
                expired++;
            } else if (days <= second && document.getSecondAlertAt() == null) {
                document.alertedSecond(now);
                notices.documentExpiring(vehicle, document, days);
                alerts++;
            } else if (days > second && document.getFirstAlertAt() == null) {
                document.alertedFirst(now);
                notices.documentExpiring(vehicle, document, days);
                alerts++;
            }
        }
        return new Result(alerts, expired);
    }

    /** Une assurance vient d'être déposée : l'annonce de location revient si elle couvre le véhicule. */
    void insuranceFiled(UUID vehicleId, VehicleDocument document) {
        LocalDate today = LocalDate.ofInstant(clock.instant(), BusinessTime.ZONE);
        events.publishEvent(new VehicleInsuranceChecked(vehicleId, document.covers(today)));
    }
}
