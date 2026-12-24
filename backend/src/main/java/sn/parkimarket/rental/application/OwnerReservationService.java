package sn.parkimarket.rental.application;

import java.time.Clock;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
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

    private static final int LIST_LIMIT = 100;

    public static final String NOT_COLLECTABLE = "RESERVATION_NOT_COLLECTABLE";
    public static final String TOO_EARLY = "TOO_EARLY";
    public static final String INVALID_CASH_DATE = "INVALID_CASH_DATE";
    public static final String INVALID_TRANSITION = "INVALID_STATUS_TRANSITION";

    private final ReservationRepository reservations;
    private final ParkingAccess parkings;
    private final PaymentService payments;
    private final CommissionService commissions;
    private final UserService users;
    private final sn.parkimarket.user.application.IdentityService identity;
    private final FundsReleaseService funds;
    private final ReservationDeadlines deadlines;
    private final ReservationNotices notices;
    private final NoShowService noShows;
    private final sn.parkimarket.admin.application.AdminAlertService alerts;
    private final Clock clock;

    /** F-PRO-31 : en confirmation manuelle, l'établissement accepte. */
    public Reservation accept(UUID ownerId, UUID reservationId) {
        Reservation reservation = owned(ownerId, reservationId);
        transition(reservation::accept);
        deadlines.confirmed(reservation);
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
    public Reservation cashReceived(
            UUID ownerId, UUID reservationId, long amount, PaymentChannel channel, java.time.LocalDate date) {
        Reservation reservation = owned(ownerId, reservationId);
        // Une location déjà terminée s'encaisse encore : sinon l'alerte des 24 h (8.5) serait sans issue.
        boolean finished = reservation.getStatus() == ReservationStatus.TERMINEE;
        if (reservation.getStatus() != ReservationStatus.CONFIRMEE
                && reservation.getStatus() != ReservationStatus.EN_COURS
                && !finished) {
            throw new ApiException(
                    HttpStatus.CONFLICT, NOT_COLLECTABLE, "Cette réservation n'attend pas d'encaissement.");
        }
        Payment payment = payments.collectCash(
                TransactionType.LOCATION,
                reservation.getId(),
                amount,
                channel == null ? PaymentChannel.ESPECES : channel,
                ownerId,
                receivedAt(reservation, date));
        long base;
        long due;
        if (reservation.getPaymentMode() == PaymentMode.MIXTE
                && payment.getPurpose() != sn.parkimarket.payment.domain.PaymentPurpose.FRAIS_SUPPLEMENTAIRES) {
            // La commission porte sur l'acompte et le solde reçus ; l'acompte en couvre d'abord une partie (8.1).
            base = reservation.depositPart() + amount;
            // Après la libération des fonds, l'acompte n'a couvert que ce qui a été effectivement retenu.
            due = finished
                    ? Math.max(
                            0,
                            CommissionCalculator.commission(base, reservation.getCommissionRateBp(), null)
                                    - commissions.retainedFor(reservation.getId()))
                    : CommissionCalculator.mixed(
                                    base, reservation.depositPart(), reservation.getCommissionRateBp(), null)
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
        deadlines.cashRecorded(reservation, clock.instant());
        notices.cashReceived(reservation, amount);
        if (due > 0) {
            notices.commissionDue(reservation, due);
        }
        return ready(reservation);
    }

    /** F-PRO-34 : le jour déclaré, ni dans le futur ni avant le jour de la réservation. */
    private java.time.Instant receivedAt(Reservation reservation, java.time.LocalDate date) {
        java.time.Instant now = clock.instant();
        java.time.LocalDate today = java.time.LocalDate.ofInstant(now, sn.parkimarket.common.time.BusinessTime.ZONE);
        if (date == null || date.equals(today)) {
            return now;
        }
        java.time.LocalDate booked =
                java.time.LocalDate.ofInstant(reservation.getCreatedAt(), sn.parkimarket.common.time.BusinessTime.ZONE);
        if (date.isAfter(today) || date.isBefore(booked)) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    INVALID_CASH_DATE,
                    "La date de l'encaissement va du jour de la réservation à aujourd'hui.");
        }
        java.time.Instant noon = sn.parkimarket.common.time.BusinessTime.toInstant(date.atTime(12, 0));
        return noon.isBefore(reservation.getCreatedAt()) ? reservation.getCreatedAt() : noon;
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
        alerts.resolve(UnfinishedRentalService.TYPE, reservation.getId()); // 9.6 : la location a bien eu lieu
        deadlines.handedOver(reservation);
        return ready(reservation);
    }

    /**
     * F-PRO-32 : la remise passe obligatoirement par l'état des lieux de départ ({@code check-in}). L'ancien geste
     * sans constat est refusé, après le contrôle d'appartenance.
     */
    public void refuseHandOverWithoutInspection(UUID ownerId, UUID reservationId) {
        owned(ownerId, reservationId);
        throw new sn.parkimarket.common.error.ApiException(
                org.springframework.http.HttpStatus.CONFLICT,
                "INSPECTION_REQUIRED",
                "La remise du véhicule passe par l'état des lieux de départ.");
    }

    /** F-PRO-33 : le retour passe obligatoirement par {@code check-out} ; l'ancien geste sans constat est refusé. */
    public void refuseReturnWithoutInspection(UUID ownerId, UUID reservationId) {
        owned(ownerId, reservationId);
        throw new ApiException(
                HttpStatus.CONFLICT,
                "INSPECTION_REQUIRED",
                "Le retour du véhicule passe par l'état des lieux de retour.");
    }

    public static final String NO_DEPOSIT = "DEPOSIT_NOT_APPLICABLE";

    /** F-PRO-32 : « Caution reçue ». Le montant est celui de la réservation ; il n'entre jamais dans la commission. */
    public Reservation depositReceived(UUID ownerId, UUID reservationId) {
        Reservation reservation = owned(ownerId, reservationId);
        if (reservation.getDepositAmount() <= 0) {
            throw new ApiException(HttpStatus.CONFLICT, NO_DEPOSIT, "Cette réservation n'a pas de caution.");
        }
        transition(() -> reservation.receiveDeposit(clock.instant()));
        return ready(reservation);
    }

    /** F-PRO-33 : « Caution rendue » en entier, sans retenue (la retenue se décide au retour, étape 5.3). */
    public Reservation depositReturned(UUID ownerId, UUID reservationId) {
        Reservation reservation = owned(ownerId, reservationId);
        transition(() -> reservation.settleDeposit(0, clock.instant()));
        notices.depositReturned(reservation);
        return ready(reservation);
    }

    /** F-PRO-33 : « Véhicule rendu » termine la location et libère les fonds payés en ligne (8.7). */
    public Reservation returned(UUID ownerId, UUID reservationId) {
        Reservation reservation = owned(ownerId, reservationId);
        transition(() -> funds.complete(reservation, false));
        return ready(reservation);
    }

    /**
     * 8.4 : le client ne s'est pas présenté, 2 h (réglable) après le début. Le paiement direct en attente est annulé
     * (rien n'est dû dessus, RG-22) et l'absence compte contre le client ; l'argent payé en ligne suit {@link NoShowService}.
     */
    public Reservation noShow(UUID ownerId, UUID reservationId) {
        Reservation reservation = owned(ownerId, reservationId);
        deadlines.confirmed(reservation); // sans effet quand l'heure est déjà enregistrée
        if (reservation.getStatus() == ReservationStatus.CONFIRMEE
                && clock.instant().isBefore(reservation.getNoShowAt())) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    TOO_EARLY,
                    "Le client peut encore se présenter : attendez le délai de tolérance.");
        }
        transition(reservation::markNoShow);
        payments.cancelCash(TransactionType.LOCATION, reservation.getId());
        users.registerNoShow(reservation.getClientId());
        alerts.resolve(UnfinishedRentalService.TYPE, reservation.getId()); // 9.6 : l'alerte n'a plus d'objet
        noShows.declared(
                reservation); // 8.4 : part remboursable rendue, part gardée bloquée le temps de la contestation
        return ready(reservation);
    }

    /** Les options sont lues dans la transaction : la réponse les montre une fois la session fermée. */
    private static Reservation ready(Reservation reservation) {
        reservation.getOptions().size();
        return reservation;
    }

    /**
     * Filtres de la liste, tous facultatifs (F-PRO-30).
     *
     * @param from premier jour inclus, à Dakar : la location se termine après
     * @param to dernier jour inclus, à Dakar : la location commence avant
     */
    public record Filter(
            ReservationStatus status,
            UUID vehicleId,
            sn.parkimarket.rental.domain.PaymentMode paymentMode,
            java.time.LocalDate from,
            java.time.LocalDate to,
            String reference) {}

    /** F-PRO-30 : les réservations d'un établissement, les plus récentes d'abord. */
    @Transactional(readOnly = true)
    public List<Reservation> ofParking(UUID ownerId, UUID parkingId, Filter filter) {
        parkings.require(ownerId, parkingId, false);
        if (filter.from() != null && filter.to() != null && filter.to().isBefore(filter.from())) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST, ErrorCode.VALIDATION_ERROR, "La fin de la période précède son début.");
        }
        org.springframework.data.jpa.domain.Specification<Reservation> wanted = (root, query, cb) -> {
            List<jakarta.persistence.criteria.Predicate> all = new java.util.ArrayList<>();
            all.add(cb.equal(root.get("parkingId"), parkingId));
            if (filter.status() != null) {
                all.add(cb.equal(root.get("status"), filter.status()));
            }
            if (filter.vehicleId() != null) {
                all.add(cb.equal(root.get("vehicleId"), filter.vehicleId()));
            }
            if (filter.paymentMode() != null) {
                all.add(cb.equal(root.get("paymentMode"), filter.paymentMode()));
            }
            if (filter.reference() != null && !filter.reference().isBlank()) {
                all.add(cb.equal(root.get("reference"), filter.reference().strip()));
            }
            if (filter.from() != null) {
                all.add(cb.greaterThan(
                        root.<java.time.Instant>get("endAt"),
                        sn.parkimarket.common.time.BusinessTime.toInstant(
                                filter.from().atStartOfDay())));
            }
            if (filter.to() != null) {
                all.add(cb.lessThan(
                        root.<java.time.Instant>get("startAt"),
                        sn.parkimarket.common.time.BusinessTime.toInstant(
                                filter.to().plusDays(1).atStartOfDay())));
            }
            return cb.and(all.toArray(jakarta.persistence.criteria.Predicate[]::new));
        };
        return reservations
                .findAll(
                        wanted,
                        org.springframework.data.domain.PageRequest.of(
                                0,
                                LIST_LIMIT,
                                org.springframework.data.domain.Sort.by(
                                        org.springframework.data.domain.Sort.Direction.DESC, "startAt")))
                .getContent();
    }

    /** 8.4, étape 5 : le client n'a pas encore dit s'il a bien payé. */
    @Transactional(readOnly = true)
    public boolean awaitsClientAnswer(UUID reservationId) {
        return payments.pendingCashQuestion(TransactionType.LOCATION, reservationId)
                .isPresent();
    }

    /** F-PRO-34, 8.5 : un paiement direct est encore à saisir. */
    @Transactional(readOnly = true)
    public boolean awaitsCash(UUID reservationId) {
        return payments.cashAwaited(TransactionType.LOCATION, reservationId);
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
