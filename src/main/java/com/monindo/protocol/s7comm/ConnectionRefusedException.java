package com.monindo.protocol.s7comm;

import com.monindo.protocol.s7comm.registry.CodeNames;
import java.io.Serial;

/**
 * The device refused the connection. The TCP connection opened, but no S7 connection did.
 *
 * <p>Usual causes: the rack or the slot is wrong, the device needs its own TSAPs (S7-200 and LOGO!), or all its
 * connections are in use. Check the {@link Tsap} of the client builder.
 */
public final class ConnectionRefusedException extends S7Exception {

    @Serial
    private static final long serialVersionUID = 1L;

    /** The reason of the device. */
    private final int reason;

    /**
     * Creates the failure.
     *
     * @param reason the reason octet of the disconnect request, or -1 when the device gave none
     */
    public ConnectionRefusedException(int reason) {
        super("the device refused the connection: " + (reason < 0 ? "it closed the connection without a reason"
                : String.format("reason 0x%02X (%s)", reason, CodeNames.disconnect(reason)))
                + "; check the rack and the slot, or the TSAPs", Delivery.NOT_SENT, FailureClass.CONNECTION, hints(reason));
        this.reason = reason;
    }

    private static InstallerHint[] hints(int reason) {
        return switch (reason) {
            case 0x01, 0x81 -> new InstallerHint[] {InstallerHint.NO_FREE_CONNECTION};
            case 0x02, 0x03 -> new InstallerHint[] {InstallerHint.WRONG_RACK_OR_SLOT};
            default -> new InstallerHint[] {InstallerHint.WRONG_RACK_OR_SLOT, InstallerHint.NO_FREE_CONNECTION};
        };
    }

    /**
     * Returns the reason of the device.
     *
     * @return the reason octet, or -1 when the device gave none
     */
    public int reason() {
        return reason;
    }
}
