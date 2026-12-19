package sn.parkimarket.rental.api;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.List;
import sn.parkimarket.common.storage.ImageSet;
import sn.parkimarket.common.storage.ImageUrls;
import sn.parkimarket.rental.application.InspectionService;
import sn.parkimarket.rental.domain.InspectionType;

/** F-PRO-32, F-CLI-28 : un état des lieux, avec ses photos en adresses signées (privées). */
@Schema(name = "Inspection")
public record InspectionResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) java.util.UUID id,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) InspectionType type,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int mileage,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "Huitièmes de réservoir, de 0 à 8")
        int fuelLevel,

        String notes,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<String> damages,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Instant performedAt,

        @Schema(description = "Absent tant que le client n'a pas signé")
        Instant signedAt,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "Dernier moment pour signer")
        Instant signUntil,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "Le client peut encore signer")
        boolean signable,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "Photos de l'établissement")
        List<ImageSet> photos,

        @Schema(description = "Commentaire de désaccord du client, laissé à la signature")
        String clientComment,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "Photos ajoutées par le client")
        List<ImageSet> clientPhotos) {

    static InspectionResponse of(InspectionService.View view, ImageUrls images) {
        var i = view.inspection();
        return new InspectionResponse(
                i.getId(),
                i.getType(),
                i.getMileage(),
                i.getFuelLevel(),
                i.getNotes(),
                i.getDamages(),
                i.getPerformedAt(),
                i.getSignedAt(),
                i.getSignUntil(),
                view.signable(),
                view.photoIds().stream().map(images::privateImage).toList(),
                i.getClientComment(),
                view.clientPhotoIds().stream().map(images::privateImage).toList());
    }
}
