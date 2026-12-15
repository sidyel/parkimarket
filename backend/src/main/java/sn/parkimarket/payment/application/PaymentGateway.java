package sn.parkimarket.payment.application;

import sn.parkimarket.payment.domain.PaymentChannel;

/**
 * Agrégateur de paiement (8.6) : une implémentation par fournisseur, et {@code MockPaymentGateway} en
 * développement et en test. Le statut d'un paiement n'est jamais cru sur la seule foi d'un webhook : il est
 * redemandé à l'agrégateur ({@link #fetch}).
 */
public interface PaymentGateway {

    /** Identifiant dans l'URL du webhook et dans {@code payments.provider}, en minuscules. */
    String provider();

    Checkout initiate(Request request);

    /** Signature du corps reçu, avec le secret de ce fournisseur. */
    boolean verifySignature(byte[] body, String signature);

    /** Lit l'événement ; {@link IllegalArgumentException} si le corps est illisible. */
    Event parse(byte[] body);

    /** Ce que l'agrégateur sait de ce paiement, redemandé directement auprès de lui. */
    Verified fetch(String providerRef);

    RefundResult refund(String providerRef, long amount, String reference);

    record Request(String reference, long amount, PaymentChannel channel, String description) {}

    record Checkout(String providerRef, String checkoutUrl) {}

    record Event(String eventId, String reference) {}

    enum Status {
        PENDING,
        SUCCESS,
        FAILED
    }

    record Verified(String providerRef, String reference, long amount, Status status) {}

    record RefundResult(boolean succeeded, String providerRef) {}
}
