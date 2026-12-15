package sn.parkimarket.rental.application;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.admin.application.SettingService;
import sn.parkimarket.common.error.ApiException;
import sn.parkimarket.common.error.ErrorCode;
import sn.parkimarket.common.time.BusinessTime;
import sn.parkimarket.listing.application.PublicListingService;
import sn.parkimarket.rental.domain.ReservationStatus;
import sn.parkimarket.rental.infrastructure.AvailabilityRepository;
import sn.parkimarket.rental.infrastructure.AvailabilityRepository.Slot;

/** F-CLI-20 : les périodes indisponibles d'une annonce de location, à griser dans le calendrier. */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AvailabilityService {

    private final PublicListingService listings;
    private final AvailabilityRepository availability;
    private final SettingService settings;

    /**
     * @param from début de la fenêtre, heure de Dakar
     * @return périodes bloquées (réservations avec leur marge de préparation, maintenance), fusionnées
     */
    public List<Slot> blocked(UUID listingId, LocalDateTime from, LocalDateTime to) {
        Instant start = BusinessTime.toInstant(from);
        Instant end = BusinessTime.toInstant(to);
        if (!end.isAfter(start)
                || Duration.between(start, end).toDays() > settings.getInt("rental.availability_max_days")) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST, ErrorCode.VALIDATION_ERROR, "Fenêtre de dates invalide ou trop longue.");
        }
        var fiche = listings.byId(listingId);
        if (fiche.view().rental() == null) {
            throw new ApiException(HttpStatus.NOT_FOUND, ErrorCode.NOT_FOUND, "Introuvable.");
        }
        return merge(availability.blocked(
                fiche.view().listing().getVehicleId(), start, end, ReservationStatus.blockingNames()));
    }

    /** Réunit les périodes qui se chevauchent ou se touchent. */
    static List<Slot> merge(List<Slot> slots) {
        List<Slot> merged = new ArrayList<>();
        for (Slot slot :
                slots.stream().sorted(Comparator.comparing(Slot::startsAt)).toList()) {
            if (!merged.isEmpty() && !slot.startsAt().isAfter(merged.getLast().endsAt())) {
                Slot last = merged.removeLast();
                merged.add(new Slot(
                        last.startsAt(), slot.endsAt().isAfter(last.endsAt()) ? slot.endsAt() : last.endsAt()));
            } else {
                merged.add(slot);
            }
        }
        return merged;
    }
}
