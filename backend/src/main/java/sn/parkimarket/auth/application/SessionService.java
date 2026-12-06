package sn.parkimarket.auth.application;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.admin.application.SettingService;
import sn.parkimarket.auth.domain.RefreshToken;
import sn.parkimarket.auth.infrastructure.RefreshTokenRepository;
import sn.parkimarket.common.security.TokenClaims;
import sn.parkimarket.user.application.UserService;
import sn.parkimarket.user.domain.User;

/**
 * Jetons de connexion (SEC-02) : jeton d'accès JWT signé RS256, jeton de renouvellement opaque,
 * stocké haché et remplacé à chaque usage.
 */
@Service
@RequiredArgsConstructor
@Transactional
public class SessionService {

    static final String ACCESS_MINUTES = "security.jwt.access_minutes";
    static final String REFRESH_DAYS = "security.jwt.refresh_days";
    private static final int TOKEN_BYTES = 32;

    private final RefreshTokenRepository tokens;
    private final UserService users;
    private final SettingService settings;
    private final JwtEncoder jwtEncoder;
    private final Clock clock;
    private final SecureRandom random = new SecureRandom();

    public Session open(User user) {
        return issue(user, UUID.randomUUID());
    }

    /**
     * Échange un jeton de renouvellement contre une nouvelle paire. Présenter un jeton déjà utilisé
     * signale une copie : toute la connexion est alors révoquée.
     */
    @Transactional(noRollbackFor = SessionException.class)
    public Session renew(String refreshToken) {
        Instant now = clock.instant();
        RefreshToken current = tokens.findByTokenHash(hash(refreshToken)).orElseThrow(SessionException::new);
        User user = users.findById(current.getUserId()).filter(User::canSignIn).orElse(null);
        if (current.isRevoked() || current.isExpired(now) || user == null) {
            revokeFamily(current.getFamilyId(), now);
            throw new SessionException();
        }
        current.revoke(now);
        return issue(user, current.getFamilyId());
    }

    /** Déconnexion : le jeton et ses successeurs ne valent plus rien. */
    public void close(String refreshToken) {
        tokens.findByTokenHash(hash(refreshToken))
                .ifPresent(token -> revokeFamily(token.getFamilyId(), clock.instant()));
    }

    /** SEC-02 : au changement de mot de passe, toutes les connexions du compte tombent. */
    public void closeAll(UUID userId) {
        Instant now = clock.instant();
        tokens.findByUserIdAndRevokedAtIsNull(userId).forEach(token -> token.revoke(now));
    }

    private void revokeFamily(UUID familyId, Instant now) {
        tokens.findByFamilyIdAndRevokedAtIsNull(familyId).forEach(token -> token.revoke(now));
    }

    private Session issue(User user, UUID familyId) {
        Instant now = clock.instant();
        Instant accessExpiresAt = now.plus(Duration.ofMinutes(settings.getInt(ACCESS_MINUTES)));
        Instant refreshExpiresAt = now.plus(Duration.ofDays(settings.getInt(REFRESH_DAYS)));

        byte[] secret = new byte[TOKEN_BYTES];
        random.nextBytes(secret);
        String refreshToken = Base64.getUrlEncoder().withoutPadding().encodeToString(secret);
        tokens.save(new RefreshToken(user.getId(), familyId, hash(refreshToken), refreshExpiresAt));

        JwtClaimsSet.Builder claims = JwtClaimsSet.builder()
                .issuer(TokenClaims.ISSUER)
                .subject(user.getId().toString())
                .id(UUID.randomUUID().toString())
                .issuedAt(now)
                .expiresAt(accessExpiresAt)
                .claim(
                        TokenClaims.ROLES,
                        user.getRoles().stream().map(Enum::name).toList());
        if (user.isMustChangePassword()) {
            claims.claim(TokenClaims.PASSWORD_CHANGE, true);
        }
        String accessToken = jwtEncoder
                .encode(JwtEncoderParameters.from(
                        JwsHeader.with(SignatureAlgorithm.RS256).build(), claims.build()))
                .getTokenValue();
        return new Session(user, accessToken, accessExpiresAt, refreshToken, refreshExpiresAt);
    }

    /** Le jeton est un secret aléatoire de 256 bits : une empreinte simple suffit à le protéger. */
    static String hash(String token) {
        try {
            return HexFormat.of()
                    .formatHex(MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
    }
}
