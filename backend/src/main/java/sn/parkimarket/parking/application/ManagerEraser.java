package sn.parkimarket.parking.application;

import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.parking.domain.ParkingManager;
import sn.parkimarket.parking.infrastructure.ParkingManagerRepository;
import sn.parkimarket.user.application.AccountEraser;

/** F-CLI-06 : une personne supprimée ne gère plus aucun établissement. */
@Component
@RequiredArgsConstructor
@Transactional
class ManagerEraser implements AccountEraser {

    private final ParkingManagerRepository managers;

    @Override
    public void erase(UUID userId) {
        managers.findByUserIdAndActiveTrue(userId).forEach(ParkingManager::deactivate);
    }
}
