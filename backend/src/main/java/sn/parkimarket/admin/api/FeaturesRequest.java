package sn.parkimarket.admin.api;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import java.util.EnumMap;
import java.util.Map;
import sn.parkimarket.admin.domain.Feature;

/** État voulu de chaque module : tous sont obligatoires, pour qu'un oubli ne désactive rien. */
@Schema(name = "FeaturesUpdate")
public record FeaturesRequest(
        @NotNull @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        Boolean subscriptions,

        @NotNull @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        Boolean promotions,

        @NotNull @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        Boolean tenders,

        @NotNull @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        Boolean imports,

        @NotNull @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        Boolean paymentSecure,

        @NotNull @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        Boolean paymentDirect) {

    Map<Feature, Boolean> toMap() {
        Map<Feature, Boolean> wanted = new EnumMap<>(Feature.class);
        wanted.put(Feature.SUBSCRIPTIONS, subscriptions);
        wanted.put(Feature.PROMOTIONS, promotions);
        wanted.put(Feature.TENDERS, tenders);
        wanted.put(Feature.IMPORTS, imports);
        wanted.put(Feature.PAYMENT_SECURE, paymentSecure);
        wanted.put(Feature.PAYMENT_DIRECT, paymentDirect);
        return wanted;
    }
}
