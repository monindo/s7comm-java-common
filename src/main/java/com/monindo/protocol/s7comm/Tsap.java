package com.monindo.protocol.s7comm;

/**
 * The address of one end of an S7 connection (transport service access point), 16 bits.
 *
 * <p>For an S7-300, S7-400, S7-1200 or S7-1500, {@link #of(ConnectionType, int, int)} makes the called TSAP from the
 * rack and the slot of the CPU. An S7-200 and a LOGO! have the TSAPs that their configuration gives.
 * {@snippet class=JavadocSnippetsTest region=tsap}
 *
 * @param value the value, 0 to 0xFFFF
 */
public record Tsap(int value) {

    /** The calling TSAP that clients use when the device does not ask for another one. */
    public static final Tsap DEFAULT_CALLING = new Tsap(0x0100);

    /**
     * Checks the value.
     *
     * @throws IllegalArgumentException if the value is not 0 to 0xFFFF
     */
    public Tsap {
        if (value < 0 || value > 0xFFFF) {
            throw new IllegalArgumentException("the TSAP must be 0 to 0xFFFF");
        }
    }

    /**
     * Returns the TSAP of a CPU.
     *
     * @param type the kind of connection
     * @param rack the rack, 0 to 7
     * @param slot the slot of the CPU, 0 to 31: usually 2 for an S7-300, and 1 for an S7-1200 or S7-1500
     * @return the TSAP
     * @throws IllegalArgumentException if the rack or the slot is out of its range
     */
    public static Tsap of(ConnectionType type, int rack, int slot) {
        if (rack < 0 || rack > 7 || slot < 0 || slot > 31) {
            throw new IllegalArgumentException("the rack must be 0 to 7 and the slot 0 to 31");
        }
        return new Tsap(type.code() << 8 | rack << 5 | slot);
    }

    /**
     * Reads a TSAP in the notation of the Siemens tools, for example {@code 10.01}, or in hexadecimal, for example
     * {@code 0x1001}.
     *
     * @param text the text
     * @return the TSAP
     * @throws IllegalArgumentException if the text is not a TSAP
     */
    public static Tsap parse(String text) {
        if (text.matches("[0-9A-Fa-f]{2}\\.[0-9A-Fa-f]{2}")) {
            return new Tsap(Integer.parseInt(text.substring(0, 2) + text.substring(3), 16));
        }
        if (text.matches("0[xX][0-9A-Fa-f]{1,4}")) {
            return new Tsap(Integer.parseInt(text.substring(2), 16));
        }
        throw new IllegalArgumentException("not a TSAP, for example 10.01 or 0x1001");
    }

    /**
     * Returns the TSAP in the notation of the Siemens tools.
     *
     * @return the text, for example {@code 01.02}
     */
    @Override
    public String toString() {
        return String.format("%02X.%02X", value >> 8, value & 0xFF);
    }
}
