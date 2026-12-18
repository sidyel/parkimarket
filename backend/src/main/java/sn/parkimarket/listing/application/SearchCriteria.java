package sn.parkimarket.listing.application;

import java.util.List;
import java.util.UUID;
import sn.parkimarket.listing.domain.ListingType;

/** F-CLI-11 : seul le type d'offre est toujours fixé ; le reste est facultatif. */
public record SearchCriteria(
        ListingType type,
        String citySlug,
        String districtSlug,
        UUID brandId,
        UUID modelId,
        List<String> categorySlugs,
        Integer yearMin,
        Integer yearMax,
        Long priceMin,
        Long priceMax,
        String fuel,
        String gearbox,
        Integer seatsMin,
        boolean withChauffeur,
        boolean airConditioning,
        String keyword,
        Sort sort,
        int page,
        String parkingSlug,
        Double latitude,
        Double longitude) {

    /** F-CLI-12, F-CLI-13 : « DISTANCE » trie du plus proche au plus lointain ; il demande la position du visiteur. */
    public enum Sort {
        RECENT,
        PRICE_ASC,
        PRICE_DESC,
        DISTANCE
    }

    public boolean byDistance() {
        return sort == Sort.DISTANCE && latitude != null && longitude != null;
    }
}
