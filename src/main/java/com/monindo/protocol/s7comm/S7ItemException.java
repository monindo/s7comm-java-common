package com.monindo.protocol.s7comm;

import java.io.Serial;

/**
 * The CPU refused one variable of a read or of a write. {@link #returnCode()} tells why.
 *
 * <p>A data block with optimized access gives this failure: it has no absolute addresses. In the TIA Portal, turn the
 * optimized access of the data block off.
 */
public final class S7ItemException extends S7Exception {

    @Serial
    private static final long serialVersionUID = 1L;

    /** The code of the CPU. */
    private final int code;

    /**
     * Creates the failure.
     *
     * @param address the address of the caller, as text
     * @param code    the code of the CPU
     */
    public S7ItemException(String address, ReturnCode code) {
        this(address, code, Delivery.ANSWERED);
    }

    /**
     * Creates the failure of a request that needed another one first.
     *
     * @param address  the address of the caller, as text
     * @param code     the code of the CPU
     * @param delivery if the request of the caller was sent
     */
    public S7ItemException(String address, ReturnCode code, Delivery delivery) {
        super("the CPU refused " + address + ": " + code, delivery, about(code), hints(address, code));
        this.code = code.code();
    }

    private S7ItemException(S7ItemException of, Delivery delivery) {
        super(of.getMessage(), delivery, of.failureClass(), of.hints().toArray(InstallerHint[]::new));
        this.code = of.code;
    }

    /**
     * Gives the same failure for a request that needed this one first.
     *
     * @param newDelivery if that request can have reached the CPU
     * @return the failure
     */
    public S7ItemException withDelivery(Delivery newDelivery) {
        return new S7ItemException(this, newDelivery);
    }

    private static FailureClass about(ReturnCode code) {
        return switch (code.code()) {
            case 0x01 -> FailureClass.SERVICE;
            case 0x03 -> FailureClass.ACCESS;
            default -> FailureClass.ADDRESS;
        };
    }

    private static InstallerHint[] hints(String address, ReturnCode code) {
        return switch (code.code()) {
            case 0x03 -> new InstallerHint[] {InstallerHint.WRITE_PROTECTED};
            case 0x05 -> new InstallerHint[] {InstallerHint.OFFSET_PAST_END};
            case 0x0A -> address.startsWith("DB") ? new InstallerHint[] {InstallerHint.BLOCK_MISSING,
                InstallerHint.OPTIMIZED_BLOCK} : new InstallerHint[0];
            default -> new InstallerHint[0];
        };
    }

    /**
     * Returns the reason of the CPU.
     *
     * @return the code
     */
    public ReturnCode returnCode() {
        return new ReturnCode(code);
    }
}
