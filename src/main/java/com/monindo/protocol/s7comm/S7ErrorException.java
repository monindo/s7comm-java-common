package com.monindo.protocol.s7comm;

import com.monindo.protocol.s7comm.registry.CodeNames;
import java.io.Serial;

/**
 * The CPU refused a request as a whole. {@link #error()} gives its error word.
 *
 * <p>The error 0x8104 often means that an S7-1200 or S7-1500 does not permit the access. In the protection settings of
 * the CPU, permit the access with PUT/GET communication from a remote partner.
 */
public final class S7ErrorException extends S7Exception {

    @Serial
    private static final long serialVersionUID = 1L;

    private static final int NOT_ENABLED = 0x8104;

    /** The error word. */
    private final int error;

    /**
     * Creates the failure.
     *
     * @param what  what the CPU refused, without peer data
     * @param error the error word of the CPU
     */
    public S7ErrorException(String what, int error) {
        super(message(what, error), Delivery.ANSWERED, about(error), hints(error));
        this.error = error;
    }

    private S7ErrorException(String message, int error, Delivery delivery, FailureClass about, InstallerHint... hints) {
        super(message, delivery, about, hints);
        this.error = error;
    }

    /**
     * Creates the failure of a read or a write of variables. There, the error 0x8104 means that the CPU does not permit
     * PUT/GET communication.
     *
     * @param what  what the CPU refused, without peer data
     * @param error the error word of the CPU
     * @return the failure
     */
    public static S7ErrorException ofVariables(String what, int error) {
        return error == NOT_ENABLED ? new S7ErrorException(message(what, error), error, Delivery.ANSWERED,
                FailureClass.ACCESS, InstallerHint.PUT_GET_OFF) : new S7ErrorException(what, error);
    }

    /**
     * Gives the same failure for a request that another one stopped, or that needed this one first.
     *
     * @param newDelivery if that request can have reached the CPU
     * @return the failure
     */
    public S7ErrorException withDelivery(Delivery newDelivery) {
        return new S7ErrorException(getMessage(), error, newDelivery, failureClass(),
                hints().toArray(InstallerHint[]::new));
    }

    private static String message(String what, int error) {
        return String.format("the CPU refused %s: 0x%04X (%s)%s", what, error, CodeNames.error(error),
                error == NOT_ENABLED ? "; on an S7-1200 or S7-1500, permit PUT/GET communication in the CPU settings" : "");
    }

    private static FailureClass about(int error) {
        return switch (error) {
            case 0x8703, 0xD0A1, 0xD241, 0xD602 -> FailureClass.ACCESS;
            case 0x8701, 0xD201, 0xD209, 0xD210, 0xD801 -> FailureClass.ADDRESS;
            default -> FailureClass.SERVICE;
        };
    }

    private static InstallerHint[] hints(int error) {
        return switch (error) {
            case 0xD0A1, 0xD241 -> new InstallerHint[] {InstallerHint.PROTECTION_LEVEL};
            case 0xD602 -> new InstallerHint[] {InstallerHint.WRONG_PASSWORD};
            case 0xD209 -> new InstallerHint[] {InstallerHint.BLOCK_MISSING};
            default -> new InstallerHint[0];
        };
    }

    /**
     * Returns the error word: the error class in the high octet, the error code in the low octet.
     *
     * @return the error, 1 to 0xFFFF
     */
    public int error() {
        return error;
    }
}
