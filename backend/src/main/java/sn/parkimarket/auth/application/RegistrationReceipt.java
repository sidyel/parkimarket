package sn.parkimarket.auth.application;

import java.time.Instant;
import java.util.UUID;
import sn.parkimarket.auth.domain.OtpChannel;

/**
 * Réponse à une demande d'inscription, identique qu'un compte existe déjà ou non.
 *
 * @param destination numéro ou adresse masqués
 */
public record RegistrationReceipt(UUID registrationId, OtpChannel channel, String destination, Instant expiresAt) {}
