package sn.parkimarket.spot.application;

import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.parking.application.ParkingAccess;
import sn.parkimarket.spot.domain.SpotBooking;
import sn.parkimarket.spot.infrastructure.SpotBookingRepository;

/** Ce que le personnel d'un établissement lit de ses réservations de places. */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class SpotOperations {

    private final SpotBookingRepository bookings;
    private final ParkingAccess parkings;

    public List<SpotBooking> list(UUID staffId, UUID parkingId) {
        parkings.require(staffId, parkingId, false);
        return bookings.findTop100ByParkingIdOrderByStartAtDesc(parkingId);
    }
}
