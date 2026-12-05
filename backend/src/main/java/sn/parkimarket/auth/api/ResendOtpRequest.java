package sn.parkimarket.auth.api;

import jakarta.validation.constraints.NotNull;
import java.util.UUID;

public record ResendOtpRequest(@NotNull UUID registrationId) {}
