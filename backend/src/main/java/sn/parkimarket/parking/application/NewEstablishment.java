package sn.parkimarket.parking.application;

import java.math.BigDecimal;
import java.util.UUID;
import sn.parkimarket.parking.domain.EstablishmentType;

/** Informations saisies pour une demande (F-PRO-01). */
public record NewEstablishment(
        EstablishmentType type,
        String name,
        String description,
        String ninea,
        String rccm,
        String phone,
        String address,
        UUID cityId,
        UUID districtId,
        BigDecimal latitude,
        BigDecimal longitude) {}
