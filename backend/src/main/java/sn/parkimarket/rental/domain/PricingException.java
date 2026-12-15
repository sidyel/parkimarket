package sn.parkimarket.rental.domain;

/** Un devis impossible : la demande ne respecte pas l'annonce (RG-12). */
public class PricingException extends RuntimeException {

    /** Raison stable, traduite en erreur d'API par la couche application. */
    public enum Reason {
        INVALID_PERIOD,
        BELOW_MIN_DAYS,
        ABOVE_MAX_DAYS,
        CHAUFFEUR_UNAVAILABLE
    }

    private final transient Reason reason;

    public PricingException(Reason reason) {
        super(reason.name());
        this.reason = reason;
    }

    public Reason getReason() {
        return reason;
    }
}
