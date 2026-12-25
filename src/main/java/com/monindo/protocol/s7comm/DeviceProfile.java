package com.monindo.protocol.s7comm;

import java.util.OptionalInt;

/**
 * A family of devices: where its CPU usually is, and which data types it does not have. The facts come from public
 * documents.
 */
public enum DeviceProfile {
    /** SIMATIC S7-300: rack 0, slot 2. */
    S7_300(2),
    /** SIMATIC S7-400. The hardware configuration gives the rack and the slot. */
    S7_400(-1),
    /** SIMATIC S7-1200: rack 0, slot 1. */
    S7_1200(1),
    /** SIMATIC S7-1500: rack 0, slot 1. */
    S7_1500(1),
    /** SIMATIC S7-200 with a communication module. It has no slot: its project gives the TSAPs. */
    S7_200(-1),
    /** LOGO! logic module. It has no slot: its project gives the TSAPs. */
    LOGO(-1);

    private final int slot;

    DeviceProfile(int slot) {
        this.slot = slot;
    }

    /**
     * Returns the usual slot of the CPU in rack 0.
     *
     * @return the slot, or empty if the family has no usual one
     */
    public OptionalInt slot() {
        return slot < 0 ? OptionalInt.empty() : OptionalInt.of(slot);
    }

    /**
     * Tells whether the family has a data type. The library reads and writes the octets in any case.
     *
     * @param type the type
     * @return {@code false} if the documents give the type to other families only; {@code true} if they do not say it
     */
    public boolean has(S7Type type) {
        return switch (type) {
            case LREAL -> this == S7_1200 || this == S7_1500;
            case LWORD, ULINT, LINT -> this == S7_1500;
            default -> true;
        };
    }
}
