package sn.parkimarket.payment.infrastructure;

import org.springframework.beans.factory.InitializingBean;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Component;

/**
 * Hors développement et test, l'API refuse de démarrer avec le faux agrégateur ou sans secret de webhook : un
 * webhook sans secret pourrait être forgé par n'importe qui (SEC-07).
 */
@Component
public class PaymentConfigurationCheck implements InitializingBean {

    private final Environment environment;
    private final String provider;
    private final String webhookSecret;

    public PaymentConfigurationCheck(
            Environment environment,
            @Value("${app.payment.provider:}") String provider,
            @Value("${app.payment.webhook-secret:}") String webhookSecret) {
        this.environment = environment;
        this.provider = provider;
        this.webhookSecret = webhookSecret;
    }

    @Override
    public void afterPropertiesSet() {
        if (environment.acceptsProfiles(Profiles.of("dev", "test"))) {
            return;
        }
        if ("mock".equalsIgnoreCase(provider)) {
            throw new IllegalStateException(
                    "app.payment.provider=mock est réservé aux profils dev et test : choisissez un vrai fournisseur (PAYMENT_PROVIDER)");
        }
        if (webhookSecret == null || webhookSecret.isBlank()) {
            throw new IllegalStateException(
                    "PAYMENT_WEBHOOK_SECRET est obligatoire hors des profils dev et test (SEC-07)");
        }
    }
}
