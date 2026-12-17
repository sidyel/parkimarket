package sn.parkimarket.common.error;

import lombok.Getter;
import org.springframework.http.HttpStatus;

/** Erreur métier, rendue au format RFC 7807 avec son code (cahier des charges 11). */
@Getter
public class ApiException extends RuntimeException {

    private final HttpStatus status;
    private final String code;

    /** Propriétés ajoutées au corps RFC 7807, quand l'écran a besoin de plus qu'une phrase. */
    private final java.util.Map<String, Object> properties = new java.util.LinkedHashMap<>();

    public ApiException with(String name, Object value) {
        properties.put(name, value);
        return this;
    }

    public ApiException(HttpStatus status, String code, String detail) {
        super(detail);
        this.status = status;
        this.code = code;
    }

    public ApiException(HttpStatus status, String code, String detail, Throwable cause) {
        super(detail, cause);
        this.status = status;
        this.code = code;
    }
}
