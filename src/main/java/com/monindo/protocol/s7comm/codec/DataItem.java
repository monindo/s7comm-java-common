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
    /** Transport size of an octet string; the length counts octets. */
    public static final int OCTET_STRING = 9;

    private static final ReturnCode NONE = new ReturnCode(0);

    /**
     * The data of a request.
     *
     * @param item the address item
     * @param data the octets
     * @return the data item
     */
    public static DataItem request(Item item, S7Data data) {
        return new DataItem(NONE, sizeOf(item), data);
    }

    /**
     * A successful result.
     *
     * @param item the address item
     * @param data the octets
     * @return the data item
     */
    public static DataItem success(Item item, S7Data data) {
        return new DataItem(ReturnCode.SUCCESS, sizeOf(item), data);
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
        int length = size == BIT ? data.length() : size == BYTE || size == 5 ? data.length() * 8 : data.length();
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
            case BIT, BYTE, 5 -> (length + 7) / 8;
            case 0, 6, 7, OCTET_STRING -> length;
            default -> throw new MalformedMessageException("unknown transport size");
        };
        S7Data data = r.octets(octets);
        if (octets % 2 != 0 && r.remaining() > 0) {
            r.skip(1);
        }
        return new DataItem(code, size, data);
    }
}
