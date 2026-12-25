package com.monindo.protocol.s7comm;

import com.monindo.protocol.s7comm.registry.PlusCodes;
import java.io.Serial;

/**
 * A CPU refused a request of S7comm-plus. {@link #returnValue()} has the 64 bits that it sent, {@link #code()} the part
 * that tells the reason.
 */
public final class S7PlusErrorException extends S7Exception {

    @Serial
    private static final long serialVersionUID = 1L;

    /** The return value. */
    private final long returnValue;

    /**
     * Creates the failure.
     *
     * @param what        what the CPU refused, without peer data
     * @param returnValue the return value of the CPU
     */
    public S7PlusErrorException(String what, long returnValue) {
        super(String.format("the CPU refused %s: %d (%s), return value 0x%016X", what, PlusCodes.code(returnValue),
                PlusCodes.name(PlusCodes.code(returnValue)), returnValue), Delivery.ANSWERED,
                about(PlusCodes.code(returnValue)), hints(PlusCodes.code(returnValue)));
        this.returnValue = returnValue;
    }

    private S7PlusErrorException(S7PlusErrorException of, Delivery delivery) {
        super(of.getMessage(), delivery, of.failureClass(), of.hints().toArray(InstallerHint[]::new));
        this.returnValue = of.returnValue;
    }

    private static FailureClass about(int code) {
        return switch (code) {
            case -100, -118, 22 -> FailureClass.ACCESS;
            case -12, -255 -> FailureClass.ADDRESS;
            case -2 -> FailureClass.DATA;
            case -113, -520 -> FailureClass.CONNECTION;
            default -> FailureClass.SERVICE;
        };
    }

    private static InstallerHint[] hints(int code) {
        return switch (code) {
            case -100 -> new InstallerHint[] {InstallerHint.PROTECTION_LEVEL};
            case -113 -> new InstallerHint[] {InstallerHint.NO_FREE_CONNECTION};
            case -118, 22 -> new InstallerHint[] {InstallerHint.WRONG_PASSWORD};
            default -> new InstallerHint[0];
        };
    }

    /**
     * Gives the same failure for a request that needed this one first.
     *
     * @param newDelivery if that request can have reached the CPU
     * @return the failure
     */
    public S7PlusErrorException withDelivery(Delivery newDelivery) {
        return new S7PlusErrorException(this, newDelivery);
    }

    /**
     * Returns the whole return value.
     *
     * @return the 64 bits
     */
    public long returnValue() {
        return returnValue;
    }

    /**
     * Returns the reason. Most reasons are negative, for example -12 for an object that does not exist.
     *
     * @return the signed code
     */
    public int code() {
        return PlusCodes.code(returnValue);
    }
}
