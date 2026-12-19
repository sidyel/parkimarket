package sn.parkimarket.rental.application;

import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.common.error.ApiException;
import sn.parkimarket.common.error.ErrorCode;
import sn.parkimarket.finance.application.PayoutService;
import sn.parkimarket.finance.domain.CommissionCalculator;
import sn.parkimarket.parking.application.ParkingAccess;
import sn.parkimarket.payment.application.PaymentTransactions;
import sn.parkimarket.payment.domain.PaymentPurpose;
import sn.parkimarket.payment.domain.TransactionType;
import sn.parkimarket.rental.domain.Reservation;
import sn.parkimarket.rental.domain.ReturnFee;
import sn.parkimarket.rental.domain.ReturnFeeStatus;
import sn.parkimarket.rental.infrastructure.ReservationRepository;
import sn.parkimarket.rental.infrastructure.ReturnFeeRepository;

/**
 * RG-17 : le client paie en ligne les frais de son retour. La commission est retenue sur ce paiement (au taux figé sur
 * la réservation), le reste est reversé à l'établissement ; les dégâts ne portent pas de commission.
 */
@Component
@RequiredArgsConstructor
@Transactional
public class ReturnFeePayments implements PaymentTransactions {

    public static final String NOT_PAYABLE = "RETURN_FEES_NOT_PAYABLE";

    private final ReturnFeeRepository fees;
    private final ReservationRepository reservations;
    private final PayoutService payouts;
    private final ParkingAccess parkings;
    private final Clock clock;

    @Override
    public TransactionType type() {
        return TransactionType.FRAIS;
    }

    @Override
    @Transactional(readOnly = true)
    public Payable payable(UUID transactionId, UUID payerId, Instant now) {
        ReturnFee fee = fees.findById(transactionId).orElseThrow(ReturnFeePayments::missing);
        Reservation reservation = reservations.findById(fee.getReservationId()).orElseThrow(ReturnFeePayments::missing);
        if (!reservation.getClientId().equals(payerId)) {
            throw missing();
        }
        if (fee.getStatus() != ReturnFeeStatus.A_PAYER) {
            throw new ApiException(HttpStatus.CONFLICT, NOT_PAYABLE, "Ces frais n'attendent plus de paiement.");
        }
        return new Payable(
                reservation.getParkingId(),
                fee.total(),
                "Frais de retour " + reservation.getReference(),
                null,
                PaymentPurpose.FRAIS_SUPPLEMENTAIRES);
    }

    @Override
    public PaidOutcome onPaid(UUID transactionId) {
        ReturnFee fee = fees.lockById(transactionId).orElseThrow();
        if (fee.getStatus() == ReturnFeeStatus.A_PAYER) {
            fee.paid(clock.instant());
            Reservation reservation =
                    reservations.findById(fee.getReservationId()).orElseThrow();
            long commission = CommissionCalculator.commission(fee.commissionable(), fee.getRateBp(), null);
            payouts.releaseUpTo(
                    reservation.getParkingId(),
                    parkings.ownerOf(reservation.getParkingId()),
                    TransactionType.FRAIS.name(),
                    fee.getId(),
                    fee.total() - commission,
                    commission,
                    fee.commissionable(),
                    fee.getRateBp());
        }
        return PaidOutcome.PAID;
    }

    @Override
    public void onFailed(UUID transactionId) {
        // Les frais restent à payer : le client peut réessayer.
    }

    private static ApiException missing() {
        return new ApiException(HttpStatus.NOT_FOUND, ErrorCode.NOT_FOUND, "Introuvable.");
    }
}
