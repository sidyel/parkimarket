package sn.parkimarket.sale.domain;

/** Transition refusée par le domaine (9.6). */
public class SaleException extends RuntimeException {

    private final String code;

    public SaleException(String code, String message) {
        super(message);
        this.code = code;
    }

    public String code() {
        return code;
    }
}
