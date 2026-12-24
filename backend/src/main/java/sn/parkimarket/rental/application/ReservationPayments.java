package sn.parkimarket.rental.application;

import java.time.Instant;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.common.error.ApiException;
import sn.parkimarket.common.error.ErrorCode;
import sn.parkimarket.listing.application.RentalPolicyService;
import sn.parkimarket.payment.application.PaymentTransactions;
import sn.parkimarket.payment.domain.TransactionType;
import sn.parkimarket.rental.domain.ExtensionStatus;
import sn.parkimarket.rental.domain.PaymentMode;
import sn.parkimarket.rental.domain.Reservation;
import sn.parkimarket.rental.domain.ReservationExtension;
import sn.parkimarket.rental.domain.ReservationStatus;
import sn.parkimarket.rental.infrastructure.MaintenanceRepository;
import sn.parkimarket.rental.infrastructure.ReservationExtensionRepository;
import sn.parkimarket.rental.infrastructure.ReservationRepository;
import sn.parkimarket.vehicle.application.VehicleCalendarLock;

/** Ce que le paiement en ligne fait d'une réservation de location (9.6). */
@Component
@RequiredArgsConstructor
@Transactional
public class ReservationPayments implements PaymentTransactions {

    public static final String NOT_PAYABLE = "RESERVATION_NOT_PAYABLE";

    private final ReservationRepository reservations;
    private final MaintenanceRepository maintenance;
    private final VehicleCalendarLock calendar;
    private final RentalPolicyService policies;
    private final ReservationDeadlines deadlines;
    private final ReservationExtensionRepository extensions;
    private final ExtensionEffects extensionEffects;
    private final ReservationNotices notices;
    private final java.time.Clock clock;

    @Override
    public TransactionType type() {
        return TransactionType.LOCATION;
    }

    @Override
    @Transactional(readOnly = true)
    public Payable payable(UUID transactionId, UUID payerId, Instant now) {
        Reservation reservation = reservations
                .findById(transactionId)
                .filter(found -> found.getClientId().equals(payerId))
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, ErrorCode.NOT_FOUND, "Introuvable."));
        if (reservation.getStatus() == ReservationStatus.EN_COURS) {
            // F-CLI-27 : le supplément d'une prolongation acceptée, à payer avant l'heure limite.
            ReservationExtension extension = extensions
                    .findOpen(reservation.getId())
                    .filter(open -> open.getStatus() == ExtensionStatus.A_PAYER
                            && open.getPaymentExpiresAt() != null
                            && open.getPaymentExpiresAt().isAfter(now))
                    .orElseThrow(() -> new ApiException(
                            HttpStatus.CONFLICT, NOT_PAYABLE, "Cette réservation n'attend plus de paiement."));
            return new Payable(
                    reservation.getParkingId(),
                    extension.getSupplement(),
                    "Prolongation " + reservation.getReference(),
                    extension.getPaymentExpiresAt(),
                    sn.parkimarket.payment.domain.PaymentPurpose.FRAIS_SUPPLEMENTAIRES);
        }
        if (reservation.getPaymentMode() == PaymentMode.ESPECES
                || reservation.getStatus() != ReservationStatus.EN_ATTENTE_PAIEMENT
                || reservation.getPaymentExpiresAt() == null
                || !reservation.getPaymentExpiresAt().isAfter(now)) {
            throw new ApiException(HttpStatus.CONFLICT, NOT_PAYABLE, "Cette réservation n'attend plus de paiement.");
        }
        return new Payable(
                reservation.getParkingId(),
                reservation.getOnlineAmount(),
                "Réservation " + reservation.getReference(),
                reservation.getPaymentExpiresAt(),
                reservation.getPaymentMode() == PaymentMode.MIXTE
                        ? sn.parkimarket.payment.domain.PaymentPurpose.ACOMPTE
                        : sn.parkimarket.payment.domain.PaymentPurpose.TOTAL);
    }

    /**
     * Payé à temps : la réservation est confirmée ou attend l'établissement. Payé après l'expiration : rétablie si le
     * véhicule est encore libre (verrou du véhicule, puis calendrier), sinon à rembourser.
     */
    @Override
    public PaidOutcome onPaid(UUID transactionId) {
        Reservation reservation = reservations.lockById(transactionId).orElseThrow();
        if (reservation.getStatus() == ReservationStatus.EN_COURS || isExtensionPayment(reservation)) {
            return onExtensionPaid(reservation);
        }
        // Figé à la réservation ; une ligne sans valeur (antérieure à V40) prend la politique du moment.
        boolean autoConfirm = reservation.getAutoConfirm() != null
                ? reservation.getAutoConfirm()
                : policies.of(reservation.getParkingId()).autoConfirm();
        if (reservation.getStatus() == ReservationStatus.EN_ATTENTE_PAIEMENT) {
            reservation.markPaid(autoConfirm, deadlines.confirmation(clock.instant(), reservation.getStartAt()));
            deadlines.confirmed(reservation);
            notices.paid(reservation);
            notices.received(reservation);
            return PaidOutcome.PAID;
        }
        if (reservation.getStatus() == ReservationStatus.EXPIREE && reservation.getPaymentExpiresAt() != null) {
            calendar.lock(reservation.getVehicleId());
            Instant until = reservation.blockedUntil();
            boolean free = !maintenance.overlaps(reservation.getVehicleId(), reservation.getStartAt(), until)
                    && reservations
                            .blockingReferences(
                                    reservation.getVehicleId(),
                                    reservation.getStartAt(),
                                    until,
                                    ReservationStatus.blockingNames())
                            .isEmpty();
            if (free) {
                reservation.reinstate(autoConfirm, deadlines.confirmation(clock.instant(), reservation.getStartAt()));
                deadlines.confirmed(reservation);
                reservations.flush();
                notices.received(reservation);
                return PaidOutcome.REINSTATED;
            }
        }
        return PaidOutcome.REFUND_REQUIRED;
    }

    /** Un paiement arrive sur une réservation qui n'est plus en attente de paiement : c'est celui d'une prolongation. */
    private boolean isExtensionPayment(Reservation reservation) {
        return reservation.getStatus() != ReservationStatus.EN_ATTENTE_PAIEMENT
                && reservation.getStatus() != ReservationStatus.EXPIREE
                && extensions
                        .findFirstByReservationIdOrderByCreatedAtDesc(reservation.getId())
                        .isPresent();
    }

    /**
     * F-CLI-27 : le supplément arrive à temps, la prolongation entre en vigueur. Arrivé trop tard (délai dépassé, location
     * terminée), il est à rembourser : l'ancienne date de fin est déjà revenue.
     */
    private PaidOutcome onExtensionPaid(Reservation reservation) {
        ReservationExtension extension =
                extensions.lockOpen(reservation.getId()).orElse(null);
        if (extension == null && reservation.getStatus() == ReservationStatus.EN_COURS) {
            return lateExtension(reservation);
        }
        if (extension == null
                || extension.getStatus() != ExtensionStatus.A_PAYER
                || reservation.getStatus() != ReservationStatus.EN_COURS) {
            return PaidOutcome.REFUND_REQUIRED;
        }
        extensionEffects.paid(reservation, extension);
        return PaidOutcome.PAID;
    }

    /**
     * F-CLI-27, comme en 3.5 : le supplément est confirmé après le délai de paiement. La prolongation est rétablie si
     * la location est toujours en cours, la nouvelle fin pas dépassée et le véhicule encore libre ; sinon le supplément
     * est remboursé en entier.
     */
    private PaidOutcome lateExtension(Reservation reservation) {
        Instant now = clock.instant();
        ReservationExtension late = extensions
                .findFirstByReservationIdOrderByCreatedAtDesc(reservation.getId())
                .filter(e -> e.getStatus() == ExtensionStatus.NON_PAYEE && e.isOnline())
                .filter(e -> e.getRequestedEndAt().isAfter(now))
                .orElse(null);
        if (late == null) {
            return PaidOutcome.REFUND_REQUIRED;
        }
        calendar.lock(reservation.getVehicleId());
        Instant until = late.getRequestedEndAt().plusSeconds(reservation.getPreparationMarginMinutes() * 60L);
        boolean free = !maintenance.overlaps(reservation.getVehicleId(), reservation.blockedUntil(), until)
                && reservations
                        .blockingReferences(
                                reservation.getVehicleId(),
                                reservation.blockedUntil(),
                                until,
                                ReservationStatus.blockingNames())
                        .stream()
                        .noneMatch(reference -> !reference.equals(reservation.getReference()));
        if (!free) {
            return PaidOutcome.REFUND_REQUIRED;
        }
        extensionEffects.paidLate(reservation, late);
        reservations.flush();
        return PaidOutcome.REINSTATED;
    }

    @Override
    public void onFailed(UUID transactionId) {
        Reservation reservation = reservations.lockById(transactionId).orElseThrow();
        // Un échec sur une prolongation laisse la demande à payer : le client peut réessayer avant l'heure limite.
        if (reservation.getStatus() == ReservationStatus.EN_ATTENTE_PAIEMENT) {
            reservation.expire();
        }
    }
}
