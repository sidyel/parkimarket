package sn.parkimarket.spot.application;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.parking.application.ParkingAccess;
import sn.parkimarket.spot.domain.ParkingSpot;
import sn.parkimarket.spot.domain.SpotBooking;
import sn.parkimarket.spot.infrastructure.ParkingSpotRepository;

/** Une réservation avec ce qu'il faut pour l'afficher : numéro de place, établissement, état des fonds. */
@Component
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class SpotBookingViews {

    public record View(SpotBooking booking, String spotNumber, String parkingName, String fundsState) {}

    private final ParkingSpotRepository spots;
    private final ParkingAccess parkings;
    private final SpotLifecycleService lifecycle;

    public List<View> of(List<SpotBooking> list) {
        Map<UUID, String> numbers =
                spots
                        .findAllById(list.stream()
                                .map(SpotBooking::getSpotId)
                                .distinct()
                                .toList())
                        .stream()
                        .collect(Collectors.toMap(ParkingSpot::getId, ParkingSpot::getNumber));
        Map<UUID, String> names = list.stream()
                .map(SpotBooking::getParkingId)
                .distinct()
                .collect(Collectors.toMap(id -> id, id -> parkings.info(id).name()));
        return list.stream()
                .map(booking -> new View(
                        booking,
                        numbers.get(booking.getSpotId()),
                        names.get(booking.getParkingId()),
                        lifecycle.fundsState(booking)))
                .toList();
    }

    public View of(SpotBooking booking) {
        return of(List.of(booking)).get(0);
    }
}
