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

    @Override
    @Transactional(readOnly = true)
    public Map<UUID, String> references(Collection<UUID> transactionIds) {
        return reservations.findAllById(transactionIds).stream()
                .collect(Collectors.toMap(Reservation::getId, Reservation::getReference));
    }
}
