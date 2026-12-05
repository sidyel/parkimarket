package sn.parkimarket.auth.application;

import org.springframework.http.HttpStatus;
import sn.parkimarket.common.error.ApiException;

/**
 * Refus d'un code. Classe distincte pour que la transaction soit tout de même validée : l'essai doit
 * rester compté (SEC-05).
 */
public class OtpException extends ApiException {

    public static final String OTP_INVALID = "OTP_INVALID";
    public static final String OTP_EXPIRED = "OTP_EXPIRED";
    public static final String OTP_TOO_MANY_ATTEMPTS = "OTP_TOO_MANY_ATTEMPTS";

    OtpException(String code, String detail) {
        super(HttpStatus.BAD_REQUEST, code, detail);
    }
}
