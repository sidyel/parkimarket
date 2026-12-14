package sn.parkimarket.parking.api;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import sn.parkimarket.common.storage.ImageUrls;
import sn.parkimarket.parking.application.EstablishmentService.Dossier;
import sn.parkimarket.user.domain.User;

/** Fiche vue par l'administrateur. La version accompagne chaque décision. */
@Schema(name = "AdminParking")
public record AdminParking(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) EstablishmentResponse establishment,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long version,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String ownerName,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String ownerPhone,
        String ownerEmail,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Instant submittedAt,
        Instant reviewedAt) {

    static AdminParking of(Dossier dossier, User owner, ImageUrls images) {
        return new AdminParking(
                EstablishmentResponse.of(dossier, images),
                dossier.parking().getVersion(),
                owner.getFirstName() + " " + owner.getLastName(),
                owner.getPhone(),
                owner.getEmail(),
                dossier.parking().getSubmittedAt(),
                dossier.parking().getReviewedAt());
    }
}
