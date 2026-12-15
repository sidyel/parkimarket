package sn.parkimarket.rental.domain;

/** Mode de paiement choisi pour une réservation (8.1) : en ligne, direct à l'établissement, ou acompte + solde. */
public enum PaymentMode {
    EN_LIGNE,
    ESPECES,
    MIXTE
}
