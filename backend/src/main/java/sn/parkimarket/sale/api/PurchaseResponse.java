package sn.parkimarket.sale.api;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import sn.parkimarket.sale.application.PurchaseService;
import sn.parkimarket.sale.domain.PurchaseHold;
import sn.parkimarket.sale.domain.PurchaseStatus;

/** Un achat vu par le client et par l'établissement (F-CLI-33 à F-CLI-35, F-PRO-41, F-PRO-42). */
@Schema(name = "Purchase")
public record PurchaseResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID id,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID listingId,

        String listingTitle,

        @Schema(description = "Rempli pour l'établissement") String clientName,

        @Schema(description = "Rempli pour le client") String parkingName,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) PurchaseStatus status,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "FCFA")
        long price,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "FCFA")
        long listedPrice,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "FCFA")
        long depositAmount,

        Instant paymentExpiresAt,
        Instant expiresAt,
        Long finalPrice,

        @Schema(description = "EN_LIGNE, DIRECT ou AUCUN") String balanceMode,

        Long balanceAmount,
        boolean balancePaid,
        Instant handoverDeclaredAt,
        Instant releaseAt,
        Instant keysConfirmedAt,
        Instant disputedAt,

        @Schema(description = "BLOQUES, LIBERES ou REMBOURSES")
        String fundsState,

        @Schema(description = "CLIENT ou PARKING") String desistBy,

        Instant contestUntil,

        @Schema(description = "EN_ATTENTE, CONSERVE, CONTESTE ou REMBOURSE")
        String depositOutcome,

        @Schema(description = "Référence du paiement direct sur lequel le client doit répondre")
        String cashQuestionReference,

        Long cashQuestionAmount,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Instant createdAt) {

    static List<PurchaseResponse> of(PurchaseService service, List<PurchaseHold> holds, boolean forParking) {
        Map<UUID, String> titles = service.titles(holds);
        Map<UUID, String> clients = forParking ? service.clientNames(holds) : Map.of();
        return holds.stream()
                .map(hold -> of(
                        service,
                        hold,
                        titles.get(hold.getListingId()),
                        clients.get(hold.getClientId()),
                        forParking ? null : service.parkingName(hold.getParkingId())))
                .toList();
    }

    static PurchaseResponse of(PurchaseService service, PurchaseHold hold, boolean forParking) {
        return of(service, List.of(hold), forParking).get(0);
    }

    private static PurchaseResponse of(
            PurchaseService service, PurchaseHold hold, String title, String client, String parking) {
        var question = service.cashQuestion(hold);
        return new PurchaseResponse(
                hold.getId(),
                hold.getListingId(),
                title,
                client,
                parking,
                hold.getStatus(),
                hold.getPrice(),
                hold.getListedPrice(),
                hold.getDepositAmount(),
                hold.getPaymentExpiresAt(),
                hold.getExpiresAt(),
                hold.getFinalPrice(),
                hold.getBalanceMode(),
                hold.getBalanceAmount(),
                hold.balanceSettled(),
                hold.getHandoverDeclaredAt(),
                hold.getReleaseAt(),
                hold.getKeysConfirmedAt(),
                hold.getDisputedAt(),
                service.fundsState(hold),
                hold.getDesistBy(),
                hold.getContestUntil(),
                hold.getDepositOutcome(),
                question.map(q -> q.reference()).orElse(null),
                question.map(q -> q.amount()).orElse(null),
                hold.getCreatedAt());
    }
}
