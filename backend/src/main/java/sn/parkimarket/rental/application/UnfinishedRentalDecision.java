package sn.parkimarket.rental.application;

import java.util.Set;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.admin.application.AlertDecision;
import sn.parkimarket.admin.domain.AdminAlert;

/** 9.6 : la décision de l'administrateur sur une location restée confirmée après sa fin, par le traitement de l'alerte. */
@Component
public class UnfinishedRentalDecision implements AlertDecision {

    private final UnfinishedRentalService unfinished;

    UnfinishedRentalDecision(@Lazy UnfinishedRentalService unfinished) {
        this.unfinished = unfinished;
    }

    @Override
    public String type() {
        return UnfinishedRentalService.TYPE;
    }

    @Override
    public Set<String> choices() {
        return Set.of(UnfinishedRentalService.HELD, UnfinishedRentalService.NOT_HELD);
    }

    @Override
    public void apply(AdminAlert alert, String choice) {
        throw new IllegalStateException("Le motif est obligatoire");
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void apply(AdminAlert alert, String choice, Long amount, String note) {
        unfinished.decide(alert.getEntityId(), choice, note);
    }
}
