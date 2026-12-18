package sn.parkimarket.sale.application;

import org.springframework.http.HttpStatus;
import sn.parkimarket.common.error.ApiException;
import sn.parkimarket.common.error.ErrorCode;
import sn.parkimarket.sale.domain.SaleException;

final class SaleErrors {

    private SaleErrors() {}

    static ApiException notFound() {
        return new ApiException(HttpStatus.NOT_FOUND, ErrorCode.NOT_FOUND, "Introuvable.");
    }

    /** Une transition refusée par le domaine devient une erreur 409 avec son code. */
    static ApiException conflict(SaleException ex) {
        return new ApiException(HttpStatus.CONFLICT, ex.code(), ex.getMessage());
    }
}
