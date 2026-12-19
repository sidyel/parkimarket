package sn.parkimarket.rental.infrastructure;

import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import sn.parkimarket.rental.domain.RentalDisputeFile;

public interface RentalDisputeFileRepository extends JpaRepository<RentalDisputeFile, UUID> {

    List<RentalDisputeFile> findByDisputeIdInOrderByPosition(Collection<UUID> disputeIds);
}
