package sn.parkimarket.notification.infrastructure;

import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import sn.parkimarket.notification.application.SmsSender;

/**
 * Faux fournisseur SMS des profils dev et test : le message, code compris, est écrit dans les logs.
 * Seule exception à SEC-10 ; sans {@code app.sms.provider=mock}, ce composant n'existe pas.
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "app.sms.provider", havingValue = "mock")
public class MockSmsSender implements SmsSender {

    @Override
    public void send(String phone, String message) {
        log.info("SMS simulé vers {} : {}", phone, message);
    }
}
