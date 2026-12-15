package sn.parkimarket.payment.domain;

/** Cycle de vie d'un paiement (9.6). */
public enum PaymentStatus {
    INITIE,
    SUCCES,
    ECHOUE,
    ANNULE,
    EN_ATTENTE_ESPECES,
    ENCAISSE,
    REMBOURSE,
    PARTIELLEMENT_REMBOURSE
}
