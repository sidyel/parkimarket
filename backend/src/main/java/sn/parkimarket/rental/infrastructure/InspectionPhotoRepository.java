package sn.parkimarket.rental.infrastructure;

import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import sn.parkimarket.rental.domain.InspectionPhoto;

public interface InspectionPhotoRepository extends JpaRepository<InspectionPhoto, UUID> {

    List<InspectionPhoto> findByInspectionIdInOrderByPosition(Collection<UUID> inspectionIds);
}
