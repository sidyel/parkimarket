package sn.parkimarket.admin.api;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.Set;
import sn.parkimarket.admin.domain.Feature;

@Schema(name = "Features", description = "État des modules activables (cahier des charges 9.7)")
public record FeaturesResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean subscriptions,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean promotions,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean tenders,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean imports,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean paymentSecure,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean paymentDirect) {

    static FeaturesResponse of(Set<Feature> enabled) {
        return new FeaturesResponse(
                enabled.contains(Feature.SUBSCRIPTIONS),
                enabled.contains(Feature.PROMOTIONS),
                enabled.contains(Feature.TENDERS),
                enabled.contains(Feature.IMPORTS),
                enabled.contains(Feature.PAYMENT_SECURE),
                enabled.contains(Feature.PAYMENT_DIRECT));
    }
}
