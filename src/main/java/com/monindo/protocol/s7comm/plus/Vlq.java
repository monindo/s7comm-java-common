package com.monindo.protocol.s7comm.plus;

import com.monindo.protocol.s7comm.MalformedMessageException;
import com.monindo.protocol.s7comm.codec.Reader;
import com.monindo.protocol.s7comm.codec.Writer;

/** Numbers of variable length: groups of 7 bits, the most significant one first. */
public final class Vlq {

    private static final int MORE = 0x80;
    private static final int GROUP = 0x7F;
    private static final int SIGN = 0x40;
    private static final int LONGEST_32 = 5;
    private static final int LONGEST_64 = 9;
    /** From this value on, a 64-bit number takes eight groups and one full octet. */
    private static final int FULL_BITS = 56;
    private static final String RANGE = "number out of range";

    private Vlq() {
    }

    /**
     * Reads an unsigned number of 32 bits.
     *
     * @param r the reader
     * @return the number
     * @throws MalformedMessageException if it is cut short or too large
     */
    public static long u32(Reader r) {
        long v = 0;
        for (int i = 0; i < LONGEST_32; i++) {
            int b = r.u8();
            v = v << 7 | b & GROUP;
            if ((b & MORE) == 0) {
                return checked(v, v <= 0xFFFF_FFFFL);
            }
        }
        throw new MalformedMessageException(RANGE);
    }

    /**
     * Reads a signed number of 32 bits.
     *
     * @param r the reader
     * @return the number
     * @throws MalformedMessageException if it is cut short or too large
     */
    public static long i32(Reader r) {
        long v = 0;
        for (int i = 0; i < LONGEST_32; i++) {
            int b = r.u8();
            v = i == 0 ? signed(b) : v << 7 | b & GROUP;
            if ((b & MORE) == 0) {
                return checked(v, v == (int) v);
            }
        }
        throw new MalformedMessageException(RANGE);
    }

    private static long checked(long v, boolean ok) {
        if (!ok) {
            throw new MalformedMessageException(RANGE);
        }
        return v;
    }

    private static long signed(int first) {
        return (first & SIGN) == 0 ? first & (GROUP >> 1) : first | -(long) SIGN;
    }

    /**
     * Reads an unsigned number of 64 bits.
     *
     * @param r the reader
     * @return the bits of the number
     */
    public static long u64(Reader r) {
        return wide(r, false);
    }

    /**
     * Reads a signed number of 64 bits.
     *
     * @param r the reader
     * @return the number
     */
    public static long i64(Reader r) {
        return wide(r, true);
    }

    private static long wide(Reader r, boolean signed) {
        long v = 0;
        for (int i = 0; i < LONGEST_64 - 1; i++) {
            int b = r.u8();
            v = i == 0 && signed ? signed(b) : v << 7 | b & GROUP;
            if ((b & MORE) == 0) {
                return v;
            }
        }
        return v << 8 | r.u8();
    }

    /**
     * Writes an unsigned number of 32 bits.
     *
     * @param w the writer
     * @param v the number
     */
    public static void u32(Writer w, long v) {
        u64(w, v & 0xFFFF_FFFFL);
    }

    /**
     * Writes an unsigned number of 64 bits.
     *
     * @param w the writer
     * @param v the bits of the number
     */
    public static void u64(Writer w, long v) {
        if (v >>> FULL_BITS != 0) {
            full(w, v);
            return;
        }
        int groups = 1;
        while (v >>> 7 * groups != 0) {
            groups++;
        }
        groups(w, v, groups);
    }

    /**
     * Writes a signed number of 32 or 64 bits.
     *
     * @param w the writer
     * @param v the number
     */
    public static void i64(Writer w, long v) {
        if (v >> FULL_BITS - 1 != 0 && v >> FULL_BITS - 1 != -1) {
            full(w, v);
            return;
        }
        int groups = 1;
        while (v >> 7 * groups - 1 != 0 && v >> 7 * groups - 1 != -1) {
            groups++;
        }
        groups(w, v, groups);
    }

    private static void groups(Writer w, long v, int count) {
        for (int i = count - 1; i >= 0; i--) {
            w.u8((int) (v >> 7 * i) & GROUP | (i > 0 ? MORE : 0));
        }
    }

    private static void full(Writer w, long v) {
        for (int i = LONGEST_64 - 2; i >= 0; i--) {
            w.u8((int) (v >>> 8 + 7 * i) & GROUP | MORE);
        }
        w.u8((int) v);
    }
}
