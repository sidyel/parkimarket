package sn.parkimarket.rental.application;

import java.util.Set;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.admin.application.AlertDecision;
import sn.parkimarket.admin.domain.AdminAlert;

/** 8.4 : la décision de l'administrateur sur une absence contestée, par le traitement de l'alerte (13.2). */
@Component
public class NoShowDecision implements AlertDecision {

    private final NoShowService noShows;

    NoShowDecision(@Lazy NoShowService noShows) {
        this.noShows = noShows;
    }

    @Override
    public String type() {
        return NoShowService.TYPE;
    }

    @Override
    public Set<String> choices() {
        return Set.of(NoShowService.CONFIRMED, NoShowService.CANCELLED);
    }

    @Override
    public void apply(AdminAlert alert, String choice) {
        throw new IllegalStateException("Le motif est obligatoire");
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void apply(AdminAlert alert, String choice, Long amount, String note) {
        noShows.decide(alert.getEntityId(), choice, note);
    }
}
