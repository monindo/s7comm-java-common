package com.monindo.protocol.s7comm;

/** The operating state of a CPU. */
public enum CpuState {
    /** The CPU executes its program. */
    RUN,
    /** The CPU does not execute its program. */
    STOP,
    /** The CPU starts. */
    STARTUP,
    /** The program is held at a breakpoint. */
    HOLD,
    /** The CPU is defective. */
    DEFECTIVE,
    /** The CPU gave a state that the library does not know. */
    UNKNOWN;

    /**
     * Returns the state of a code.
     *
     * @param code the low four bits of the state octet of the CPU
     * @return the state; {@link #UNKNOWN} for a code without a meaning
     */
    public static CpuState ofCode(int code) {
        return switch (code) {
            case 8, 9 -> RUN;
            case 1, 2, 3, 4 -> STOP;
            case 5, 6, 7 -> STARTUP;
            case 0xA -> HOLD;
            case 0xD -> DEFECTIVE;
            default -> UNKNOWN;
        };
    }
}
