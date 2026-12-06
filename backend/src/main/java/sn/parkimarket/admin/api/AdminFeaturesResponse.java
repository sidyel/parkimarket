package sn.parkimarket.admin.api;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import sn.parkimarket.admin.application.ImplementedFeatures;
import sn.parkimarket.admin.domain.Feature;

@Schema(
        name = "AdminFeatures",
        description = "Modules et lot de disponibilité de ceux qui ne sont pas encore construits")
public record AdminFeaturesResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean subscriptions,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean promotions,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean tenders,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean imports,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean paymentSecure,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean paymentDirect,

        @Schema(
                requiredMode = Schema.RequiredMode.REQUIRED,
                description = "Module (nom de la propriété) → lot qui le construit ; absent si le module existe")
        Map<String, Integer> availableFromLot) {

    static AdminFeaturesResponse of(Set<Feature> enabled, ImplementedFeatures implemented) {
        FeaturesResponse flags = FeaturesResponse.of(enabled);
        Map<String, Integer> pending = new LinkedHashMap<>();
        for (Feature feature : Feature.values()) {
            if (!implemented.isImplemented(feature)) {
                pending.put(propertyName(feature), feature.lot());
            }
        }
        return new AdminFeaturesResponse(
                flags.subscriptions(),
                flags.promotions(),
                flags.tenders(),
                flags.imports(),
                flags.paymentSecure(),
                flags.paymentDirect(),
                pending);
    }

    private static String propertyName(Feature feature) {
        return switch (feature) {
            case SUBSCRIPTIONS -> "subscriptions";
            case PROMOTIONS -> "promotions";
            case TENDERS -> "tenders";
            case IMPORTS -> "imports";
            case PAYMENT_SECURE -> "paymentSecure";
            case PAYMENT_DIRECT -> "paymentDirect";
        };
    }
}
