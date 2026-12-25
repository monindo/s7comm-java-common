package com.monindo.protocol.s7comm;

import java.io.Serial;

/**
 * A value cannot be written, or cannot be converted. {@link #reason()} tells why, so that an application can give the
 * message in the language of its user. Nothing was sent.
 */
public final class S7ValueException extends IllegalArgumentException {

    @Serial
    private static final long serialVersionUID = 1L;

    /** Why a value is refused. */
    public enum Reason {
        /** The data type does not take or give this kind of value: for example, a text for a number. */
        WRONG_KIND,
        /** The data type cannot hold the value exactly. The library does not round. */
        NOT_EXACT,
        /** The value is outside the range of the data type. */
        OUT_OF_RANGE,
        /** The value is NaN or an infinity. */
        NOT_FINITE,
        /** The text has more characters than the address allows. */
        TEXT_TOO_LONG,
        /** The text has a character that the character set of the text does not have. */
        TEXT_NOT_ENCODABLE,
        /** A client cannot write the address: {@link S7Address#notWritable()} tells why. */
        NOT_WRITABLE
    }

    /** Why the value is refused. */
    private final Reason reason;

    /**
     * Creates the refusal.
     *
     * @param reason  why the value is refused
     * @param message a description for developers
     */
    public S7ValueException(Reason reason, String message) {
        super(message);
        this.reason = reason;
    }

    /**
     * Returns why the value is refused.
     *
     * @return the reason
     */
    public Reason reason() {
        return reason;
    }
}
