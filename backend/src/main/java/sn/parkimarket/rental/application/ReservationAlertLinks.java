package sn.parkimarket.rental.application;

import java.util.ArrayList;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.admin.application.AlertLinks;
import sn.parkimarket.admin.domain.AdminAlert;
import sn.parkimarket.payment.application.PaymentService;
import sn.parkimarket.payment.domain.TransactionType;
import sn.parkimarket.rental.domain.ReservationStatus;
import sn.parkimarket.rental.infrastructure.ReservationRepository;

/** F-ADM-02 : la réservation, le paiement, l'établissement ou le propriétaire qu'une alerte concerne. */
@Component
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ReservationAlertLinks implements AlertLinks {

    private static final int RECENT_CANCELLATIONS = 5;

    private final ReservationRepository reservations;
    private final PaymentService payments;

    @Override
    public List<Link> of(AdminAlert alert) {
        List<Link> links = new ArrayList<>();
        switch (alert.getEntityType()) {
            case "PAYMENT" ->
                payments.adminView(alert.getEntityId())
                        .filter(payment -> payment.transactionType() == TransactionType.LOCATION)
                        .ifPresent(payment -> reservations
                                .findById(payment.transactionId())
                                .ifPresent(reservation -> {
                                    String path = path(reservation.getId());
                                    links.add(new Link("RESERVATION", reservation.getReference(), path));
                                    links.add(new Link("PAYMENT", payment.reference(), path));
                                }));
            case "PARKING" -> {
                links.add(new Link("PARKING", null, "/admin/etablissements/" + alert.getEntityId()));
                reservations
                        .findTop100ByParkingIdAndStatusOrderByStartAtDesc(
                                alert.getEntityId(), ReservationStatus.ANNULEE_PARKING)
                        .stream()
                        .limit(RECENT_CANCELLATIONS)
                        .forEach(reservation -> links.add(
                                new Link("RESERVATION", reservation.getReference(), path(reservation.getId()))));
            }
            case "RESERVATION" ->
                reservations
                        .findById(alert.getEntityId())
                        .ifPresent(reservation -> links.add(
                                new Link("RESERVATION", reservation.getReference(), path(reservation.getId()))));
            case "USER" -> links.add(new Link("OWNER", null, "/admin/finances/" + alert.getEntityId()));
            default -> {
                // Un type sans page dédiée reste affiché avec son texte.
            }
        }
        return links;
    }

    private static String path(Object reservationId) {
        return "/admin/reservations/" + reservationId;
    }
}
