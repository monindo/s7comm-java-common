package com.monindo.protocol.s7comm;

import java.io.Serial;

/**
 * The client refused to write a {@link S7Type#STRING} or a {@link S7Type#WSTRING}: the CPU holds a text of another length
 * than the address says, or no text at all. Nothing was written.
 *
 * <p>The CPU keeps the largest number of characters in front of each text. A write with a wrong length could change the
 * variables that follow. So the client reads this length first and compares it with {@link S7Address#length()}.
 */
public final class TextLengthException extends S7Exception {

    @Serial
    private static final long serialVersionUID = 1L;

    /** The length of the address. */
    private final int addressLength;
    /** The length in the CPU. */
    private final int cpuLength;

    /**
     * Creates the failure.
     *
     * @param address       the address of the caller
     * @param cpuLength     the largest number of characters that the CPU holds
     * @param currentLength the present number of characters that the CPU holds
     */
    public TextLengthException(S7Address address, int cpuLength, int currentLength) {
        super("nothing was written to " + address + ": " + reason(address, cpuLength, currentLength), Delivery.NOT_SENT,
                FailureClass.ADDRESS, InstallerHint.WRONG_TEXT_LENGTH);
        this.addressLength = address.length();
        this.cpuLength = cpuLength;
    }

    private static String reason(S7Address a, int max, int current) {
        if (max == 0 || current > max) {
            return "the CPU has no valid " + a.type() + " there: it gives a length of " + current + " of " + max;
        }
        return "the address has a length of " + a.length() + ", and the " + a.type() + " in the CPU one of " + max;
    }

    /**
     * Returns the length that the address gives.
     *
     * @return the largest number of characters, as in {@link S7Address#length()}
     */
    public int addressLength() {
        return addressLength;
    }

    /**
     * Returns the length that the CPU gives.
     *
     * @return the largest number of characters; without a meaning if the CPU has no text at the address
     */
    public int cpuLength() {
        return cpuLength;
    }
}
