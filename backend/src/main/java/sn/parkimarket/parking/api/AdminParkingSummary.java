package sn.parkimarket.parking.api;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.UUID;
import sn.parkimarket.parking.domain.EstablishmentType;
import sn.parkimarket.parking.domain.Parking;
import sn.parkimarket.parking.domain.ParkingStatus;

@Schema(name = "AdminParkingSummary")
public record AdminParkingSummary(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID id,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String name,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) EstablishmentType type,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) ParkingStatus status,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean verified,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Instant submittedAt) {

    static AdminParkingSummary of(Parking parking) {
        return new AdminParkingSummary(
                parking.getId(),
                parking.getName(),
                parking.getType(),
                parking.getStatus(),
                parking.isVerified(),
                parking.getSubmittedAt());
    }
}
