package com.monindo.protocol.s7comm.codec;

import com.monindo.protocol.s7comm.MalformedMessageException;
import com.monindo.protocol.s7comm.ReturnCode;
import com.monindo.protocol.s7comm.S7Data;

/**
 * A data item: a result with octets.
 *
 * @param code the return code; 0 in a request
 * @param size the transport size
 * @param data the octets
 */
public record DataItem(ReturnCode code, int size, S7Data data) {

    /** Octets of a data item before its content. */
    public static final int HEADER = 4;
    /** Transport size of a bit; the length counts bits. */
    public static final int BIT = 3;
    /** Transport size of octets and words; the length counts bits. */
    public static final int BYTE = 4;
    /** Transport size of integers of 16 bits; the length counts bits. */
    public static final int INTEGER = 5;
    /** Transport size of integers of 32 bits; the length counts octets. */
    public static final int DINTEGER = 6;
    /** Transport size of floating point numbers; the length counts octets. */
    public static final int REAL = 7;
    /** Transport size of an octet string; the length counts octets. */
    public static final int OCTET_STRING = 9;

    private static final int ELEMENT_CHAR = 3;
    private static final int ELEMENT_INT = 5;
    private static final int ELEMENT_REAL = 8;

    private static final ReturnCode NONE = new ReturnCode(0);

    /**
     * The data of a request. Its transport size is {@link #BIT} for a bit, an octet string for timers and counters, and
     * {@link #BYTE} for every other element size.
     *
     * @param item the address item
     * @param data the octets
     * @return the data item
     */
    public static DataItem request(Item item, S7Data data) {
        return new DataItem(NONE, sizeOf(item), data);
    }

    /**
     * A successful result. Its transport size follows the element size of the item: an octet string for characters,
     * timers and counters, {@link #INTEGER} for {@code INT} and {@link #REAL} for {@code REAL}. The other element sizes
     * have {@link #BIT} or {@link #BYTE}.
     *
     * @param item the address item
     * @param data the octets
     * @return the data item
     */
    public static DataItem success(Item item, S7Data data) {
        int size = !item.ranges().isEmpty() ? OCTET_STRING : switch (item.size()) {
            case ELEMENT_CHAR -> OCTET_STRING;
            case ELEMENT_INT -> INTEGER;
            case ELEMENT_REAL -> REAL;
            default -> sizeOf(item);
        };
        return new DataItem(ReturnCode.SUCCESS, size, data);
    }

    /**
     * A failed result.
     *
     * @param code the reason
     * @return the data item
     */
    public static DataItem failure(ReturnCode code) {
        return new DataItem(code, 0, S7Data.empty());
    }

    private static int sizeOf(Item item) {
        return !item.ranges().isEmpty() ? OCTET_STRING : switch (item.size()) {
            case Item.BIT -> BIT;
            case 0x1C, 0x1D -> OCTET_STRING;
            default -> BYTE;
        };
    }

    /**
     * Writes the data item.
     *
     * @param w    the target
     * @param last {@code true} for the last item, which has no fill octet
     */
    public void encode(Writer w, boolean last) {
        int length = size == BIT ? data.length() : size == BYTE || size == INTEGER ? data.length() * 8 : data.length();
        w.u8(code.code()).u8(size).u16(length).octets(data);
        if (!last && data.length() % 2 != 0) {
            w.u8(0);
        }
    }

    /**
     * Reads a data item.
     *
     * @param r      the source
     * @param answer {@code true} in an answer, where no octets follow a failed item
     * @return the item
     */
    static DataItem decode(Reader r, boolean answer) {
        ReturnCode code = new ReturnCode(r.u8());
        int size = r.u8();
        int length = r.u16();
        if (answer && !code.success()) {
            return failure(code); // Some servers give a length here, but send no octets.
        }
        int octets = switch (size) {
            case BIT, BYTE, INTEGER -> (length + 7) / 8;
            case 0, DINTEGER, REAL, OCTET_STRING -> length;
            default -> throw new MalformedMessageException("unknown transport size");
        };
        S7Data data = r.octets(octets);
        if (octets % 2 != 0 && r.remaining() > 0) {
            r.skip(1);
        }
        return new DataItem(code, size, data);
    }
}
