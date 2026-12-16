package sn.parkimarket.rental.application;

import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.admin.application.SettingService;
import sn.parkimarket.common.error.ApiException;
import sn.parkimarket.common.error.ErrorCode;
import sn.parkimarket.finance.application.CommissionService;
import sn.parkimarket.finance.domain.CommissionCalculator;
import sn.parkimarket.parking.application.ParkingAccess;
import sn.parkimarket.payment.application.PaymentService;
import sn.parkimarket.payment.domain.Payment;
import sn.parkimarket.payment.domain.PaymentChannel;
import sn.parkimarket.payment.domain.RefundReason;
import sn.parkimarket.payment.domain.TransactionType;
import sn.parkimarket.rental.domain.PaymentMode;
import sn.parkimarket.rental.domain.Reservation;
import sn.parkimarket.rental.domain.ReservationStatus;
import sn.parkimarket.rental.infrastructure.ReservationRepository;
import sn.parkimarket.user.application.UserService;

/**
 * Ce que l'établissement fait d'une réservation (F-PRO-31, F-PRO-34, 8.4) : accepter ou refuser, encaisser, déclarer
 * le client absent. Toute transition passe par une méthode du domaine.
 */
@Service
@RequiredArgsConstructor
@Transactional
public class OwnerReservationService {

    public static final String NOT_COLLECTABLE = "RESERVATION_NOT_COLLECTABLE";
    public static final String TOO_EARLY = "TOO_EARLY";
    public static final String INVALID_TRANSITION = "INVALID_STATUS_TRANSITION";

    private final ReservationRepository reservations;
    private final ParkingAccess parkings;
    private final PaymentService payments;
    private final CommissionService commissions;
    private final UserService users;
    private final sn.parkimarket.user.application.IdentityService identity;
    private final FundsReleaseService funds;
    private final SettingService settings;
    private final ReservationNotices notices;
    private final Clock clock;

    /** F-PRO-31 : en confirmation manuelle, l'établissement accepte. */
    public Reservation accept(UUID ownerId, UUID reservationId) {
        Reservation reservation = owned(ownerId, reservationId);
        transition(reservation::accept);
        notices.accepted(reservation);
        return ready(reservation);
    }

    /** F-PRO-31 : refus. Un acompte déjà payé est remboursé à 100 % (RG-18) ; le paiement direct en attente est annulé. */
    public Reservation refuse(UUID ownerId, UUID reservationId) {
        Reservation reservation = owned(ownerId, reservationId);
        transition(reservation::refuse);
        payments.closeTransaction(TransactionType.LOCATION, reservation.getId(), RefundReason.REFUSED);
        notices.refused(reservation);
        return ready(reservation);
    }

    /**
     * F-PRO-34 : « Espèces reçues ». Le montant reçu fait foi (prix négocié compris) ; la commission est créée à ce
     * moment, au taux figé sur la réservation (8.4). En mode mixte, le solde est connu d'avance.
     */
    public Reservation cashReceived(UUID ownerId, UUID reservationId, long amount, PaymentChannel channel) {
        Reservation reservation = owned(ownerId, reservationId);
        if (reservation.getStatus() != ReservationStatus.CONFIRMEE
                && reservation.getStatus() != ReservationStatus.EN_COURS) {
            throw new ApiException(
                    HttpStatus.CONFLICT, NOT_COLLECTABLE, "Cette réservation n'attend pas d'encaissement.");
        }
        Payment payment = payments.collectCash(
                TransactionType.LOCATION,
                reservation.getId(),
                amount,
                channel == null ? PaymentChannel.ESPECES : channel,
                ownerId);
        long base;
        long due;
        if (reservation.getPaymentMode() == PaymentMode.MIXTE) {
            // La commission porte sur l'acompte et le solde reçus ; l'acompte en couvre d'abord une partie (8.1).
            base = reservation.depositPart() + amount;
            due = CommissionCalculator.mixed(base, reservation.depositPart(), reservation.getCommissionRateBp(), null)
                    .dueByOwner();
        } else {
            base = amount;
            due = CommissionCalculator.commission(amount, reservation.getCommissionRateBp(), null);
        }
        commissions.recordDue(
                reservation.getParkingId(),
                // Jamais l'appelant : un gestionnaire peut saisir l'encaissement, la dette reste au propriétaire.
                parkings.ownerOf(reservation.getParkingId()),
                TransactionType.LOCATION.name(),
                reservation.getId(),
                payment.getId(),
                base,
                reservation.getCommissionRateBp(),
                due);
        notices.cashReceived(reservation, amount);
        if (due > 0) {
            notices.commissionDue(reservation, due);
        }
        return ready(reservation);
    }

    /**
     * F-PRO-32 : « Véhicule remis ». Sans chauffeur, l'identité du client doit être validée par la plateforme ou au
     * guichet de cet établissement (RG-14) ; la remise ne se fait pas sans.
     */
    public Reservation handOver(UUID ownerId, UUID reservationId) {
        Reservation reservation = owned(ownerId, reservationId);
        if (!reservation.isWithChauffeur()) {
            identity.requireVerified(reservation.getClientId(), reservation.getParkingId());
        }
        transition(() -> reservation.handOver(clock.instant()));
        return ready(reservation);
    }

    /** F-PRO-33 : « Véhicule rendu » termine la location et libère les fonds payés en ligne (8.7). */
    public Reservation returned(UUID ownerId, UUID reservationId) {
        Reservation reservation = owned(ownerId, reservationId);
        transition(() -> funds.complete(reservation, false));
        return ready(reservation);
    }

    /**
     * 8.4 : le client ne s'est pas présenté, 2 h (réglable) après le début. Aucune commission n'est due ; le paiement
     * direct en attente est annulé et l'absence compte contre le client.
     */
    public Reservation noShow(UUID ownerId, UUID reservationId) {
        Reservation reservation = owned(ownerId, reservationId);
        Duration delay = Duration.ofMinutes(settings.getInt("rental.no_show_delay_minutes"));
        if (reservation.getStatus() == ReservationStatus.CONFIRMEE
                && clock.instant().isBefore(reservation.getStartAt().plus(delay))) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    TOO_EARLY,
                    "Le client peut encore se présenter : attendez le délai de tolérance.");
        }
        transition(reservation::markNoShow);
        payments.cancelCash(TransactionType.LOCATION, reservation.getId());
        users.registerNoShow(reservation.getClientId());
        return ready(reservation);
    }

    /** Les options sont lues dans la transaction : la réponse les montre une fois la session fermée. */
    private static Reservation ready(Reservation reservation) {
        reservation.getOptions().size();
        return reservation;
    }

    /** F-PRO-30 : les réservations d'un établissement, les plus récentes d'abord, avec le nom du client. */
    @Transactional(readOnly = true)
    public List<Reservation> ofParking(UUID ownerId, UUID parkingId, ReservationStatus status) {
        parkings.require(ownerId, parkingId, false);
        return status == null
                ? reservations.findTop100ByParkingIdOrderByStartAtDesc(parkingId)
                : reservations.findTop100ByParkingIdAndStatusOrderByStartAtDesc(parkingId, status);
    }

    @Transactional(readOnly = true)
    public String clientName(UUID clientId) {
        return users.findById(clientId)
                .map(user -> (user.getFirstName() + " " + user.getLastName()).trim())
                .orElse("");
    }

    private Reservation owned(UUID ownerId, UUID reservationId) {
        Reservation reservation = reservations
                .lockById(reservationId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, ErrorCode.NOT_FOUND, "Introuvable."));
        parkings.require(ownerId, reservation.getParkingId(), true);
        return reservation;
    }

    private static void transition(Runnable transition) {
        try {
            transition.run();
        } catch (IllegalStateException ex) {
            throw new ApiException(
                    HttpStatus.CONFLICT, INVALID_TRANSITION, "Cette réservation ne peut pas passer à cet état.");
        }
    }

    /** F-ADM-01 : réservations de la période qui tiennent toujours (ni impayées, ni refusées, ni annulées). */
    public long countKept(java.time.Instant from, java.time.Instant to) {
        return reservations.countKept(from, to);
    }
}
