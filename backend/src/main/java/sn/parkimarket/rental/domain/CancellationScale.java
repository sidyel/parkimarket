package sn.parkimarket.rental.domain;

import java.time.Duration;
import java.time.Instant;

/**
 * Barème d'annulation de la section 9.3 pour une politique donnée : la fenêtre et les deux pourcentages viennent des
 * réglages, jamais du code. Le calcul est pur et se fait par rapport à l'heure de début.
 */
public record CancellationScale(int windowHours, int beforePercent, int afterPercent) {

    /** Annuler jusqu'à la limite incluse donne le pourcentage « avant », plus tard le pourcentage « après ». */
    public int refundPercent(Instant start, Instant now) {
        return now.isAfter(start.minus(Duration.ofHours(windowHours))) ? afterPercent : beforePercent;
    }
}
