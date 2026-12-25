package com.monindo.protocol.s7comm;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * A STEP 7 data type. {@link S7Value} tells which Java type holds its values.
 */
public enum S7Type {
    /** One bit. */
    BOOL(0, Kind.BOOLEAN),
    /** 8 bits, unsigned. */
    BYTE(1, Kind.INTEGER),
    /** 16 bits, unsigned. */
    WORD(2, Kind.INTEGER),
    /** 32 bits, unsigned. */
    DWORD(4, Kind.INTEGER),
    /** 64 bits. A {@code long} holds the bits: use the unsigned methods of {@link Long}. */
    LWORD(8, Kind.INTEGER),
    /** 8-bit signed integer. */
    SINT(1, Kind.INTEGER),
    /** 16-bit signed integer. */
    INT(2, Kind.INTEGER),
    /** 32-bit signed integer. */
    DINT(4, Kind.INTEGER),
    /** 64-bit signed integer. */
    LINT(8, Kind.INTEGER),
    /** 8-bit unsigned integer. */
    USINT(1, Kind.INTEGER),
    /** 16-bit unsigned integer. */
    UINT(2, Kind.INTEGER),
    /** 32-bit unsigned integer. */
    UDINT(4, Kind.INTEGER),
    /** 64-bit unsigned integer. A {@code long} holds the bits: use the unsigned methods of {@link Long}. */
    ULINT(8, Kind.INTEGER),
    /** 32-bit floating point number. */
    REAL(4, Kind.REAL),
    /** 64-bit floating point number. */
    LREAL(8, Kind.REAL),
    /** One character of 8 bits (ISO 8859-1). */
    CHAR(1, Kind.TEXT),
    /** One character of 16 bits (UTF-16). */
    WCHAR(2, Kind.TEXT),
    /** Text of up to 254 characters of 8 bits (ISO 8859-1). */
    STRING(0, Kind.TEXT),
    /** Text of up to 16382 characters of 16 bits (UTF-16). */
    WSTRING(0, Kind.TEXT),
    /** A duration of 0 ms to 9990 s, with three digits. */
    S5TIME(2, Kind.DURATION),
    /** A signed duration in milliseconds. */
    TIME(4, Kind.DURATION),
    /** A signed duration in nanoseconds. */
    LTIME(8, Kind.DURATION),
    /** A date from 1990-01-01. */
    DATE(2, Kind.DATE),
    /** A time of day in milliseconds. */
    TIME_OF_DAY(4, Kind.TIME),
    /** A time of day in nanoseconds. */
    LTIME_OF_DAY(8, Kind.TIME),
    /** A date and time from 1990 to 2089, in milliseconds. */
    DATE_AND_TIME(8, Kind.DATE_TIME),
    /** A date and time from 1970 to 2262, in nanoseconds, as a count. */
    LDT(8, Kind.DATE_TIME),
    /** A date and time from 1970 to 2262, in nanoseconds, as a structure. */
    DTL(12, Kind.DATE_TIME),
    /** The remaining time of an S7 timer. */
    TIMER(2, Kind.DURATION),
    /** The count of an S7 counter, 0 to 999. */
    COUNTER(2, Kind.INTEGER);

    /** The Java type of a value. */
    enum Kind {
        BOOLEAN, INTEGER, REAL, TEXT, DURATION, DATE, TIME, DATE_TIME
    }

    private static final Map<String, S7Type> NAMES = new HashMap<>();

    static {
        for (S7Type t : values()) {
            NAMES.put(t.name(), t);
        }
        NAMES.put("TOD", TIME_OF_DAY);
        NAMES.put("LTOD", LTIME_OF_DAY);
        NAMES.put("DT", DATE_AND_TIME);
    }

    private final int octets;
    private final Kind kind;

    S7Type(int octets, Kind kind) {
        this.octets = octets;
        this.kind = kind;
    }

    Kind kind() {
        return kind;
    }

    /**
     * Returns the size of one value.
     *
     * @return the number of octets, or 0 when the type alone does not give it: {@link #BOOL}, {@link #STRING} and
     *         {@link #WSTRING}
     */
    public int octets() {
        return octets;
    }

    /**
     * Tells whether an address of this type has a text length.
     *
     * @return {@code true} for {@link #STRING} and {@link #WSTRING}
     */
    public boolean hasLength() {
        return this == STRING || this == WSTRING;
    }

    /** The type of a name, or {@code null}. */
    static S7Type find(String name) {
        return NAMES.get(name.toUpperCase(Locale.ROOT));
    }

    /**
     * Returns the type of a name, in upper or lower case. {@code TOD}, {@code LTOD} and {@code DT} are short names.
     *
     * @param name the name, for example {@code REAL}
     * @return the type
     * @throws IllegalArgumentException if no type has this name
     */
    public static S7Type parse(String name) {
        S7Type t = find(name);
        if (t == null) {
            throw new IllegalArgumentException("unknown data type: " + name);
        }
        return t;
    }
}
