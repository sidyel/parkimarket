package sn.parkimarket.listing.api;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;
import sn.parkimarket.listing.application.ListingService;
import sn.parkimarket.listing.domain.ListingOption;
import sn.parkimarket.listing.domain.ListingSeason;
import sn.parkimarket.listing.domain.PricingUnit;
import sn.parkimarket.listing.domain.VehicleCondition;

/** Seul le prix (par jour, ou de vente) est obligatoire ; montants en FCFA entiers. */
@Schema(name = "ListingInput")
public record ListingInput(
        @Size(max = 150) String title,
        @Size(max = 4000) String description,
        @Valid Rental rental,
        @Valid Sale sale) {

    private static final long MAX_AMOUNT = 1_000_000_000_000L;

    @Schema(name = "RentalInput")
    public record Rental(
            @NotNull @Min(1) @Max(MAX_AMOUNT) Long pricePerDay,
            @Min(1) @Max(MAX_AMOUNT) Long pricePerWeek,
            @Min(1) @Max(MAX_AMOUNT) Long pricePerMonth,
            @Min(0) @Max(MAX_AMOUNT) Long chauffeurPricePerDay,
            @Min(0) @Max(MAX_AMOUNT) Long deposit,
            @Min(1) @Max(3650) Integer minDays,
            @Min(1) @Max(3650) Integer maxDays,
            List<@Valid Option> options,
            List<@Valid Season> seasons) {}

    @Schema(name = "ListingSeasonInput")
    public record Season(
            @Size(max = 60) String name,
            @NotNull LocalDate startsOn,
            @NotNull LocalDate endsOn,
            @NotNull @Min(1) @Max(MAX_AMOUNT) Long pricePerDay) {}

    @Schema(name = "ListingOptionInput")
    public record Option(
            @NotBlank @Size(max = 80) String name,
            @NotNull @Min(0) @Max(MAX_AMOUNT) Long price,
            @NotNull PricingUnit pricingUnit) {}

    @Schema(name = "SaleInput")
    public record Sale(
            @NotNull @Min(1) @Max(MAX_AMOUNT) Long price,
            Boolean negotiable,
            VehicleCondition condition,
            @Min(0) @Max(120) Integer warrantyMonths,
            @Size(max = 2000) String maintenanceHistory,
            @Min(0) @Max(MAX_AMOUNT) Long depositAmount) {}

    ListingService.Content toContent() {
        return new ListingService.Content(
                title,
                description,
                rental == null
                        ? null
                        : new ListingService.Rental(
                                rental.pricePerDay(),
                                rental.pricePerWeek(),
                                rental.pricePerMonth(),
                                rental.chauffeurPricePerDay(),
                                rental.deposit(),
                                rental.minDays(),
                                rental.maxDays(),
                                rental.options() == null
                                        ? List.of()
                                        : rental.options().stream()
                                                .map(option -> new ListingOption(
                                                        option.name().strip(), option.price(), option.pricingUnit()))
                                                .toList(),
                                rental.seasons() == null
                                        ? null
                                        : rental.seasons().stream()
                                                .map(season -> new ListingSeason(
                                                        season.name(),
                                                        season.startsOn(),
                                                        season.endsOn(),
                                                        season.pricePerDay()))
                                                .toList()),
                sale == null
                        ? null
                        : new ListingService.Sale(
                                sale.price(),
                                Boolean.TRUE.equals(sale.negotiable()),
                                sale.condition(),
                                sale.warrantyMonths(),
                                sale.maintenanceHistory(),
                                sale.depositAmount()));
    }
}
