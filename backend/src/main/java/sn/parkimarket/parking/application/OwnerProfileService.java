package sn.parkimarket.parking.application;

import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Function;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.admin.application.SettingService;
import sn.parkimarket.common.error.ApiException;
import sn.parkimarket.common.image.ImageSanitizer;
import sn.parkimarket.common.storage.FileStorage;
import sn.parkimarket.common.storage.FileType;
import sn.parkimarket.common.storage.Folders;
import sn.parkimarket.common.storage.Uploads;
import sn.parkimarket.common.storage.Visibility;
import sn.parkimarket.parking.application.EstablishmentService.Dossier;
import sn.parkimarket.parking.domain.OpeningHours;
import sn.parkimarket.parking.domain.Parking;
import sn.parkimarket.parking.domain.ParkingStatus;
import sn.parkimarket.parking.domain.ServiceType;
import sn.parkimarket.parking.infrastructure.ParkingRepository;

/** F-PRO-02, F-PRO-03 : profil des établissements validés, par leur propriétaire (SEC-03). */
@Service
@RequiredArgsConstructor
@Transactional
public class OwnerProfileService {

    private final ParkingRepository parkings;
    private final EstablishmentService establishments;
    private final SettingService settings;
    private final ApplicationEventPublisher events;
    private final ImageSanitizer sanitizer;
    private final FileStorage storage;

    public enum Picture {
        LOGO,
        BANNER
    }

    public record Profile(
            NewEstablishment information,
            boolean acceptsDirectPayment,
            Set<OpeningHours> openingHours,
            Set<ServiceType> services) {}

    /** Les établissements suspendus restent consultables. */
    @Transactional(readOnly = true)
    public List<Dossier> mine(UUID ownerId) {
        return parkings.findByOwnerIdAndDeletedAtIsNullOrderByCreatedAtDesc(ownerId).stream()
                .filter(OwnerProfileService::published)
                .map(establishments::dossier)
                .toList();
    }

    @Transactional(readOnly = true)
    public Dossier get(UUID ownerId, UUID id) {
        return establishments.dossier(owned(ownerId, id));
    }

    public Dossier update(UUID ownerId, UUID id, Profile profile, String ip) {
        Parking parking = editable(ownerId, id);
        Parking.Details details = establishments.details(ownerId, profile.information());
        boolean proofs = !Objects.equals(parking.getNinea(), details.ninea())
                || !Objects.equals(parking.getRccm(), details.rccm());
        parking.updateProfile(details, profile.acceptsDirectPayment(), profile.openingHours(), profile.services());
        events.publishEvent(new ParkingProfileChanged(parking.getId()));
        parkings.saveAndFlush(parking);
        if (proofs) {
            establishments.proofChanged(parking, ip);
        }
        return establishments.dossier(parking);
    }

    public Dossier changePicture(UUID ownerId, UUID id, Picture picture, byte[] content) {
        Parking parking = editable(ownerId, id);
        ImageSanitizer.Photo photo = sanitizer.process(
                content,
                new ImageSanitizer.Limits(
                        settings.getInt("files.photo.max_bytes"),
                        settings.getInt("files.photo.max_pixels"),
                        settings.getInt("files.establishment.max_side")));
        FileType type = FileType.valueOf(photo.type().name());
        String publicId = storage.upload(Folders.establishment(id), photo.content(), type, Visibility.PUBLIC);
        Uploads.afterRollback(() -> storage.delete(publicId, type, Visibility.PUBLIC));
        replace(parking, picture, publicId);
        return establishments.dossier(parking);
    }

    public void removePicture(UUID ownerId, UUID id, Picture picture) {
        replace(editable(ownerId, id), picture, null);
    }

    private void replace(Parking parking, Picture picture, String publicId) {
        Function<Parking, String> current =
                picture == Picture.LOGO ? Parking::getLogoPublicId : Parking::getBannerPublicId;
        Consumer<String> change = picture == Picture.LOGO ? parking::changeLogo : parking::changeBanner;
        String previous = current.apply(parking);
        change.accept(publicId);
        if (previous != null) {
            // L'ancienne image ne sert plus une fois le changement enregistré.
            Uploads.afterCommit(() -> storage.delete(previous, FileType.JPEG, Visibility.PUBLIC));
        }
    }

    private Parking editable(UUID ownerId, UUID id) {
        Parking parking = owned(ownerId, id);
        if (parking.getStatus() != ParkingStatus.VALIDE) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    EstablishmentService.LOCKED,
                    "Le statut de l'établissement ne permet pas cette modification.");
        }
        return parking;
    }

    private Parking owned(UUID ownerId, UUID id) {
        Parking parking = establishments.owned(ownerId, id);
        if (!published(parking)) {
            throw new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "Introuvable.");
        }
        return parking;
    }

    private static boolean published(Parking parking) {
        return parking.getStatus() == ParkingStatus.VALIDE || parking.getStatus() == ParkingStatus.SUSPENDU;
    }
}
