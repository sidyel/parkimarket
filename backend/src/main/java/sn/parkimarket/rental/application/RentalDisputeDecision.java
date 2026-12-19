package sn.parkimarket.rental.application;

import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.admin.application.AlertDecision;
import sn.parkimarket.admin.domain.AdminAlert;
import sn.parkimarket.rental.domain.DisputeDecision;

/** F-ADM-40 : la décision de l'administrateur sur un litige de location, par le traitement de l'alerte (13.2). */
@Component
public class RentalDisputeDecision implements AlertDecision {

    private final RentalDisputeService disputes;

    RentalDisputeDecision(@Lazy RentalDisputeService disputes) {
        this.disputes = disputes;
    }

    @Override
    public String type() {
        return RentalDisputeService.TYPE;
    }

    @Override
    public Set<String> choices() {
        return Arrays.stream(DisputeDecision.values()).map(Enum::name).collect(Collectors.toSet());
    }

    @Override
    public void apply(AdminAlert alert, String choice) {
        throw new IllegalStateException("Le motif est obligatoire");
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void apply(AdminAlert alert, String choice, Long amount, String note) {
        disputes.decide(alert.getEntityId(), choice, amount, note);
    }
}
