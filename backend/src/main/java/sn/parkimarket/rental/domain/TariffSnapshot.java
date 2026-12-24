package sn.parkimarket.rental.domain;

import java.time.LocalDate;
import java.util.List;
import sn.parkimarket.listing.domain.RentalTerms;
import sn.parkimarket.rental.domain.PricingService.Season;
import tools.jackson.databind.json.JsonMapper;

/**
 * Tarif de l'annonce tel que le client l'a vu en réservant (F-PRO-23). Il est figé sur la réservation : une
 * prolongation (F-CLI-27) se calcule avec ces prix, pas avec ceux d'aujourd'hui.
 */
public record TariffSnapshot(
        long pricePerDay,
        Long pricePerWeek,
        Long pricePerMonth,
        Long chauffeurPricePerDay,
        List<SeasonSnapshot> seasons,
        List<OptionSnapshot> options) {

    private static final JsonMapper MAPPER = JsonMapper.builder().build();

    public record SeasonSnapshot(LocalDate startsOn, LocalDate endsOn, long pricePerDay) {}

    /** Option retenue par le client, avec son mode de calcul (par jour ou forfait). */
    public record OptionSnapshot(String name, long price, boolean perDay) {}

    public static TariffSnapshot of(RentalTerms terms, List<Season> seasons, List<OptionSnapshot> options) {
        return new TariffSnapshot(
                terms.getPricePerDay(),
                terms.getPricePerWeek(),
                terms.getPricePerMonth(),
                terms.getChauffeurPricePerDay(),
                seasons.stream()
                        .map(season -> new SeasonSnapshot(season.startsOn(), season.endsOn(), season.pricePerDay()))
                        .toList(),
                options);
    }

    public static TariffSnapshot fromJson(String json) {
        return MAPPER.readValue(json, TariffSnapshot.class);
    }

    public String toJson() {
        return MAPPER.writeValueAsString(this);
    }

    /** Le tarif pour le calcul des prix (durée minimale et maximale : elles ne servent pas à une prolongation). */
    public PricingService.Tariff toTariff(Long deposit, int minDays, int maxDays) {
        return new PricingService.Tariff(
                pricePerDay,
                pricePerWeek,
                pricePerMonth,
                chauffeurPricePerDay,
                deposit,
                minDays,
                maxDays,
                seasons == null
                        ? List.of()
                        : seasons.stream()
                                .map(season -> new Season(season.startsOn(), season.endsOn(), season.pricePerDay()))
                                .toList());
    }

    /** Les options retenues, prêtes pour le calcul ; vide pour une réservation sans options ou antérieure à V70. */
    public List<PricingService.OptionPrice> optionPrices() {
        return options == null
                ? List.of()
                : options.stream()
                        .map(option -> new PricingService.OptionPrice(option.name(), option.price(), option.perDay()))
                        .toList();
    }
}
