package sn.parkimarket.rental.api;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import sn.parkimarket.common.storage.ImageSet;
import sn.parkimarket.common.storage.ImageUrls;
import sn.parkimarket.rental.application.RentalDisputeService;
import sn.parkimarket.rental.domain.DisputeDecision;
import sn.parkimarket.rental.domain.DisputeSide;
import sn.parkimarket.rental.domain.DisputeStatus;

/** F-CLI-54, F-ADM-40 : un litige de location, avec les deux versions et les pièces privées. */
@Schema(name = "RentalDispute")
public record DisputeResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID id,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) DisputeSide openedBy,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) DisputeStatus status,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String reason,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String description,
        @Schema(description = "Version de l'autre partie") String response,
        Instant respondedAt,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Instant openedAt,
        DisputeDecision decision,
        Long decisionAmount,
        String decisionNote,
        Instant decidedAt,

        @Schema(
                requiredMode = Schema.RequiredMode.REQUIRED,
                description = "Dette de l'établissement, déduite au règlement suivant")
        long debtAmount,

        @Schema(
                requiredMode = Schema.RequiredMode.REQUIRED,
                description = "RG-21 : commission rendue à l'établissement, car il garde moins")
        long commissionCredit,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "Pièces du client")
        List<ImageSet> clientFiles,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "Pièces de l'établissement")
        List<ImageSet> parkingFiles) {

    static DisputeResponse of(RentalDisputeService.View view, ImageUrls images) {
        var d = view.dispute();
        return new DisputeResponse(
                d.getId(),
                d.getOpenedBySide(),
                d.getStatus(),
                d.getReason(),
                d.getDescription(),
                d.getResponse(),
                d.getRespondedAt(),
                d.getCreatedAt(),
                d.getDecision(),
                d.getDecisionAmount(),
                d.getDecisionNote(),
                d.getDecidedAt(),
                d.getDebtAmount(),
                d.getCommissionCredit(),
                view.clientFiles().stream().map(images::privateImage).toList(),
                view.parkingFiles().stream().map(images::privateImage).toList());
    }
}
