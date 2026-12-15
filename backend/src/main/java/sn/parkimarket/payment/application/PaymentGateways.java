package sn.parkimarket.payment.application;

import java.util.List;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Les agrégateurs disponibles ; celui des nouveaux paiements est {@code app.payment.provider}. */
@Component
public class PaymentGateways {

    private final List<PaymentGateway> gateways;
    private final String active;

    public PaymentGateways(List<PaymentGateway> gateways, @Value("${app.payment.provider:}") String active) {
        this.gateways = gateways;
        this.active = active;
    }

    public Optional<PaymentGateway> active() {
        return named(active);
    }

    public Optional<PaymentGateway> named(String provider) {
        return gateways.stream()
                .filter(gateway -> gateway.provider().equalsIgnoreCase(provider))
                .findFirst();
    }
}
