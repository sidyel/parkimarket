package sn.parkimarket.admin.api;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.UUID;
import sn.parkimarket.admin.domain.Referential;

@Schema(name = "ReferentialItem", description = "Élément d'un référentiel (F-ADM-23)")
public record ReferentialItem(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID id,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String name,

        @Schema(description = "Catégories, villes, quartiers")
        String slug,

        @Schema(description = "Marque d'un modèle, ville d'un quartier")
        UUID parentId,

        @Schema(description = "Catégorie d'un modèle") UUID categoryId,
        @Schema(description = "Région d'une ville") String region,
        @Schema(description = "Places d'un modèle") Short seats) {

    static ReferentialItem of(Referential item) {
        return new ReferentialItem(
                item.getId(),
                item.getName(),
                item.getSlug(),
                item.getParentId(),
                item.getCategoryId(),
                item.getRegion(),
                item.getSeats());
    }
}
