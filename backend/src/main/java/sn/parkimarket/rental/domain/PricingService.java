package sn.parkimarket.rental.domain;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import sn.parkimarket.common.money.Money;

/**
 * Prix d'une location (F-CLI-22, RG-12, RG-13). Pur : aucune base, aucune horloge, aucun taux écrit ici.
 * Tout ce qui dépend de l'annonce, de l'établissement ou des réglages arrive en paramètre.
 *
 * <p>Base de commission = location + chauffeur + options − remise. La caution et les frais de service
 * n'y entrent jamais (8.2).
 */
public final class PricingService {

    /** Définition d'une semaine et d'un mois pour le tarif au prorata (RG-13). */
    static final int WEEK_DAYS = 7;

    static final int MONTH_DAYS = 30;

    private static final long DAY_NANOS = Duration.ofDays(1).toNanos();

    private PricingService() {}

    /** Prix de l'annonce (rental_terms). Les prix hebdomadaire, mensuel, chauffeur et la caution sont facultatifs. */
    public record Tariff(
            long pricePerDay,
            Long pricePerWeek,
            Long pricePerMonth,
            Long chauffeurPricePerDay,
            Long deposit,
            int minDays,
            int maxDays) {}

    /** Option payante choisie par le client (F-CLI-21) : au jour ou au forfait. */
    public record OptionPrice(String name, long price, boolean perDay) {}

    /** Tarif appliqué à la durée (RG-13). */
    public enum Band {
        DAY,
        WEEK,
        MONTH
    }

    public record Line(String name, long amount) {}

    /**
     * @param rentalAmount durée × prix par jour, avant remise
     * @param discountAmount remise de durée (tarif hebdomadaire ou mensuel), jamais négative
     * @param commissionBase base de calcul de la commission
     * @param totalAmount montant exact à payer : base + frais de service, sans la caution
     * @param deposit caution, affichée sous le total et jamais dedans
     */
    public record Quote(
            int days,
            long pricePerDay,
            Band band,
            long rentalAmount,
            long discountAmount,
            long chauffeurAmount,
            List<Line> options,
            long optionsAmount,
            long commissionBase,
            long serviceFee,
            long totalAmount,
            long deposit) {}

    /**
     * @param serviceFeeBp frais de service du client, en points de base de la base de commission
     */
    public static Quote quote(
            Tariff tariff,
            Instant start,
            Instant end,
            boolean withChauffeur,
            List<OptionPrice> chosen,
            int serviceFeeBp) {
        if (!end.isAfter(start)) {
            throw new PricingException(PricingException.Reason.INVALID_PERIOD);
        }
        long days = billedDays(start, end);
        if (days < tariff.minDays()) {
            throw new PricingException(PricingException.Reason.BELOW_MIN_DAYS);
        }
        if (days > tariff.maxDays()) {
            throw new PricingException(PricingException.Reason.ABOVE_MAX_DAYS);
        }

        long rental = Math.multiplyExact(days, tariff.pricePerDay());
        Band band = Band.DAY;
        long tariffAmount = rental;
        if (days >= MONTH_DAYS && tariff.pricePerMonth() != null) {
            band = Band.MONTH;
            tariffAmount = prorata(tariff.pricePerMonth(), days, MONTH_DAYS);
        } else if (days >= WEEK_DAYS && tariff.pricePerWeek() != null) {
            band = Band.WEEK;
            tariffAmount = prorata(tariff.pricePerWeek(), days, WEEK_DAYS);
        }
        if (tariffAmount >= rental) {
            // Un forfait plus cher que le prix par jour ne s'applique pas : le client paie le moins cher.
            band = Band.DAY;
            tariffAmount = rental;
        }
        long discount = rental - tariffAmount;

        long chauffeur = 0;
        if (withChauffeur) {
            if (tariff.chauffeurPricePerDay() == null) {
                throw new PricingException(PricingException.Reason.CHAUFFEUR_UNAVAILABLE);
            }
            chauffeur = Math.multiplyExact(days, tariff.chauffeurPricePerDay());
        }

        List<Line> lines = new ArrayList<>();
        long optionsTotal = 0;
        for (OptionPrice option : chosen) {
            long amount = option.perDay() ? Math.multiplyExact(days, option.price()) : option.price();
            lines.add(new Line(option.name(), amount));
            optionsTotal += amount;
        }

        long commissionBase = rental + chauffeur + optionsTotal - discount;
        long serviceFee = Money.share(commissionBase, serviceFeeBp);
        long deposit = tariff.deposit() == null ? 0 : tariff.deposit();
        return new Quote(
                (int) days,
                tariff.pricePerDay(),
                band,
                rental,
                discount,
                chauffeur,
                List.copyOf(lines),
                optionsTotal,
                commissionBase,
                serviceFee,
                commissionBase + serviceFee,
                deposit);
    }

    /** RG-12 : nombre de tranches de 24 h entamées, au moins une. */
    static long billedDays(Instant start, Instant end) {
        return Math.ceilDiv(Duration.between(start, end).toNanos(), DAY_NANOS);
    }

    /** Prix du forfait au prorata des jours, arrondi à l'unité inférieure. */
    private static long prorata(long price, long days, int unitDays) {
        return Math.multiplyExact(price, days) / unitDays;
    }

    // ----- frais du retour (RG-15, RG-16, RG-17) -----

    /**
     * Conditions de retour figées sur la réservation.
     *
     * @param kmIncludedPerDay forfait kilométrique par jour ; vide : pas de frais de kilométrage
     * @param extraKmPrice prix du km au-delà du forfait ; vide : pas de frais de kilométrage
     * @param fuelEighthPrice prix du huitième de réservoir manquant ; vide : pas de frais de carburant
     * @param lateToleranceMinutes retard toléré (59 par défaut)
     * @param lateHourFraction une heure de retard entamée coûte 1/N du prix par jour (8 par défaut)
     */
    public record ReturnTerms(
            long dailyPrice,
            int days,
            Integer kmIncludedPerDay,
            Long extraKmPrice,
            Long fuelEighthPrice,
            int lateToleranceMinutes,
            int lateHourFraction) {}

    /** Ce qui est constaté au retour. */
    public record ReturnReading(
            Instant expectedEnd,
            Instant returnedAt,
            int startMileage,
            int endMileage,
            int startFuel,
            int endFuel,
            long damagesAmount) {}

    /**
     * @param late RG-15 ; @param km RG-16 ; @param fuel carburant manquant ; @param damages montant saisi
     */
    public record ReturnFees(long late, long km, long fuel, long damages, int lateMinutes, int extraKm, int fuelGap) {

        /** RG-17 : les frais de retard, de kilométrage et de carburant entrent dans la base de commission. */
        public long commissionable() {
            return late + km + fuel;
        }

        /** Tous les frais, dégâts compris. */
        public long total() {
            return commissionable() + damages;
        }

        /** Retenue sur la caution : jamais plus que la caution reçue. */
        public long withheldFrom(long deposit) {
            return Math.min(total(), Math.max(0, deposit));
        }
    }

    /**
     * Frais du retour. Retard (RG-15) : après la tolérance, chaque heure entamée vaut 1/N du prix par jour, plafonné à
     * un prix par jour par tranche de 24 h de retard. Kilométrage (RG-16) : au-delà de jours × forfait. Carburant :
     * écart de niveau × prix du huitième. Dégâts : montant saisi.
     */
    public static ReturnFees returnFees(ReturnTerms terms, ReturnReading reading) {
        if (terms.dailyPrice() < 0
                || terms.days() < 1
                || terms.lateToleranceMinutes() < 0
                || terms.lateHourFraction() < 1) {
            throw new IllegalArgumentException("Conditions de retour invalides");
        }
        if (reading.endMileage() < reading.startMileage() || reading.damagesAmount() < 0) {
            throw new IllegalArgumentException("Relevé de retour invalide");
        }
        if (outOfTank(reading.startFuel()) || outOfTank(reading.endFuel())) {
            throw new IllegalArgumentException("Niveau de carburant invalide");
        }
        // RG-15
        Duration lateBy = Duration.between(reading.expectedEnd(), reading.returnedAt());
        long late = 0;
        int lateMinutes = 0;
        if (lateBy.compareTo(Duration.ofMinutes(terms.lateToleranceMinutes())) > 0) {
            lateMinutes = (int) lateBy.toMinutes();
            long startedHours = (lateBy.toSeconds() + 3599) / 3600;
            long hourFee = terms.dailyPrice() / terms.lateHourFraction();
            long perFullBlock = Math.min(24 * hourFee, terms.dailyPrice());
            late = (startedHours / 24) * perFullBlock + Math.min((startedHours % 24) * hourFee, terms.dailyPrice());
        }
        // RG-16
        int extraKm = 0;
        long km = 0;
        if (terms.kmIncludedPerDay() != null && terms.extraKmPrice() != null) {
            long allowed = (long) terms.kmIncludedPerDay() * terms.days();
            long driven = (long) reading.endMileage() - reading.startMileage();
            extraKm = (int) Math.min(Integer.MAX_VALUE, Math.max(0, driven - allowed));
            km = Math.multiplyExact((long) extraKm, terms.extraKmPrice());
        }
        // Carburant : sans prix par huitième réglé par l'établissement, aucun frais.
        int gap = Math.max(0, reading.startFuel() - reading.endFuel());
        long fuel = terms.fuelEighthPrice() == null ? 0 : Math.multiplyExact((long) gap, terms.fuelEighthPrice());
        return new ReturnFees(late, km, fuel, reading.damagesAmount(), lateMinutes, extraKm, gap);
    }

    private static boolean outOfTank(int level) {
        return level < 0 || level > Inspection.MAX_FUEL;
    }
}
