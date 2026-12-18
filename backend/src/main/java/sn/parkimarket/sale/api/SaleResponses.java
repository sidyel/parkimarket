package sn.parkimarket.sale.api;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.UUID;
import sn.parkimarket.sale.application.OfferService;
import sn.parkimarket.sale.application.TestDriveService;
import sn.parkimarket.sale.domain.OfferStatus;
import sn.parkimarket.sale.domain.TestDriveStatus;

/** Réponses des essais et des offres, communes au client et à l'établissement. */
final class SaleResponses {

    private SaleResponses() {}

    @Schema(name = "TestDriveItem")
    record TestDrive(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            UUID id,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            UUID listingId,

            String listingTitle,

            @Schema(description = "Rempli pour l'établissement")
            String clientName,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            Instant proposedAt,

            @Schema(description = "Autre date proposée par l'établissement")
            Instant counterAt,

            Instant confirmedAt,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            TestDriveStatus status) {

        static TestDrive of(TestDriveService.View view) {
            return new TestDrive(
                    view.id(),
                    view.listingId(),
                    view.listingTitle(),
                    view.clientName(),
                    view.proposedAt(),
                    view.counterAt(),
                    view.confirmedAt(),
                    view.status());
        }
    }

    @Schema(name = "PriceOfferItem")
    record Offer(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            UUID id,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            UUID listingId,

            String listingTitle,

            @Schema(description = "Rempli pour l'établissement")
            String clientName,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            long listedPrice,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            long amount,

            Long counterAmount,

            @Schema(description = "Prix retenu, une fois l'offre acceptée")
            Long agreedAmount,

            @Schema(
                    requiredMode = Schema.RequiredMode.REQUIRED,
                    description = "Heure limite de la réponse, ou fin de validité du prix accepté")
            Instant expiresAt,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            OfferStatus status) {

        static Offer of(OfferService.View view) {
            return new Offer(
                    view.id(),
                    view.listingId(),
                    view.listingTitle(),
                    view.clientName(),
                    view.listedPrice(),
                    view.amount(),
                    view.counterAmount(),
                    view.agreedAmount(),
                    view.expiresAt(),
                    view.status());
        }
    }
}
