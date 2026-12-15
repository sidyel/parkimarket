package sn.parkimarket.parking.application;

import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.parking.domain.Parking;
import sn.parkimarket.parking.infrastructure.ParkingRepository;

/** Ce que les autres modules ont le droit de savoir d'un établissement, sans toucher à son repository. */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ParkingLookup {

    private final ParkingRepository parkings;

    public Optional<String> nameOf(UUID id) {
        return parkings.findByIdAndDeletedAtIsNull(id).map(Parking::getName);
    }

    public Map<UUID, String> namesOf(Collection<UUID> ids) {
        return parkings.findAllById(ids).stream().collect(Collectors.toMap(Parking::getId, Parking::getName));
    }
}
