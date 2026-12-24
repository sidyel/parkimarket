package sn.parkimarket.alert.domain;

import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;
import sn.parkimarket.listing.domain.ListingType;

/**
 * Les critères d'une recherche enregistrée (F-CLI-11). Seul le type d'offre est toujours fixé ; le reste est
 * facultatif.
 */
public record AlertCriteria(
        ListingType type,
        String city,
        String district,
        UUID brand,
        UUID model,
        List<String> category,
        Integer yearMin,
        Integer yearMax,
        Long priceMin,
        Long priceMax,
        String fuel,
        String gearbox,
        Integer seats,
        Boolean chauffeur,
        Boolean airConditioning,
        @Size(max = 80) String q) {

    public AlertCriteria {
        type = type == null ? ListingType.LOCATION : type;
    }
}
