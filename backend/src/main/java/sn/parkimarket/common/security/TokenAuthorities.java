package sn.parkimarket.common.security;

import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;
import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

/**
 * Jeton vers l'identité connectée. Les autorités {@code ROLE_*} viennent des rôles lus en base, pas
 * de ceux inscrits dans le jeton. Un super-administrateur est administrateur.
 */
class TokenAuthorities implements Converter<Jwt, AbstractAuthenticationToken> {

    private final AccountStates accounts;

    TokenAuthorities(AccountStates accounts) {
        this.accounts = accounts;
    }

    @Override
    public AbstractAuthenticationToken convert(Jwt jwt) {
        AccountStates.AccountState account = accounts.find(UUID.fromString(jwt.getSubject()))
                .filter(AccountStates.AccountState::active)
                .orElseThrow(() -> new InvalidBearerTokenException("Compte fermé ou suspendu"));
        Set<String> roles = new LinkedHashSet<>(account.roles());
        if (roles.contains("SUPER_ADMIN")) {
            roles.add("ADMIN");
        }
        return new JwtAuthenticationToken(
                jwt,
                roles.stream()
                        .map(role -> new SimpleGrantedAuthority("ROLE_" + role))
                        .toList(),
                jwt.getSubject());
    }
}
