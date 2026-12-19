package com.school.app.business.oracle;

/** Oracle's price list could not be read. The message is a sentence the owner can read as it is. */
public class OraclePriceException extends RuntimeException {

    public OraclePriceException(String message) {
        super(message);
    }

    public OraclePriceException(String message, Throwable cause) {
        super(message, cause);
    }
}
