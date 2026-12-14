package sn.parkimarket.common.error;

/** Codes métier transverses des réponses d'erreur (cahier des charges 11). */
public final class ErrorCode {

    public static final String VALIDATION_ERROR = "VALIDATION_ERROR";
    public static final String BAD_REQUEST = "BAD_REQUEST";
    public static final String UNAUTHORIZED = "UNAUTHORIZED";
    public static final String FORBIDDEN = "FORBIDDEN";
    public static final String NOT_FOUND = "NOT_FOUND";
    public static final String INTERNAL_ERROR = "INTERNAL_ERROR";
    public static final String FEATURE_DISABLED = "FEATURE_DISABLED";
    public static final String FILE_TOO_LARGE = "FILE_TOO_LARGE";

    public static final String UNSUPPORTED_PHOTO = "UNSUPPORTED_PHOTO";

    public static final String CONCURRENT_MODIFICATION = "CONCURRENT_MODIFICATION";

    private ErrorCode() {}
}
