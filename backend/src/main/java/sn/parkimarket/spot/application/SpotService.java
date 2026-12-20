package sn.parkimarket.spot.application;

import java.time.Clock;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.common.error.ApiException;
import sn.parkimarket.parking.application.ParkingAccess;
import sn.parkimarket.spot.domain.ParkingSpot;
import sn.parkimarket.spot.domain.ParkingZone;
import sn.parkimarket.spot.domain.SpotStatus;
import sn.parkimarket.spot.infrastructure.ParkingSpotRepository;
import sn.parkimarket.spot.infrastructure.ParkingZoneRepository;

/**
 * F-PRO-50, F-PRO-51 : zones, places et tarifs d'un établissement. Seul le personnel de l'établissement y accède
 * (SEC-03) ; une place ou une zone d'un autre établissement est « introuvable ». Pas de module activable : les places
 * sont une fonction de base d'un parking.
 */
@Service
@RequiredArgsConstructor
@Transactional
public class SpotService {

    public static final String ZONE_NOT_EMPTY = "ZONE_NOT_EMPTY";
    public static final String SPOT_NUMBER_TAKEN = "SPOT_NUMBER_TAKEN";
    public static final String ZONE_NAME_TAKEN = "ZONE_NAME_TAKEN";

    private final ParkingZoneRepository zones;
    private final ParkingSpotRepository spots;
    private final sn.parkimarket.spot.infrastructure.SpotBookingRepository bookings;
    private final ParkingAccess parkings;
    private final Clock clock;

    // ----- zones -----

    @Transactional(readOnly = true)
    public List<ParkingZone> zones(UUID userId, UUID parkingId) {
        parkings.require(userId, parkingId, false);
        return zones.findByParkingIdAndDeletedAtIsNullOrderByName(parkingId);
    }

    public ParkingZone createZone(UUID userId, UUID parkingId, String name) {
        parkings.require(userId, parkingId, true);
        return newZone(parkingId, name);
    }

    public ParkingZone renameZone(UUID userId, UUID zoneId, String name) {
        ParkingZone zone = zone(userId, zoneId, true);
        zones.findByParkingIdAndNameAndDeletedAtIsNull(zone.getParkingId(), name.trim())
                .filter(other -> !other.getId().equals(zoneId))
                .ifPresent(other -> {
                    throw taken(ZONE_NAME_TAKEN, "Une zone porte déjà ce nom.");
                });
        zone.rename(name.trim());
        return zone;
    }

    public void deleteZone(UUID userId, UUID zoneId) {
        ParkingZone zone = zone(userId, zoneId, true);
        if (spots.countByZoneIdAndDeletedAtIsNull(zoneId) > 0) {
            throw new ApiException(HttpStatus.CONFLICT, ZONE_NOT_EMPTY, "Cette zone contient encore des places.");
        }
        zone.delete(clock.instant());
    }

    private ParkingZone newZone(UUID parkingId, String name) {
        String clean = name.trim();
        if (zones.findByParkingIdAndNameAndDeletedAtIsNull(parkingId, clean).isPresent()) {
            throw taken(ZONE_NAME_TAKEN, "Une zone porte déjà ce nom.");
        }
        return zones.save(new ParkingZone(parkingId, clean));
    }

    /** L'établissement d'une zone du personnel (pour créer une place depuis la zone). */
    @Transactional(readOnly = true)
    public UUID zoneParking(UUID userId, UUID zoneId) {
        return zone(userId, zoneId, true).getParkingId();
    }

    private ParkingZone zone(UUID userId, UUID zoneId, boolean write) {
        ParkingZone zone = zones.findByIdAndDeletedAtIsNull(zoneId).orElseThrow(SpotService::notFound);
        requireStaff(userId, zone.getParkingId(), write);
        return zone;
    }

    // ----- places -----

    /** F-PRO-52 : l'état d'une place à un instant donné. */
    public enum State {
        LIBRE,
        RESERVEE,
        OCCUPEE,
        HORS_SERVICE
    }

    /** Une case du plan d'occupation. */
    public record Cell(ParkingSpot spot, String zoneName, State state) {}

    /** F-PRO-52 : le plan d'occupation (libre, réservée, occupée, hors service), rafraîchi par l'écran toutes les 30 s. */
    @Transactional(readOnly = true)
    public List<Cell> occupancy(UUID userId, UUID parkingId) {
        parkings.require(userId, parkingId, false);
        var names = new java.util.HashMap<UUID, String>();
        zones.findByParkingIdAndDeletedAtIsNullOrderByName(parkingId)
                .forEach(zone -> names.put(zone.getId(), zone.getName()));
        // Une place est occupée tant que son véhicule est entré, même au-delà de la fin réservée (dépassement).
        var now = clock.instant();
        var occupied = new java.util.HashSet<UUID>();
        var reserved = new java.util.HashSet<UUID>();
        bookings.overstaying(parkingId, now).forEach(booking -> occupied.add(booking.getSpotId()));
        bookings.activeNow(parkingId, now).forEach(booking -> {
            if (booking.getStatus() == sn.parkimarket.spot.domain.SpotBookingStatus.EN_COURS) {
                occupied.add(booking.getSpotId());
            } else {
                reserved.add(booking.getSpotId());
            }
        });
        return spots.findByParkingIdAndDeletedAtIsNullOrderByNumber(parkingId).stream()
                .map(spot -> new Cell(spot, names.get(spot.getZoneId()), stateOf(spot, occupied, reserved)))
                .toList();
    }

    private static State stateOf(ParkingSpot spot, java.util.Set<UUID> occupied, java.util.Set<UUID> reserved) {
        if (spot.isOutOfService()) {
            return State.HORS_SERVICE;
        }
        if (occupied.contains(spot.getId())) {
            return State.OCCUPEE;
        }
        return reserved.contains(spot.getId()) ? State.RESERVEE : State.LIBRE;
    }

    @Transactional(readOnly = true)
    public List<ParkingSpot> spots(UUID userId, UUID parkingId) {
        parkings.require(userId, parkingId, false);
        return spots.findByParkingIdAndDeletedAtIsNullOrderByNumber(parkingId);
    }

    /** La zone est facultative : sans elle, la place va dans la zone « Principale », créée au besoin. */
    public ParkingSpot createSpot(UUID userId, UUID parkingId, UUID zoneId, ParkingSpot.Details details) {
        parkings.require(userId, parkingId, true);
        UUID zone = zoneId != null
                ? ownZone(parkingId, zoneId).getId()
                : defaultZone(parkingId).getId();
        requireFreeNumber(parkingId, details.number(), null);
        return spots.save(new ParkingSpot(parkingId, zone, details));
    }

    public ParkingSpot updateSpot(UUID userId, UUID spotId, UUID zoneId, ParkingSpot.Details details) {
        ParkingSpot spot = spot(userId, spotId, true);
        requireFreeNumber(spot.getParkingId(), details.number(), spotId);
        UUID zone = zoneId != null ? ownZone(spot.getParkingId(), zoneId).getId() : spot.getZoneId();
        spot.update(zone, details);
        return spot;
    }

    /** Hors service : la place n'est plus proposée à la réservation ; les réservations déjà faites ne bougent pas. */
    public ParkingSpot changeStatus(UUID userId, UUID spotId, SpotStatus status) {
        ParkingSpot spot = spot(userId, spotId, true);
        spot.changeStatus(status);
        return spot;
    }

    public void deleteSpot(UUID userId, UUID spotId) {
        spot(userId, spotId, true).delete(clock.instant());
    }

    /** Une place du personnel, ou « introuvable ». */
    @Transactional(readOnly = true)
    public ParkingSpot spot(UUID userId, UUID spotId, boolean write) {
        ParkingSpot spot = spots.findByIdAndDeletedAtIsNull(spotId).orElseThrow(SpotService::notFound);
        requireStaff(userId, spot.getParkingId(), write);
        return spot;
    }

    /** {@link ParkingAccess#require} répond déjà « introuvable » pour l'établissement d'un autre. */
    private void requireStaff(UUID userId, UUID parkingId, boolean write) {
        parkings.require(userId, parkingId, write);
    }

    private ParkingZone ownZone(UUID parkingId, UUID zoneId) {
        return zones.findByIdAndDeletedAtIsNull(zoneId)
                .filter(zone -> zone.getParkingId().equals(parkingId))
                .orElseThrow(SpotService::notFound);
    }

    private ParkingZone defaultZone(UUID parkingId) {
        return zones.findByParkingIdAndNameAndDeletedAtIsNull(parkingId, ParkingZone.DEFAULT_NAME)
                .orElseGet(() -> newZone(parkingId, ParkingZone.DEFAULT_NAME));
    }

    private void requireFreeNumber(UUID parkingId, String number, UUID except) {
        spots.findByParkingIdAndNumberAndDeletedAtIsNull(parkingId, number.trim())
                .filter(other -> !other.getId().equals(except))
                .ifPresent(other -> {
                    throw taken(SPOT_NUMBER_TAKEN, "Une place porte déjà ce numéro.");
                });
    }

    private static ApiException taken(String code, String message) {
        return new ApiException(HttpStatus.CONFLICT, code, message);
    }

    private static ApiException notFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "Introuvable.");
    }
}
