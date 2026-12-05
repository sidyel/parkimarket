package sn.parkimarket.user.application;

/** Données d'une inscription ; téléphone déjà au format E.164, mot de passe déjà haché. */
public record NewAccount(String firstName, String lastName, String phone, String email, String passwordHash) {}
