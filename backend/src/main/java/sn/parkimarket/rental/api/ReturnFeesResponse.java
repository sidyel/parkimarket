package sn.parkimarket.rental.api;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.UUID;
import sn.parkimarket.rental.domain.PricingService.ReturnFees;
import sn.parkimarket.rental.domain.ReturnFee;
import sn.parkimarket.rental.domain.ReturnFeeSettlement;
import sn.parkimarket.rental.domain.ReturnFeeStatus;

/** F-PRO-33, RG-15 à RG-17 : les frais d'une location terminée. Aucun taux de commission n'est montré au client. */
@Schema(name = "ReturnFees")
public record ReturnFeesResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "Identifiant à payer en ligne (type FRAIS)")
        UUID id,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "Retard (RG-15)")
        long lateFee,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "Kilométrage en trop (RG-16)")
        long kmFee,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "Carburant manquant")
        long fuelFee,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "Dégâts, hors commission (RG-17)")
        long damagesFee,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long total,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int lateMinutes,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int extraKm,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int fuelGap,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) ReturnFeeSettlement settlement,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "Part retenue sur la caution")
        long withheld,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) ReturnFeeStatus status,
        Instant paidAt) {

    static ReturnFeesResponse of(ReturnFee fee) {
        return new ReturnFeesResponse(
                fee.getId(),
                fee.getLateFee(),
                fee.getKmFee(),
                fee.getFuelFee(),
                fee.getDamagesFee(),
                fee.total(),
                fee.getLateMinutes(),
                fee.getExtraKm(),
                fee.getFuelGap(),
                fee.getSettlement(),
                fee.getWithheld(),
                fee.getStatus(),
                fee.getPaidAt());
    }

    /** Frais calculés avant validation : rien n'est encore enregistré. */
    @Schema(name = "ReturnFeesPreview")
    public record Preview(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            long lateFee,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            long kmFee,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            long fuelFee,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            long damagesFee,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            long total,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            int lateMinutes,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            int extraKm,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            int fuelGap) {

        static Preview of(ReturnFees fees) {
            return new Preview(
                    fees.late(),
                    fees.km(),
                    fees.fuel(),
                    fees.damages(),
                    fees.total(),
                    fees.lateMinutes(),
                    fees.extraKm(),
                    fees.fuelGap());
        }
    }
}
