package sn.parkimarket.common.security;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

/** Rôles du jeton vers les autorités {@code ROLE_*}. Un super-administrateur est administrateur. */
class TokenAuthorities implements Converter<Jwt, AbstractAuthenticationToken> {

    @Override
    public AbstractAuthenticationToken convert(Jwt jwt) {
        Set<String> roles = new LinkedHashSet<>();
        List<String> claimed = jwt.getClaimAsStringList(TokenClaims.ROLES);
        if (claimed != null) {
            roles.addAll(claimed);
        }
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
