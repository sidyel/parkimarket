package sn.parkimarket.rental.application;

import java.util.Collection;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.finance.application.TransactionLabels;
import sn.parkimarket.rental.domain.Reservation;
import sn.parkimarket.rental.infrastructure.ReservationRepository;

@Component
@RequiredArgsConstructor
class ReservationTransactionLabels implements TransactionLabels {

    private final ReservationRepository reservations;
    private final sn.parkimarket.rental.infrastructure.ReturnFeeRepository fees;

    @Override
    @Transactional(readOnly = true)
    public Map<UUID, String> references(Collection<UUID> transactionIds) {
        Map<UUID, String> labels = reservations.findAllById(transactionIds).stream()
                .collect(Collectors.toMap(Reservation::getId, Reservation::getReference));
        // Les frais d'un retour (type FRAIS) portent le numéro de leur réservation.
        for (var fee : fees.findAllById(transactionIds)) {
            reservations
                    .findById(fee.getReservationId())
                    .ifPresent(reservation -> labels.put(fee.getId(), reservation.getReference()));
        }
        return labels;
    }
}
