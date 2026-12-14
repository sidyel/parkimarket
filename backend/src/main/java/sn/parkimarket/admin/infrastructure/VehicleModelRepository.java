package sn.parkimarket.admin.infrastructure;

import java.util.UUID;
import sn.parkimarket.admin.domain.VehicleModel;

public interface VehicleModelRepository extends ReferentialRepository<VehicleModel> {
    boolean existsByBrandIdAndDeletedAtIsNull(UUID brandId);

    boolean existsByCategoryIdAndDeletedAtIsNull(UUID categoryId);
}
