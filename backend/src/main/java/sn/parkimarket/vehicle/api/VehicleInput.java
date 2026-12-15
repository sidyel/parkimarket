package sn.parkimarket.vehicle.api;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import sn.parkimarket.vehicle.domain.Fuel;
import sn.parkimarket.vehicle.domain.Gearbox;
import sn.parkimarket.vehicle.domain.Vehicle;

/** Seuls le modèle et l'immatriculation (ou le VIN) sont obligatoires ; contrôlé par le domaine. */
@Schema(name = "VehicleInput")
public record VehicleInput(
        UUID modelId,
        @Size(max = 80) String brandName,
        @Size(max = 80) String modelName,
        UUID categoryId,
        @Size(max = 80) String trimLevel,
        @Min(1950) @Max(2100) Integer year,
        @Size(max = 20) String plateNumber,
        Boolean unregistered,
        @Size(max = 30) String vin,
        @Size(max = 40) String color,
        Fuel fuel,
        Gearbox gearbox,
        @Min(1) @Max(100) Integer seats,
        @Min(1) @Max(10) Integer doors,
        @Min(0) @Max(5_000_000) Integer mileage,
        Boolean airConditioning,
        List<UUID> equipmentIds) {

    Vehicle.Details toDetails() {
        return new Vehicle.Details(
                modelId,
                brandName,
                modelName,
                categoryId,
                trimLevel,
                year,
                plateNumber,
                Boolean.TRUE.equals(unregistered),
                vin,
                color,
                fuel,
                gearbox,
                seats,
                doors,
                mileage,
                airConditioning,
                equipmentIds == null ? Set.of() : Set.copyOf(equipmentIds));
    }
}
