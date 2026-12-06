package sn.parkimarket.admin.application;

import java.util.EnumSet;
import java.util.Set;
import org.springframework.stereotype.Component;
import sn.parkimarket.admin.domain.Feature;

/**
 * Modules dont le code n'existe pas encore : l'administrateur ne peut pas les activer (9.7).
 * Le lot qui construit un module le retire de {@link #NOT_IMPLEMENTED}, et ses contrôleurs portent
 * {@link RequiresFeature}.
 */
@Component
public class ImplementedFeatures {

    private static final Set<Feature> NOT_IMPLEMENTED =
            EnumSet.of(Feature.SUBSCRIPTIONS, Feature.PROMOTIONS, Feature.TENDERS, Feature.IMPORTS);

    public boolean isImplemented(Feature feature) {
        return !NOT_IMPLEMENTED.contains(feature);
    }
}
