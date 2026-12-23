package sn.parkimarket.payment.domain;

/** Pourquoi la plateforme rembourse sans qu'on le lui demande (le détail arrive avec F-ADM-36). */
public enum RefundReason {
    LATE_PAYMENT("Paiement reçu après l'expiration : dates plus disponibles", "payment.refunded"),
    NOT_ANSWERED("Sans réponse de l'établissement dans le délai", "payment.refunded_unanswered"),
    REFUSED("Réservation refusée par l'établissement", "payment.refunded_refused"),
    CANCELLED_BY_CLIENT("Annulation par le client", "payment.refunded_cancelled"),
    CANCELLED_BY_PARKING("Annulation par l'établissement", "payment.refunded_parking"),
    PURCHASE_NOT_CONCLUDED("Blocage d'achat terminé sans vente", "payment.refunded_purchase"),
    MANUAL("Remboursement décidé par l'administrateur", "payment.refunded_manual"),
    PURCHASE_DECISION("Décision de l'administrateur sur un achat contesté", "payment.refunded_manual"),
    NO_SHOW("Absence du client : part remboursable selon la politique", "payment.refunded_no_show"),
    NO_SHOW_CANCELLED("Absence annulée par l'administrateur", "payment.refunded_manual"),
    RENTAL_DISPUTE("Décision de l'administrateur sur un litige de location", "payment.refunded_manual");

    private final String label;
    private final String noticeKey;

    RefundReason(String label, String noticeKey) {
        this.label = label;
        this.noticeKey = noticeKey;
    }

    public String label() {
        return label;
    }

    public String noticeKey() {
        return noticeKey;
    }
}
