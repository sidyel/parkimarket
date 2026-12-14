package sn.parkimarket.admin.api;

import org.springframework.http.HttpStatus;
import sn.parkimarket.admin.domain.ReferentialType;
import sn.parkimarket.common.error.ApiException;
import sn.parkimarket.common.error.ErrorCode;

final class ReferentialPaths {

    static final String VALUES = "categories, brands, models, cities, districts, equipments";

    private ReferentialPaths() {}

    static ReferentialType type(String path) {
        return ReferentialType.fromPath(path)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, ErrorCode.NOT_FOUND, "Référentiel inconnu."));
    }
}
