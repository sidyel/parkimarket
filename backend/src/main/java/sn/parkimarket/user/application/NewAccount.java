package sn.parkimarket.user.application;

/** Compte à créer : téléphone au format E.164, adresse en minuscules, mot de passe déjà haché. */
public record NewAccount(
        String firstName,
        String lastName,
        String phone,
        String email,
        String passwordHash,
        boolean phoneVerified,
        boolean emailVerified) {}
