package com.monindo.protocol.s7comm;

import java.io.Serial;
import java.util.Objects;

/**
 * The access needs a password, or the client could not use the one that it has. {@link #reason()} tells which one.
 *
 * <p>After {@link Reason#WRONG}, the client does not send the password again: a CPU can lock the access.
 */
public final class S7PasswordException extends S7Exception {

    @Serial
    private static final long serialVersionUID = 1L;

    /** Why the request failed. */
    public enum Reason {
        /** The CPU refused the password. */
        WRONG,
        /** The CPU refused the access, and the client has no password. */
        MISSING,
        /** The CPU refused the access, although it accepted the password. */
        LEVEL_TOO_LOW,
        /** The firmware needs a function of TLS that came with Java 25. The password was not sent. */
        NEEDS_JAVA_25,
        /** The firmware has no user names. The password was not sent. */
        NO_USERS_IN_FIRMWARE,
        /** The library does not know how this firmware takes a password. The password was not sent. */
        FORM_UNKNOWN,
        /** The CPU does not tell its protection level. The password was not sent. */
        LEVEL_UNKNOWN,
        /** The session has no protection, so everybody could read the password. It was not sent. */
        NOT_PROTECTED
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
    public S7PasswordException(Reason reason, String message, Delivery delivery) {
        super(message, delivery, FailureClass.ACCESS, hints(reason));
        this.reason = Objects.requireNonNull(reason, "reason");
    }

    private static InstallerHint[] hints(Reason reason) {
        return switch (reason) {
            case WRONG -> new InstallerHint[] {InstallerHint.WRONG_PASSWORD};
            case MISSING -> new InstallerHint[] {InstallerHint.PASSWORD_MISSING, InstallerHint.PROTECTION_LEVEL};
            case LEVEL_TOO_LOW -> new InstallerHint[] {InstallerHint.PROTECTION_LEVEL};
            case NEEDS_JAVA_25 -> new InstallerHint[] {InstallerHint.JAVA_TOO_OLD};
            default -> new InstallerHint[0];
        };
    }

    /**
     * Gives the same failure for a request that needed this one first.
     *
     * @param newDelivery if that request can have reached the CPU
     * @return the failure
     */
    public S7PasswordException withDelivery(Delivery newDelivery) {
        return new S7PasswordException(reason, getMessage(), newDelivery);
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
