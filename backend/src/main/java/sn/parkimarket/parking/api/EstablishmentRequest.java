package sn.parkimarket.parking.api;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.UUID;
import sn.parkimarket.parking.application.NewEstablishment;
import sn.parkimarket.parking.domain.EstablishmentType;

@Schema(name = "EstablishmentInput")
public record EstablishmentRequest(
        @NotNull EstablishmentType type,
        @NotBlank @Size(max = 120) String name,
        @Size(max = 2000) String description,
        @NotBlank @Size(max = 30) String ninea,
        @NotBlank @Size(max = 50) String rccm,
        @NotBlank @Size(max = 24) String phone,
        @NotBlank @Size(max = 200) String address,
        @NotNull UUID cityId,
        UUID districtId,

        @DecimalMin("-90") @DecimalMax("90") @Digits(integer = 2, fraction = 6)
        BigDecimal latitude,

        @DecimalMin("-180") @DecimalMax("180") @Digits(integer = 3, fraction = 6)
        BigDecimal longitude) {

    NewEstablishment toData() {
        return new NewEstablishment(
                type, name, description, ninea, rccm, phone, address, cityId, districtId, latitude, longitude);
    }
}
