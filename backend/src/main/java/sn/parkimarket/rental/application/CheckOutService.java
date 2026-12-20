package sn.parkimarket.rental.application;

import java.time.Clock;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.admin.application.FeatureService;
import sn.parkimarket.admin.application.SettingService;
import sn.parkimarket.admin.domain.Feature;
import sn.parkimarket.common.error.ApiException;
import sn.parkimarket.common.error.ErrorCode;
import sn.parkimarket.finance.application.CommissionService;
import sn.parkimarket.finance.domain.CommissionCalculator;
import sn.parkimarket.parking.application.ParkingAccess;
import sn.parkimarket.payment.application.PaymentService;
import sn.parkimarket.payment.domain.PaymentChannel;
import sn.parkimarket.payment.domain.PaymentPurpose;
import sn.parkimarket.payment.domain.TransactionType;
import sn.parkimarket.rental.domain.DepositStatus;
import sn.parkimarket.rental.domain.Inspection;
import sn.parkimarket.rental.domain.InspectionType;
import sn.parkimarket.rental.domain.PricingService;
import sn.parkimarket.rental.domain.PricingService.ReturnFees;
import sn.parkimarket.rental.domain.PricingService.ReturnReading;
import sn.parkimarket.rental.domain.PricingService.ReturnTerms;
import sn.parkimarket.rental.domain.Reservation;
import sn.parkimarket.rental.domain.ReservationStatus;
import sn.parkimarket.rental.domain.ReturnFee;
import sn.parkimarket.rental.domain.ReturnFeeSettlement;
import sn.parkimarket.rental.infrastructure.InspectionRepository;
import sn.parkimarket.rental.infrastructure.ReservationRepository;
import sn.parkimarket.rental.infrastructure.ReturnFeeRepository;

/**
 * F-PRO-33, RG-15 à RG-17 : « Véhicule rendu » avec l'état des lieux de retour, les frais et leur règlement. Retenus
 * sur la caution ou payés en espèces : commission {@code DUE_PAR_PROPRIETAIRE} sur les frais hors dégâts. Payés en
 * ligne : commission retenue sur ce paiement. Les dégâts n'entrent jamais dans la commission.
 */
@Service
@RequiredArgsConstructor
@Transactional
public class CheckOutService {

    public static final String INSPECTION_REQUIRED = "INSPECTION_REQUIRED";
    public static final String DEPOSIT_NOT_RECEIVED = "DEPOSIT_NOT_RECEIVED";
    public static final String ONLINE_UNAVAILABLE = "RETURN_FEES_ONLINE_UNAVAILABLE";

    /** Ce que l'établissement saisit au retour : kilométrage et carburant obligatoires, le reste facultatif. */
    public record Input(
            Integer mileage,
            Integer fuelLevel,
            Long damagesAmount,
            ReturnFeeSettlement settlement,
            InspectionService.Input constat) {}

    /** Frais et état des lieux de retour. */
    public record Result(ReturnFee fee, Inspection inspection) {}

    private final ReservationRepository reservations;
    private final InspectionRepository inspections;
    private final ReturnFeeRepository fees;
    private final InspectionService inspectionService;
    private final OwnerReservationService owner;
    private final ParkingAccess parkings;
    private final PaymentService payments;
    private final CommissionService commissions;
    private final FeatureService features;
    private final SettingService settings;
    private final ReservationNotices notices;
    private final Clock clock;

    /** Calcul sans rien enregistrer, pour montrer les frais avant de valider. */
    @Transactional(readOnly = true)
    public ReturnFees preview(UUID userId, UUID reservationId, int mileage, int fuelLevel, long damagesAmount) {
        Reservation reservation = find(reservationId);
        parkings.require(userId, reservation.getParkingId(), false);
        return compute(reservation, startOf(reservation), mileage, fuelLevel, damagesAmount);
    }

    public Result checkOut(UUID userId, UUID reservationId, Input input) {
        Reservation reservation = reservations
                .lockById(reservationId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, ErrorCode.NOT_FOUND, "Introuvable."));
        parkings.require(userId, reservation.getParkingId(), true);
        boolean returnedInDispute = reservation.getStatus() == ReservationStatus.EN_LITIGE
                && reservation.getHandedOverAt() != null
                && reservation.getReturnedAt() == null;
        if (reservation.getStatus() != ReservationStatus.EN_COURS && !returnedInDispute) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    OwnerReservationService.INVALID_TRANSITION,
                    "Cette réservation ne peut pas passer à cet état.");
        }
        if (input.mileage() == null || input.fuelLevel() == null) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    InspectionService.INVALID_FIGURES,
                    "Kilométrage ou niveau de carburant invalide.");
        }
        Inspection start = startOf(reservation);
        long damages = input.damagesAmount() == null ? 0 : input.damagesAmount();
        ReturnFees computed = compute(reservation, start, input.mileage(), input.fuelLevel(), damages);

        long deposit = reservation.getDepositAmount();
        boolean depositHeld = reservation.getDepositStatus() == DepositStatus.PERCUE;
        ReturnFeeSettlement settlement = settlementFor(computed, input.settlement(), depositHeld);
        long withheld = settlement == ReturnFeeSettlement.CAUTION ? computed.withheldFrom(deposit) : 0;

        Inspection inspection = inspectionService.recordReturn(
                userId, reservation, input.constat(), input.mileage(), input.fuelLevel());
        var now = clock.instant();
        // Fin de la location et libération des fonds, comme « Véhicule rendu ».
        owner.returned(userId, reservationId);
        if (depositHeld) {
            reservation.settleDeposit(withheld, now);
            if (withheld > 0) {
                notices.depositWithheld(reservation, deposit - withheld, withheld);
            } else {
                notices.depositReturned(reservation);
            }
        }
        ReturnFee fee = fees.save(
                new ReturnFee(reservationId, computed, settlement, withheld, reservation.getCommissionRateBp(), now));
        switch (settlement) {
            case CAUTION, ESPECES -> recordDirect(userId, reservation, fee);
            case EN_LIGNE -> notices.feesToPay(reservation, fee.total());
            case AUCUN -> {
                // Rien à régler.
            }
        }
        return new Result(fee, inspection);
    }

    @Transactional(readOnly = true)
    public java.util.Optional<ReturnFee> feeOf(UUID reservationId) {
        return fees.findByReservationId(reservationId);
    }

    /** Côté établissement. */
    @Transactional(readOnly = true)
    public java.util.Optional<ReturnFee> forStaff(UUID userId, UUID reservationId) {
        parkings.require(userId, find(reservationId).getParkingId(), false);
        return fees.findByReservationId(reservationId);
    }

    /** F-ADM-40 : le dossier d'un litige. */
    @Transactional(readOnly = true)
    public java.util.Optional<ReturnFee> forAdmin(UUID reservationId) {
        return fees.findByReservationId(reservationId);
    }

    /** Côté client : seulement les siens. */
    @Transactional(readOnly = true)
    public java.util.Optional<ReturnFee> forClient(UUID userId, UUID reservationId) {
        Reservation reservation = find(reservationId);
        if (!reservation.getClientId().equals(userId)) {
            throw new ApiException(HttpStatus.NOT_FOUND, ErrorCode.NOT_FOUND, "Introuvable.");
        }
        return fees.findByReservationId(reservationId);
    }

    // ----- calcul et règlement -----

    private ReturnFees compute(Reservation reservation, Inspection start, int mileage, int fuel, long damages) {
        if (mileage < start.getMileage() || fuel < 0 || fuel > Inspection.MAX_FUEL || damages < 0) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    InspectionService.INVALID_FIGURES,
                    "Kilométrage, carburant ou montant des dégâts invalide.");
        }
        ReturnTerms terms = new ReturnTerms(
                reservation.getDailyPrice() == null ? 0 : reservation.getDailyPrice(),
                reservation.getDays(),
                reservation.getKmIncludedPerDay(),
                reservation.getExtraKmPrice(),
                reservation.getFuelEighthPrice(),
                settings.getInt("rental.late_tolerance_minutes"),
                settings.getInt("rental.late_hour_fraction"));
        return PricingService.returnFees(
                terms,
                new ReturnReading(
                        reservation.getEndAt(),
                        clock.instant(),
                        start.getMileage(),
                        mileage,
                        start.getFuelLevel(),
                        fuel,
                        damages));
    }

    private ReturnFeeSettlement settlementFor(ReturnFees computed, ReturnFeeSettlement asked, boolean depositHeld) {
        if (computed.total() == 0) {
            return ReturnFeeSettlement.AUCUN;
        }
        ReturnFeeSettlement chosen = asked != null && asked != ReturnFeeSettlement.AUCUN
                ? asked
                : depositHeld ? ReturnFeeSettlement.CAUTION : ReturnFeeSettlement.ESPECES;
        if (chosen == ReturnFeeSettlement.CAUTION && !depositHeld) {
            throw new ApiException(HttpStatus.CONFLICT, DEPOSIT_NOT_RECEIVED, "Aucune caution reçue : rien à retenir.");
        }
        if (chosen == ReturnFeeSettlement.EN_LIGNE && !features.isEnabled(Feature.PAYMENT_SECURE)) {
            throw new ApiException(HttpStatus.CONFLICT, ONLINE_UNAVAILABLE, "Le paiement en ligne est indisponible.");
        }
        return chosen;
    }

    /** Frais retenus sur la caution ou reçus en espèces : la commission est due par l'établissement (RG-17). */
    private void recordDirect(UUID userId, Reservation reservation, ReturnFee fee) {
        var payment = payments.requestCash(
                TransactionType.FRAIS,
                fee.getId(),
                reservation.getClientId(),
                reservation.getParkingId(),
                PaymentPurpose.FRAIS_SUPPLEMENTAIRES,
                fee.total());
        payment = payments.collectCash(
                TransactionType.FRAIS, fee.getId(), fee.total(), PaymentChannel.ESPECES, userId, clock.instant());
        long due = CommissionCalculator.commission(fee.commissionable(), fee.getRateBp(), null);
        commissions.recordDue(
                reservation.getParkingId(),
                // Jamais l'appelant : un gestionnaire peut saisir le retour, la dette reste au propriétaire.
                parkings.ownerOf(reservation.getParkingId()),
                TransactionType.FRAIS.name(),
                fee.getId(),
                payment.getId(),
                fee.commissionable(),
                fee.getRateBp(),
                due);
        if (due > 0) {
            notices.commissionDue(reservation, due);
        }
    }

    private Inspection startOf(Reservation reservation) {
        return inspections
                .findByReservationIdAndType(reservation.getId(), InspectionType.DEPART)
                .orElseThrow(() -> new ApiException(
                        HttpStatus.CONFLICT, INSPECTION_REQUIRED, "L'état des lieux de départ est introuvable."));
    }

    private Reservation find(UUID reservationId) {
        return reservations
                .findById(reservationId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, ErrorCode.NOT_FOUND, "Introuvable."));
    }
}
