package sn.parkimarket.user.api;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import sn.parkimarket.user.application.IdentityService;
import sn.parkimarket.user.domain.IdentityDocumentType;
import sn.parkimarket.user.domain.IdentityStatus;

/** Identité d'un client telle que l'API la montre : le numéro est toujours masqué (SEC-10). */
@Schema(name = "Identity")
public record IdentityResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID userId,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String firstName,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String lastName,
        LocalDate birthDate,
        LocalDate licenseDate,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean verified,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<Document> documents) {

    @Schema(name = "IdentityDocument")
    public record Document(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            UUID id,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            IdentityDocumentType type,

            @Schema(description = "Numéro masqué, 4 derniers caractères visibles")
            String maskedNumber,

            LocalDate expiresOn,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            IdentityStatus status,

            String rejectionReason,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            Instant createdAt) {

        public static Document of(IdentityService.DocumentView view) {
            return new Document(
                    view.id(),
                    view.type(),
                    view.maskedNumber(),
                    view.expiresOn(),
                    view.status(),
                    view.rejectionReason(),
                    view.createdAt());
        }
    }

    public static IdentityResponse of(IdentityService.Overview overview) {
        return new IdentityResponse(
                overview.userId(),
                overview.firstName(),
                overview.lastName(),
                overview.birthDate(),
                overview.licenseDate(),
                overview.verified(),
                overview.documents().stream().map(Document::of).toList());
    }
}
