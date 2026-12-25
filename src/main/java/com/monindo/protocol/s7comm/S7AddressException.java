package com.monindo.protocol.s7comm;

import java.io.Serial;
import java.util.OptionalInt;

/**
 * An address is not correct. {@link #part()} names the part at fault, so that an application with a form can mark the
 * field.
 */
public final class S7AddressException extends IllegalArgumentException {

    @Serial
    private static final long serialVersionUID = 1L;

    /** A part of an address. */
    public enum Part {
        /** The memory area, for example {@code DB} or {@code M}. */
        AREA,
        /** The number of the data block. */
        DATA_BLOCK,
        /** The first octet, or the number of the first timer or counter. */
        OFFSET,
        /** The bit in the octet. */
        BIT,
        /** The letter of the size: {@code X}, {@code B}, {@code W} or {@code D}. Only a text has it. */
        SIZE,
        /** The data type. */
        TYPE,
        /** The largest number of characters of a text. */
        LENGTH,
        /** The number of values. */
        COUNT
    }

    /** The part at fault. */
    private final Part part;
    /** Where it starts in the text, or -1. */
    private final int position;

    S7AddressException(Part part, int position, String message) {
        super(message);
        this.part = part;
        this.position = position;
    }

    /**
     * Returns the part at fault.
     *
     * @return the part
     */
    public Part part() {
        return part;
    }

    /**
     * Returns where the fault is in the text that {@link S7Address#parse(String)} got.
     *
     * @return the index of a character, from 0 to the length of the text; empty for an address that was not a text
     */
    public OptionalInt position() {
        return position < 0 ? OptionalInt.empty() : OptionalInt.of(position);
    }
}
