package com.monindo.protocol.s7comm;

import java.io.Serial;
import java.util.Objects;

/**
 * A name does not lead to a variable that the client can use, or the program of the CPU is no longer the one that gave the
 * name its number. {@link #reason()} tells which one. It concerns this name only.
 */
public final class S7SymbolException extends S7Exception {

    @Serial
    private static final long serialVersionUID = 1L;

    /** Why the request failed. */
    public enum Reason {
        /** The text is not a name: for example, a quote has no end. */
        BAD_NAME,
        /** The program has no variable with this name. */
        NOT_FOUND,
        /** The name is that of a data block or of a structure. Name one of its variables. */
        NOT_A_VARIABLE,
        /** The library does not read the data type of the variable. */
        TYPE_NOT_SUPPORTED,
        /** The variable has another data type, length or dimension than the application expects. */
        TYPE_CHANGED,
        /** The program of the CPU changed after the client asked for the names. The CPU refused the request. */
        PROGRAM_CHANGED,
        /** The CPU gives no way to check that the program is still the same. Nothing was written. */
        PROGRAM_NOT_CHECKED
    }

    /** Why the request failed. */
    private final Reason reason;

    /**
     * Creates the failure.
     *
     * @param reason   why the request failed
     * @param message  a description for developers, without peer data
     * @param delivery if the request can have reached the CPU
     */
    public S7SymbolException(Reason reason, String message, Delivery delivery) {
        super(message, delivery, FailureClass.ADDRESS, hints(reason));
        this.reason = Objects.requireNonNull(reason, "reason");
    }

    private static InstallerHint[] hints(Reason reason) {
        return switch (reason) {
            case TYPE_CHANGED, PROGRAM_CHANGED -> new InstallerHint[] {InstallerHint.PROGRAM_CHANGED};
            default -> new InstallerHint[0];
        };
    }

    /**
     * Gives the same failure for a request that needed this one first.
     *
     * @param newDelivery if that request can have reached the CPU
     * @return the failure
     */
    public S7SymbolException withDelivery(Delivery newDelivery) {
        return new S7SymbolException(reason, getMessage(), newDelivery);
    }

    /**
     * Returns why the request failed.
     *
     * @return the reason
     */
    public Reason reason() {
        return reason;
    }
}
