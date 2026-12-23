package sn.parkimarket.parking.application;

import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.user.application.AccountBlocker;

/** F-CLI-06 : un propriétaire ferme d'abord ses établissements, avec les mêmes refus, puis supprime son compte. */
@Component
@RequiredArgsConstructor
@Transactional(readOnly = true)
class OwnedParkingBlocker implements AccountBlocker {

    private final ParkingAccess parkings;

    @Override
    public List<String> reasons(UUID userId) {
        return parkings.idsOwnedBy(userId).isEmpty() ? List.of() : List.of("ESTABLISHMENT_OPEN");
    }
}
