package com.monindo.protocol.s7comm.plus;

import com.monindo.protocol.s7comm.MalformedMessageException;
import com.monindo.protocol.s7comm.codec.Reader;
import com.monindo.protocol.s7comm.codec.Writer;
import java.util.ArrayList;
import java.util.List;

/**
 * The address of a variable: an object, a part of it, and the ids that lead to the variable.
 *
 * @param check   the checksum of the variable, or 0 if the CPU must not check it
 * @param area    the object
 * @param subArea the part of the object
 * @param ids     the ids
 */
public record ItemAddress(long check, long area, long subArea, List<Long> ids) {

    /** The longest path of ids. */
    public static final int MOST_IDS = 64;

    /** Copies the ids. */
    public ItemAddress {
        ids = List.copyOf(ids);
    }

    /**
     * An address without a checksum.
     *
     * @param area    the object
     * @param subArea the part of the object
     * @param ids     the ids
     */
    public ItemAddress(long area, long subArea, List<Long> ids) {
        this(0, area, subArea, ids);
    }

    /**
     * Gives the same address with a checksum.
     *
     * @param newCheck the checksum, or 0 for none
     * @return the address
     */
    public ItemAddress withCheck(long newCheck) {
        return new ItemAddress(newCheck, area, subArea, ids);
    }

    /**
     * The address of a variable by its ids.
     *
     * @param area the object
     * @param ids  the ids
     * @return the address, in the values in force of the object
     */
    public static ItemAddress of(long area, List<Long> ids) {
        return new ItemAddress(area, area >= Ids.DATA_BLOCK ? Ids.VALUES : Ids.AREA_VALUES, ids);
    }

    /**
     * The address of octets in a standard block or an area.
     *
     * @param area   the object
     * @param start  the first octet
     * @param length the number of octets
     * @return the address
     */
    public static ItemAddress octets(long area, int start, int length) {
        return of(area, List.of(Ids.OCTETS, (long) start, (long) length));
    }

    /** {@return the number of fields that a request counts} */
    int fields() {
        return 4 + ids.size();
    }

    /**
     * Writes the address.
     *
     * @param w the writer
     */
    void encode(Writer w) {
        Vlq.u32(w, check);
        Vlq.u32(w, area);
        Vlq.u32(w, ids.size() + 1L);
        Vlq.u32(w, subArea);
        ids.forEach(id -> Vlq.u32(w, id));
    }

    /**
     * Reads an address.
     *
     * @param r the reader
     * @return the address
     * @throws MalformedMessageException if it is cut short or too long
     */
    static ItemAddress decode(Reader r) {
        long check = Vlq.u32(r);
        long area = Vlq.u32(r);
        long count = Vlq.u32(r);
        if (count < 1 || count > MOST_IDS + 1) {
            throw new MalformedMessageException("address with too many ids");
        }
        long subArea = Vlq.u32(r);
        List<Long> ids = new ArrayList<>();
        for (int i = 1; i < count; i++) {
            ids.add(Vlq.u32(r));
        }
        return new ItemAddress(check, area, subArea, ids);
    }
}
