package sn.parkimarket.tracking.infrastructure;

import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.stereotype.Component;
import sn.parkimarket.tracking.application.MetaConversionsGateway;

/** Faux envoi : actif tant qu'aucun jeton n'est configuré (développement, test). Ne journalise aucune donnée client. */
@Slf4j
@Component
@ConditionalOnExpression("'${app.tracking.meta-capi-token:}'.isEmpty()")
class LoggingMetaConversionsGateway implements MetaConversionsGateway {

    @Override
    public void send(Event event) {
        log.info("API Conversions simulée : {} ({})", event.eventId(), event.name());
    }

    @Override
    public void send(Purchase purchase) {
        log.info("API Conversions simulée : {} ({} FCFA)", purchase.eventId(), purchase.value());
    }
}
