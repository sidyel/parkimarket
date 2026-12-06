package sn.parkimarket.common.security;

import java.util.Optional;
import java.util.UUID;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

/** Compte porté par le jeton de la requête en cours. */
public final class CurrentUser {

    private CurrentUser() {}

    public static Optional<UUID> id() {
        return SecurityContextHolder.getContext().getAuthentication() instanceof JwtAuthenticationToken token
                ? Optional.of(UUID.fromString(token.getName()))
                : Optional.empty();
    }
}
