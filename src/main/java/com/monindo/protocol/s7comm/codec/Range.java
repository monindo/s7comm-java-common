package com.monindo.protocol.s7comm.codec;

import com.monindo.protocol.s7comm.MalformedMessageException;
import com.monindo.protocol.s7comm.ReturnCode;
import com.monindo.protocol.s7comm.S7Data;
import java.util.ArrayList;
import java.util.List;

/**
 * A run of octets in a data block, as the short address form (syntax 0xB0) gives it. The values of several ranges share
 * one data item: a return code for each range, and its octets after a success.
 *
 * @param octets the number of octets, 1 to 255
 * @param db     the data block
 * @param start  the first octet
 */
public record Range(int octets, int db, int start) {

    /** The most ranges of one address item: its length has one octet. */
    public static final int MAX_RANGES = 50;
    /** The most octets of one range. */
    public static final int MAX_OCTETS = 0xFF;
    /** Octets of an encoded range. */
    public static final int LENGTH = 5;

    /** The return code of a range that did not change since the last message of a subscription. */
    public static final ReturnCode UNCHANGED = new ReturnCode(0xFE);

    /**
     * The result of one range.
     *
     * @param code   the return code
     * @param octets the octets, empty without a success
     */
    public record Value(ReturnCode code, S7Data octets) {
    }

    /**
     * The content of the data item for several ranges.
     *
     * @param values one result for each range
     * @return the octets
     */
    public static S7Data encode(List<Value> values) {
        Writer w = new Writer();
        values.forEach(v -> w.u8(v.code().code()).octets(v.code().success() ? v.octets() : S7Data.empty()));
        return w.data();
    }

    /**
     * Reads the content of the data item for several ranges.
     *
     * @param ranges  the ranges of the request
     * @param content the octets
     * @return one result for each range
     * @throws MalformedMessageException if the octets do not fit the ranges
     */
    public static List<Value> decode(List<Range> ranges, S7Data content) {
        Reader r = new Reader(content);
        List<Value> values = new ArrayList<>(ranges.size());
        for (Range range : ranges) {
            ReturnCode code = new ReturnCode(r.u8());
            values.add(new Value(code, code.success() ? r.octets(range.octets()) : S7Data.empty()));
        }
        if (r.remaining() > 0) {
            throw new MalformedMessageException("the octets do not fit the ranges of the request");
        }
        return values;
    }
}
