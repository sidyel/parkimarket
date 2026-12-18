package sn.parkimarket.vehicle.domain;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import sn.parkimarket.common.persistence.BaseEntity;

/** Véhicule d'un établissement (F-PRO-10, F-PRO-14). */
@Entity
@Table(name = "vehicles")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Vehicle extends BaseEntity {

    @Column(nullable = false, updatable = false)
    private UUID parkingId;

    private UUID modelId;
    private String brandName;
    private String modelName;
    private UUID categoryId;
    private String trimLevel;
    private Short year;
    private String plateNumber;

    @Column(nullable = false)
    private boolean unregistered;

    private String vin;
    private String color;

    @Enumerated(EnumType.STRING)
    private Fuel fuel;

    @Enumerated(EnumType.STRING)
    private Gearbox gearbox;

    private Short seats;
    private Short doors;
    private Integer mileage;
    private Boolean airConditioning;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private VehicleStatus status = VehicleStatus.DISPONIBLE;

    private Instant deletedAt;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "vehicle_equipment", joinColumns = @JoinColumn(name = "vehicle_id"))
    @Column(name = "equipment_id", nullable = false)
    private Set<UUID> equipmentIds = new HashSet<>();

    /** Tout est facultatif sauf le modèle et l'immatriculation (ou le VIN). */
    public record Details(
            UUID modelId,
            String brandName,
            String modelName,
            UUID categoryId,
            String trimLevel,
            Integer year,
            String plateNumber,
            boolean unregistered,
            String vin,
            String color,
            Fuel fuel,
            Gearbox gearbox,
            Integer seats,
            Integer doors,
            Integer mileage,
            Boolean airConditioning,
            Set<UUID> equipmentIds) {}

    public Vehicle(UUID parkingId, Details details) {
        this.parkingId = parkingId;
        describe(details);
    }

    /**
     * RG-03 : la plaque identifie le véhicule ; « pas encore immatriculé » (neuf, importé), c'est le VIN qui
     * devient obligatoire.
     */
    public void describe(Details details) {
        String plate = details.unregistered() ? null : normalize(details.plateNumber());
        String chassis = normalize(details.vin());
        if (details.unregistered() && chassis == null) {
            throw new IllegalArgumentException("vin");
        }
        if (!details.unregistered() && plate == null) {
            throw new IllegalArgumentException("plateNumber");
        }
        boolean listed = details.modelId() != null;
        if (!listed && (blank(details.brandName()) || blank(details.modelName()))) {
            throw new IllegalArgumentException("modelName");
        }
        this.modelId = details.modelId();
        this.brandName = listed ? null : details.brandName().strip();
        this.modelName = listed ? null : details.modelName().strip();
        this.categoryId = details.categoryId();
        this.trimLevel = blank(details.trimLevel()) ? null : details.trimLevel().strip();
        this.year = small(details.year());
        this.plateNumber = plate;
        this.unregistered = details.unregistered();
        this.vin = chassis;
        this.color = blank(details.color()) ? null : details.color().strip();
        this.fuel = details.fuel();
        this.gearbox = details.gearbox();
        this.seats = small(details.seats());
        this.doors = small(details.doors());
        this.mileage = details.mileage();
        this.airConditioning = details.airConditioning();
        this.equipmentIds.clear();
        this.equipmentIds.addAll(details.equipmentIds());
    }

    /** « À traiter » : la saisie libre est remplacée par un modèle du référentiel. */
    public void attachModel(UUID id, UUID category, Short usualSeats) {
        if (modelId != null) {
            throw new IllegalStateException("Modèle déjà rattaché");
        }
        this.modelId = id;
        this.brandName = null;
        this.modelName = null;
        if (categoryId == null) {
            this.categoryId = category;
        }
        if (seats == null) {
            this.seats = usualSeats;
        }
    }

    /** F-PRO-14 : seuls disponible, inactif et vendu se règlent à la main. */
    public void changeStatus(VehicleStatus next) {
        // « Vendu » vient d'une conclusion de vente ou d'une vente hors plateforme, jamais d'un réglage à la main.
        if (next == VehicleStatus.VENDU && status != VehicleStatus.VENDU || !next.isManual() || !status.isManual()) {
            throw new IllegalStateException("Transition refusée : " + status + " vers " + next);
        }
        this.status = next;
    }

    /** RG-32 : vente conclue, ou déclarée hors plateforme (F-PRO-43). */
    public void sell() {
        this.status = VehicleStatus.VENDU;
    }

    public void delete(Instant when) {
        this.deletedAt = when;
    }

    /** Majuscules, sans espaces ni ponctuation : « dk-1234 a » et « DK1234A » sont la même plaque. */
    public static String normalize(String value) {
        if (value == null) {
            return null;
        }
        String normalized = value.toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]", "");
        return normalized.isEmpty() ? null : normalized;
    }

    private static boolean blank(String value) {
        return value == null || value.isBlank();
    }

    private static Short small(Integer value) {
        return value == null ? null : value.shortValue();
    }
}
