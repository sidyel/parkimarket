package sn.parkimarket.rental.application;

import java.time.Instant;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.finance.domain.CommissionCalculator;
import sn.parkimarket.payment.application.ParkingCollections;
import sn.parkimarket.rental.domain.Reservation;
import sn.parkimarket.rental.infrastructure.ReservationRepository;

/**
 * Le chiffre d'affaires d'un établissement sur une période (F-PRO-60) : une seule définition, utilisée par le tableau
 * de bord et par les statistiques (F-PRO-65). L'appelant contrôle qui a le droit de le voir (jamais un gestionnaire).
 */
@Component
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class RentalRevenue {

    /**
     * @param collected encaissé sur la période, en ligne et en direct, hors frais de service
     * @param afterCommission le même, moins la commission au taux figé sur chaque réservation
     * @param perReservation l'encaissé de chaque réservation (la somme vaut {@code collected})
     * @param reservations les réservations concernées ; une transaction qui n'en est pas une (place, achat) n'y figure pas
     */
    public record Result(
            long collected,
            long afterCommission,
            Map<UUID, Long> perReservation,
            Map<UUID, Reservation> reservations) {}

    private final ParkingCollections collections;
    private final ReservationRepository reservations;

    /** Encaissé sur la période, en ligne et en direct, hors frais de service (ils reviennent à la plateforme). */
    public Result of(UUID parkingId, Instant from, Instant to) {
        java.util.List<ParkingCollections.Online> online = collections.online(parkingId, from, to);
        java.util.List<ParkingCollections.Cash> cash = collections.cash(parkingId, from, to);
        Set<UUID> ids = new HashSet<>();
        online.forEach(payment -> ids.add(payment.transactionId()));
        cash.forEach(payment -> ids.add(payment.transactionId()));
        Map<UUID, Reservation> paidFor = reservations.findAllById(ids).stream()
                .collect(Collectors.toMap(Reservation::getId, Function.identity()));

        Map<UUID, Long> perReservation = new HashMap<>();
        cash.forEach(payment -> perReservation.merge(payment.transactionId(), payment.received(), Long::sum));
        for (ParkingCollections.Online payment : online) {
            Reservation reservation = paidFor.get(payment.transactionId());
            long kept = payment.paid() - payment.refunded();
            long fee = reservation == null ? 0 : reservation.getServiceFee();
            // Après un remboursement partiel, la part de frais suit la part gardée, comme à la libération (8.7).
            perReservation.merge(payment.transactionId(), kept * (payment.paid() - fee) / payment.paid(), Long::sum);
        }
        long collected = 0;
        long commission = 0;
        for (var line : perReservation.entrySet()) {
            collected += line.getValue();
            Reservation reservation = paidFor.get(line.getKey());
            if (reservation != null) {
                commission += CommissionCalculator.commission(line.getValue(), reservation.getCommissionRateBp(), null);
            }
        }
        return new Result(collected, collected - commission, perReservation, paidFor);
    }
}
