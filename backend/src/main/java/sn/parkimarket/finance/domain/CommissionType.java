package sn.parkimarket.finance.domain;

/** Types de transaction qui ont un taux (section 8.2). Abonnements et mises en avant : 100 % plateforme. */
public enum CommissionType {
    LOCATION,
    VENTE,
    PLACE,
    SERVICE_FEE,
    IMPORT
}
