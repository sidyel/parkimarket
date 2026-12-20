package sn.parkimarket.spot.application;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.common.time.BusinessTime;
import sn.parkimarket.parking.application.ParkingAccess;
import sn.parkimarket.spot.domain.ParkingSpot;
import sn.parkimarket.spot.domain.ParkingZone;
import sn.parkimarket.spot.domain.SpotBookingStatus;
import sn.parkimarket.spot.domain.SpotSize;
import sn.parkimarket.spot.domain.SpotType;
import sn.parkimarket.spot.infrastructure.ParkingSpotRepository;
import sn.parkimarket.spot.infrastructure.ParkingZoneRepository;
import sn.parkimarket.spot.infrastructure.SpotBookingRepository;

/** F-CLI-40 : recherche de places par ville, dates, type et taille ; seules les places libres sur la période sortent. */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PublicSpotService {

    private static final int MAX = 100;

    public record Result(ParkingSpot spot, String zoneName, ParkingAccess.Info parking) {}

    private final ParkingAccess parkings;
    private final ParkingSpotRepository spots;
    private final ParkingZoneRepository zones;
    private final SpotBookingRepository bookings;

    public List<Result> search(UUID cityId, SpotType type, SpotSize size, LocalDateTime from, LocalDateTime to) {
        Instant start = from == null ? null : BusinessTime.toInstant(from);
        Instant end = to == null ? null : BusinessTime.toInstant(to);
        List<Result> found = new ArrayList<>();
        for (ParkingAccess.Info parking : parkings.openIn(cityId)) {
            var names = new java.util.HashMap<UUID, String>();
            zones.findByParkingIdAndDeletedAtIsNullOrderByName(parking.id())
                    .forEach(zone -> names.put(zone.getId(), zone.getName()));
            for (ParkingSpot spot : spots.findByParkingIdAndDeletedAtIsNullOrderByNumber(parking.id())) {
                if (spot.isOutOfService()
                        || type != null && spot.getType() != type
                        || size != null && spot.getSize() != size
                        || start != null
                                && end != null
                                && end.isAfter(start)
                                && !bookings.blockingReferences(
                                                spot.getId(), start, end, SpotBookingStatus.blockingNames())
                                        .isEmpty()) {
                    continue;
                }
                found.add(new Result(spot, names.getOrDefault(spot.getZoneId(), ParkingZone.DEFAULT_NAME), parking));
                if (found.size() >= MAX) {
                    return found;
                }
            }
        }
        return found;
    }
}
