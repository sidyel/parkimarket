package sn.parkimarket.admin.infrastructure;

import java.util.UUID;
import sn.parkimarket.admin.domain.District;

public interface DistrictRepository extends ReferentialRepository<District> {
    boolean existsByCityIdAndDeletedAtIsNull(UUID cityId);
}
