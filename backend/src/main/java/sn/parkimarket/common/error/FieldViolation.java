package sn.parkimarket.common.error;

/** Détail d'une erreur de validation sur un champ (SEC-09). */
public record FieldViolation(String field, String message) {}
