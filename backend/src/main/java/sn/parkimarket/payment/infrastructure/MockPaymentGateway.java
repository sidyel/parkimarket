package sn.parkimarket.payment.infrastructure;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import sn.parkimarket.payment.application.PaymentGateway;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Faux agrégateur (8.6) pour le développement et les tests : il garde l'état des paiements en mémoire et sait
 * simuler un succès, un échec et, avec l'expiration de la réservation, un paiement tardif. Le secret du webhook
 * vient de {@code PAYMENT_WEBHOOK_SECRET} ; sans lui, un secret aléatoire est tiré à chaque démarrage.
 */
@Component
@ConditionalOnProperty(name = "app.payment.provider", havingValue = "mock")
public class MockPaymentGateway implements PaymentGateway {

    public static final String PROVIDER = "mock";

    /** Corps et signature d'un événement, tels que l'agrégateur les enverrait. */
    public record SignedEvent(String eventId, byte[] body, String signature) {}

    private record State(String reference, long amount, Status status, long refundedTotal) {}

    private final Map<String, State> payments = new ConcurrentHashMap<>();
    private final byte[] secret;
    private final JsonMapper json;

    public MockPaymentGateway(@Value("${app.payment.webhook-secret:}") String secret, JsonMapper json) {
        this.json = json;
        if (secret == null || secret.isBlank()) {
            byte[] random = new byte[32];
            new SecureRandom().nextBytes(random);
            this.secret = random;
        } else {
            this.secret = secret.getBytes(StandardCharsets.UTF_8);
        }
    }

    @Override
    public String provider() {
        return PROVIDER;
    }

    @Override
    public Checkout initiate(Request request) {
        String providerRef = "MOCK-" + UUID.randomUUID();
        payments.put(providerRef, new State(request.reference(), request.amount(), Status.PENDING, 0L));
        return new Checkout(providerRef, "/mock-paiement/" + request.reference());
    }

    @Override
    public boolean verifySignature(byte[] body, String signature) {
        return MessageDigest.isEqual(
                sign(body).getBytes(StandardCharsets.US_ASCII), signature.getBytes(StandardCharsets.US_ASCII));
    }

    @Override
    public Event parse(byte[] body) {
        try {
            JsonNode node = json.readTree(body);
            String eventId = node.path("eventId").asString("");
            String reference = node.path("reference").asString("");
            if (eventId.isBlank() || reference.isBlank()) {
                throw new IllegalArgumentException("Événement incomplet");
            }
            return new Event(eventId, reference);
        } catch (RuntimeException ex) {
            throw new IllegalArgumentException("Événement illisible", ex);
        }
    }

    @Override
    public Verified fetch(String providerRef) {
        State state = payments.get(providerRef);
        return state == null ? null : new Verified(providerRef, state.reference(), state.amount(), state.status());
    }

    @Override
    public RefundResult refund(String providerRef, long amount, String reference) {
        State state = payments.get(providerRef);
        if (state == null
                || state.status() != Status.SUCCESS
                || amount <= 0
                || state.refundedTotal() + amount > state.amount()) {
            return new RefundResult(false, null);
        }
        payments.put(
                providerRef,
                new State(state.reference(), state.amount(), state.status(), state.refundedTotal() + amount));
        return new RefundResult(true, "MOCK-RF-" + UUID.randomUUID());
    }

    /** Simulation : le client a payé, l'agrégateur le sait et envoie son webhook. */
    public SignedEvent succeed(String providerRef) {
        return set(providerRef, Status.SUCCESS);
    }

    /** Simulation : le paiement a échoué. */
    public SignedEvent fail(String providerRef) {
        return set(providerRef, Status.FAILED);
    }

    /** Un webhook qui affirme un statut sans que l'agrégateur le confirme : à refuser (SEC-07). */
    public SignedEvent claim(String providerRef, Status claimed) {
        State state = payments.get(providerRef);
        return event(state.reference(), providerRef, state.amount(), claimed);
    }

    public boolean refunded(String providerRef) {
        State state = payments.get(providerRef);
        return state != null && state.refundedTotal() > 0;
    }

    /** Signe un corps quelconque : pour fabriquer des événements d'essai valides. */
    public String sign(byte[] body) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret, "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(body));
        } catch (NoSuchAlgorithmException | java.security.InvalidKeyException ex) {
            throw new IllegalStateException(ex);
        }
    }

    private SignedEvent set(String providerRef, Status status) {
        State state = payments.get(providerRef);
        payments.put(providerRef, new State(state.reference(), state.amount(), status, state.refundedTotal()));
        return event(state.reference(), providerRef, state.amount(), status);
    }

    private SignedEvent event(String reference, String providerRef, long amount, Status status) {
        String eventId = "evt-" + UUID.randomUUID();
        byte[] body = json.writeValueAsString(Map.of(
                        "eventId", eventId,
                        "reference", reference,
                        "providerRef", providerRef,
                        "amount", amount,
                        "status", status.name()))
                .getBytes(StandardCharsets.UTF_8);
        return new SignedEvent(eventId, body, sign(body));
    }
}
