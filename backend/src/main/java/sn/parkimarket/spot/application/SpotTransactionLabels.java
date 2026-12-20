package sn.parkimarket.spot.application;

import java.util.Collection;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.finance.application.TransactionLabels;
import sn.parkimarket.spot.domain.SpotBooking;
import sn.parkimarket.spot.infrastructure.SpotBookingRepository;

/** Numéros lisibles des réservations de places sur les relevés de règlement. */
@Component
@RequiredArgsConstructor
class SpotTransactionLabels implements TransactionLabels {

    private final SpotBookingRepository bookings;

    @Override
    @Transactional(readOnly = true)
    public Map<UUID, String> references(Collection<UUID> transactionIds) {
        return bookings.findAllById(transactionIds).stream()
                .collect(Collectors.toMap(SpotBooking::getId, SpotBooking::getReference));
    }
}
