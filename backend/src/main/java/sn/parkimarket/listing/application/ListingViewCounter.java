package sn.parkimarket.listing.application;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.admin.application.SettingService;
import sn.parkimarket.common.time.BusinessTime;
import sn.parkimarket.listing.infrastructure.ListingRepository;
import sn.parkimarket.listing.infrastructure.ListingViewRepository;
import sn.parkimarket.listing.infrastructure.ListingViewRepository.PerDay;
import sn.parkimarket.listing.infrastructure.ListingViewRepository.PerListing;
import sn.parkimarket.parking.application.ParkingAccess;

/**
 * F-PRO-65 : vues d'une annonce par jour. On ne compte ni les robots connus (liste modifiable dans les réglages), ni
 * l'équipe de l'établissement (propriétaire et gestionnaires connectés), et on n'écrit aucune donnée personnelle : un
 * simple compteur par annonce et par jour (jour de Dakar).
 */
@Service
@RequiredArgsConstructor
public class ListingViewCounter {

    private final ListingRepository listings;
    private final ListingViewRepository views;
    private final ParkingAccess parkings;
    private final SettingService settings;
    private final Clock clock;

    /**
     * @param userAgent l'agent du navigateur, seulement pour écarter les robots (jamais conservé)
     * @param viewerId la personne connectée, seulement pour écarter l'équipe (jamais conservée)
     * @return vrai si la vue a été comptée
     */
    @Transactional
    public boolean record(UUID listingId, String userAgent, UUID viewerId) {
        if (isKnownBot(userAgent) || !listings.isVisible(listingId)) {
            return false;
        }
        UUID parkingId = listings.findById(listingId).orElseThrow().getParkingId();
        if (viewerId != null && parkings.staffOf(parkingId).contains(viewerId)) {
            return false;
        }
        views.add(listingId, LocalDate.ofInstant(clock.instant(), BusinessTime.ZONE));
        return true;
    }

    /** Un navigateur sans agent est traité comme un robot. */
    boolean isKnownBot(String userAgent) {
        if (userAgent == null || userAgent.isBlank()) {
            return true;
        }
        String agent = userAgent.toLowerCase(Locale.ROOT);
        return settings.getStringList("stats.bot_user_agents").stream()
                .map(part -> part.toLowerCase(Locale.ROOT))
                .anyMatch(agent::contains);
    }

    /** L'appelant a déjà contrôlé l'accès à l'établissement. */
    @Transactional(readOnly = true)
    public List<PerListing> perListing(UUID parkingId, LocalDate from, LocalDate to) {
        return views.perListing(parkingId, from, to);
    }

    @Transactional(readOnly = true)
    public List<PerDay> perDay(UUID parkingId, LocalDate from, LocalDate to) {
        return views.perDay(parkingId, from, to);
    }
}
