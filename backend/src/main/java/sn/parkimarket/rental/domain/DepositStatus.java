package sn.parkimarket.rental.domain;

/** État de la caution, encaissée et rendue directement par l'établissement (8.2). */
public enum DepositStatus {
    NON_PERCUE,
    PERCUE,
    RENDUE,
    RETENUE_PARTIELLE
}
