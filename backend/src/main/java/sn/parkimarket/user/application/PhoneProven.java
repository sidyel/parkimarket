package sn.parkimarket.user.application;

import java.util.UUID;

/** Un compte vient d'être créé avec un numéro prouvé par SMS. */
public record PhoneProven(UUID userId, String phone) {}
