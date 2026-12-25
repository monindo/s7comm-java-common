package com.monindo.protocol.s7comm.codec;

import com.monindo.protocol.s7comm.MalformedMessageException;
import com.monindo.protocol.s7comm.S7Data;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/**
 * The request of a subscription: the CPU sends the values when they change.
 *
 * @param base   the time base: 0 is 100 ms, 1 is 1 s, 2 is 10 s
 * @param factor the number of time bases between two checks, 1 to 255
 * @param items  the address items
 */
public record Cyclic(int base, int factor, List<Item> items) {

    /** The function group. */
    public static final int GROUP = 2;
    /** Subfunction: end a subscription. */
    public static final int END = 4;
    /** Subfunction: start a subscription that sends changes. */
    public static final int CHANGES = 5;
    /** Subfunction: give a subscription other addresses. */
    public static final int MODIFY = 7;

    private static final long[] BASES = {100, 1_000, 10_000};
    private static final int MAX_FACTOR = 0xFF;

    /** Copies the items. */
    public Cyclic {
        items = List.copyOf(items);
    }

    /**
     * The request with the shortest time that is not under an interval.
     *
     * @param interval the interval, over 0 and at most 2550 seconds
     * @param items    the address items
     * @return the request
     * @throws IllegalArgumentException if the interval is out of its range
     */
    public static Cyclic every(Duration interval, List<Item> items) {
        if (interval.isPositive() && interval.compareTo(Duration.ofMillis(BASES[2] * MAX_FACTOR)) <= 0) {
            long ms = interval.plusNanos(999_999).toMillis();
            for (int base = 0; base < BASES.length; base++) {
                long factor = (ms + BASES[base] - 1) / BASES[base];
                if (factor <= MAX_FACTOR) {
                    return new Cyclic(base, (int) factor, items);
                }
            }
        }
        throw new IllegalArgumentException("the interval of a subscription must be over 0 and at most 2550 seconds");
    }

    /** {@return the time between two checks} */
    public Duration interval() {
        return Duration.ofMillis(BASES[base] * factor);
    }

    /** {@return the data of the request} */
    public S7Data encode() {
        Writer w = new Writer().u16(items.size()).u8(base).u8(factor);
        items.forEach(i -> i.encode(w));
        return w.data();
    }

    /**
     * Reads the data of a request.
     *
     * @param data the data
     * @return the request
     * @throws MalformedMessageException if it does not decode, or a number is out of its range
     */
    public static Cyclic decode(S7Data data) {
        Reader r = new Reader(data);
        int count = r.u16();
        int base = r.u8();
        int factor = r.u8();
        if (base >= BASES.length || factor == 0) {
            throw new MalformedMessageException("unknown time of a subscription");
        }
        return new Cyclic(base, factor, Variables.items(r, count));
    }

    /**
     * The values of an answer or of a later message.
     *
     * @param values one data item for each address item
     * @return the data
     */
    public static S7Data values(List<DataItem> values) {
        return new Writer().u16(values.size()).octets(Variables.encode(values)).data();
    }

    /**
     * Reads the values of a subscription with one address item of ranges.
     *
     * @param ranges the ranges of the request
     * @param data   the data of the answer or of the later message
     * @return one result for each range
     * @throws MalformedMessageException if the data does not fit the request
     */
    public static List<Range.Value> values(List<Range> ranges, S7Data data) {
        Reader r = new Reader(data);
        if (r.u16() != 1) {
            throw new MalformedMessageException("the message has another number of items than the subscription");
        }
        DataItem item = DataItem.decode(r, true);
        if (r.remaining() > 0) {
            throw new MalformedMessageException("octets after the last data item");
        }
        if (!item.code().success()) {
            List<Range.Value> refused = new ArrayList<>();
            ranges.forEach(x -> refused.add(new Range.Value(item.code(), S7Data.empty())));
            return refused;
        }
        return Range.decode(ranges, item.data());
    }

    /**
     * The data that ends a subscription.
     *
     * @param subscription the identifier: the sequence number of the answer
     * @return the data
     */
    public static S7Data end(int subscription) {
        return new Writer().u8(CHANGES).u8(subscription).data();
    }

    /**
     * The subscription that a request ends.
     *
     * @param data the data of the request
     * @return the identifier
     * @throws MalformedMessageException if the data has another length
     */
    public static int ended(S7Data data) {
        if (data.length() != 2) {
            throw new MalformedMessageException("the end of a subscription has another length");
        }
        return (int) data.unsigned(1, 1);
    }
}
