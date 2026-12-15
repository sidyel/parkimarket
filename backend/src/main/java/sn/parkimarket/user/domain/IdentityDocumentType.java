package sn.parkimarket.user.domain;

/** Pièces demandées pour une location sans chauffeur (F-CLI-05) : une pièce d'identité et le permis. */
public enum IdentityDocumentType {
    CNI,
    PASSEPORT,
    PERMIS;

    public boolean isLicense() {
        return this == PERMIS;
    }
}
