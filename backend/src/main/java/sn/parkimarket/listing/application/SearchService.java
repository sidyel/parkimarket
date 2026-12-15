package sn.parkimarket.listing.application;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.admin.application.SettingService;
import sn.parkimarket.common.text.Slugs;
import sn.parkimarket.listing.infrastructure.ListingSearchRepository;
import sn.parkimarket.listing.infrastructure.ListingSearchRepository.Row;
import sn.parkimarket.vehicle.application.VehicleViews;
import sn.parkimarket.vehicle.domain.VehiclePhoto;

/** F-CLI-11, F-CLI-12. */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class SearchService {

    private final ListingSearchRepository search;
    private final VehicleViews vehicles;
    private final SettingService settings;

    /** @param photoPublicId {@code null} si l'annonce n'a pas de photo */
    public record Hit(Row row, String path, String photoPublicId) {}

    public record Result(List<Hit> hits, long total, int page, int pageSize) {}

    public Result search(SearchCriteria criteria) {
        int size = settings.getInt("search.page_size");
        List<Row> rows = search.page(criteria, size);
        Map<Object, String> photos =
                vehicles
                        .photosByIds(rows.stream()
                                .map(Row::photoId)
                                .filter(Objects::nonNull)
                                .toList())
                        .stream()
                        .collect(Collectors.toMap(VehiclePhoto::getId, VehiclePhoto::getPublicId, (a, b) -> a));
        List<Hit> hits = rows.stream()
                .map(row -> new Hit(
                        row,
                        "/vehicule/" + Slugs.of(row.title()) + "-" + row.shortCode(),
                        row.photoId() == null ? null : photos.get(row.photoId())))
                .toList();
        return new Result(hits, search.count(criteria), criteria.page(), size);
    }
}
