package sn.parkimarket.parking.application;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.admin.application.ReferentialService;
import sn.parkimarket.admin.domain.ReferentialType;
import sn.parkimarket.common.error.ApiException;
import sn.parkimarket.common.error.ErrorCode;
import sn.parkimarket.parking.domain.OpeningHours;
import sn.parkimarket.parking.domain.Parking;
import sn.parkimarket.parking.domain.ParkingPhoto;
import sn.parkimarket.parking.domain.ParkingStatus;
import sn.parkimarket.parking.domain.ServiceType;
import sn.parkimarket.parking.infrastructure.ParkingPhotoRepository;
import sn.parkimarket.parking.infrastructure.ParkingRepository;
import sn.parkimarket.user.application.UserService;
import sn.parkimarket.user.domain.User;

/** F-CLI-15, RG-04 : ce qu'un visiteur voit d'un établissement. Ni téléphone, ni NINEA, ni pièces. */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PublicParkingService {

    private final ParkingRepository parkings;
    private final ParkingPhotoRepository photos;
    private final ReferentialService referentials;
    private final UserService users;

    public record Page(
            Parking parking,
            String cityName,
            String citySlug,
            String districtName,
            String districtSlug,
            List<OpeningHours> openingHours,
            List<ServiceType> services,
            List<String> photoIds) {}

    /** F-CLI-13 : un point de la carte. */
    public record MapPoint(String slug, String name, double latitude, double longitude, String address) {}

    @Transactional(readOnly = true)
    public List<MapPoint> onMap() {
        return parkings.findOnMap(org.springframework.data.domain.PageRequest.of(0, 500)).stream()
                .map(parking -> new MapPoint(
                        parking.getSlug(),
                        parking.getName(),
                        parking.getLatitude().doubleValue(),
                        parking.getLongitude().doubleValue(),
                        parking.getAddress()))
                .toList();
    }

    public Page bySlug(String slug) {
        return parkings.findBySlugAndDeletedAtIsNull(slug)
                .filter(this::visible)
                .map(this::page)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, ErrorCode.NOT_FOUND, "Introuvable."));
    }

    /** Pour la fiche d'une annonce déjà reconnue visible. */
    public Page of(UUID parkingId) {
        return page(parkings.findById(parkingId).orElseThrow());
    }

    private boolean visible(Parking parking) {
        return parking.getStatus() == ParkingStatus.VALIDE
                && users.findById(parking.getOwnerId()).filter(User::canSignIn).isPresent();
    }

    private Page page(Parking parking) {
        var city = referentials.city(parking.getCityId());
        var district = parking.getDistrictId() == null
                ? null
                : referentials.list(ReferentialType.DISTRICTS, parking.getCityId()).stream()
                        .filter(item -> Objects.equals(item.getId(), parking.getDistrictId()))
                        .findFirst()
                        .orElse(null);
        return new Page(
                parking,
                city.getName(),
                city.getSlug(),
                district == null ? null : district.getName(),
                district == null ? null : district.getSlug(),
                parking.getOpeningHours().stream()
                        .sorted(Comparator.comparing(OpeningHours::getDayOfWeek))
                        .toList(),
                parking.getServices().stream().sorted().toList(),
                photos.findByParkingIdAndDeletedAtIsNullOrderByCreatedAt(parking.getId()).stream()
                        .map(ParkingPhoto::getPublicId)
                        .toList());
    }
}
