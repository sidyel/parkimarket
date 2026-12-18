package sn.parkimarket.listing.application;

import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.admin.application.SettingService;
import sn.parkimarket.listing.application.SearchCriteria.Sort;
import sn.parkimarket.listing.domain.ListingType;
import sn.parkimarket.listing.infrastructure.ListingSearchRepository;
import sn.parkimarket.listing.infrastructure.ListingSearchRepository.CityCount;
import sn.parkimarket.listing.infrastructure.ListingSearchRepository.ParkingCount;
import sn.parkimarket.parking.application.PublicParkingService;

/** F-CLI-10, SEO-22 : l'accueil ne montre que des annonces réellement visibles. */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class HomeService {

    private final SearchService search;
    private final ListingSearchRepository repository;
    private final PublicParkingService parkings;
    private final SettingService settings;

    public record Popular(ParkingCount counts, String logoPublicId) {}

    public record Home(List<SearchService.Hit> featured, List<Popular> parkings, List<CityCount> cities) {}

    public Home home() {
        var criteria = new SearchCriteria(
                ListingType.LOCATION,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                false,
                false,
                null,
                Sort.RECENT,
                1,
                null,
                null,
                null);
        return new Home(
                search.featured(criteria, settings.getInt("home.featured_count")),
                repository.topParkings(settings.getInt("home.parkings_count")).stream()
                        .map(counts -> new Popular(
                                counts, parkings.bySlug(counts.slug()).parking().getLogoPublicId()))
                        .toList(),
                repository.topCities(settings.getInt("home.cities_count")));
    }
}
