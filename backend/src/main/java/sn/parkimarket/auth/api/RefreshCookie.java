package sn.parkimarket.auth.api;

import java.time.Clock;
import java.time.Duration;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import sn.parkimarket.auth.application.Session;
import sn.parkimarket.user.api.MeViews;

/**
 * Cookie du jeton de renouvellement : illisible par JavaScript, envoyé seulement en HTTPS (ou sur
 * localhost), jamais depuis un autre site, et seulement aux routes d'authentification (11.1).
 */
@Component
@RequiredArgsConstructor
class RefreshCookie {

    static final String NAME = "pm_refresh";
    private static final String PATH = "/api/v1/auth";

    private final Clock clock;
    private final MeViews views;

    ResponseEntity<SessionResponse> respond(Session session) {
        Duration maxAge = Duration.between(clock.instant(), session.refreshExpiresAt());
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, cookie(session.refreshToken(), maxAge))
                .body(SessionResponse.of(session, views.of(session.user())));
    }

    String expired() {
        return cookie("", Duration.ZERO);
    }

    private static String cookie(String value, Duration maxAge) {
        return ResponseCookie.from(NAME, value)
                .httpOnly(true)
                .secure(true)
                .sameSite("Strict")
                .path(PATH)
                .maxAge(maxAge)
                .build()
                .toString();
    }
}
