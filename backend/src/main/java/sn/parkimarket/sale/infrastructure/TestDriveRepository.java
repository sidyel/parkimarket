package sn.parkimarket.sale.infrastructure;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import sn.parkimarket.sale.domain.TestDrive;
import sn.parkimarket.sale.domain.TestDriveStatus;

public interface TestDriveRepository extends JpaRepository<TestDrive, UUID> {

    boolean existsByListingIdIn(java.util.Collection<UUID> listingIds);

    List<TestDrive> findTop100ByParkingIdOrderByCreatedAtDesc(UUID parkingId);

    List<TestDrive> findTop100ByClientIdOrderByCreatedAtDesc(UUID clientId);

    boolean existsByClientIdAndParkingIdAndStatus(UUID clientId, UUID parkingId, TestDriveStatus status);

    boolean existsByClientIdAndListingIdAndStatusIn(UUID clientId, UUID listingId, List<TestDriveStatus> statuses);

    boolean existsByClientId(UUID clientId);
}
