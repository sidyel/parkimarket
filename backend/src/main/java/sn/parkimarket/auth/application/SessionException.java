package sn.parkimarket.auth.application;

import org.springframework.http.HttpStatus;
import sn.parkimarket.common.error.ApiException;

/** Renouvellement refusé. La transaction est tout de même validée pour que la révocation tienne. */
public class SessionException extends ApiException {

    public static final String SESSION_EXPIRED = "SESSION_EXPIRED";

    SessionException() {
        super(HttpStatus.UNAUTHORIZED, SESSION_EXPIRED, "Votre session a pris fin. Reconnectez-vous.");
    }
}
