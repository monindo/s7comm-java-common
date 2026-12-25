package com.monindo.protocol.s7comm;

/** A memory area of a CPU. */
public enum S7Area {
    /** Direct access to the inputs and outputs of the modules, without the process image ({@code P}). */
    PERIPHERY(0x80, "P"),
    /** The process image of the inputs ({@code I}, in German {@code E}). */
    INPUTS(0x81, "I"),
    /** The process image of the outputs ({@code Q}, in German {@code A}). */
    OUTPUTS(0x82, "Q"),
    /** The markers, also called flags or bit memory ({@code M}). */
    MARKERS(0x83, "M"),
    /** A data block ({@code DB}). */
    DATA_BLOCK(0x84, "DB"),
    /** The S7 counters ({@code C}, in German {@code Z}). Each one has a number. */
    COUNTERS(0x1C, "C"),
    /** The S7 timers ({@code T}). Each one has a number. */
    TIMERS(0x1D, "T");

    private final int code;
    private final String symbol;

    S7Area(int code, String symbol) {
        this.code = code;
        this.symbol = symbol;
    }

    /**
     * Returns the code of the area in a message.
     *
     * @return the code
     */
    public int code() {
        return code;
    }

    /**
     * Returns the letters of the area in an address, for example {@code DB}.
     *
     * @return the letters
     */
    public String symbol() {
        return symbol;
    }

    /**
     * Tells whether the elements of the area have numbers instead of octet addresses.
     *
     * @return {@code true} for the timers and the counters
     */
    public boolean numbered() {
        return this == TIMERS || this == COUNTERS;
    }
}
