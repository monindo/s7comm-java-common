package com.monindo.protocol.s7comm.plus;

import com.monindo.protocol.s7comm.MalformedMessageException;
import com.monindo.protocol.s7comm.S7Data;
import com.monindo.protocol.s7comm.codec.Reader;
import com.monindo.protocol.s7comm.codec.Writer;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * New values of a subscription.
 *
 * @param tick     the credit that was used
 * @param sequence the number of the message
 * @param counter  the change counter of the subscription
 * @param values   the values by reference
 * @param octets   the values as the CPU sent them, by reference: flags, type and content
 * @param errors   the references that have no value
 */
public record Notification(int tick, long sequence, int counter, Map<Long, PlusValue> values, Map<Long, S7Data> octets,
        List<Long> errors) {

    private static final int RESERVED = 6;
    private static final int VALUE = 0x92;
    private static final int VALUE_SHORT = 0x9B;
    private static final int ERROR = 0x13;
    private static final int ERROR_OLD = 0x03;

    /** Copies the collections. */
    public Notification {
        values = java.util.Collections.unmodifiableMap(new LinkedHashMap<>(values));
        octets = Map.copyOf(octets);
        errors = List.copyOf(errors);
    }

    /**
     * A notification to send.
     *
     * @param tick     the credit that was used
     * @param sequence the number of the message
     * @param counter  the change counter of the subscription
     * @param values   the values by reference
     * @param errors   the references that have no value
     */
    public Notification(int tick, long sequence, int counter, Map<Long, PlusValue> values, List<Long> errors) {
        this(tick, sequence, counter, values, Map.of(), errors);
    }

    private static void value(Reader r, long reference, Map<Long, PlusValue> values, Map<Long, S7Data> octets) {
        int from = r.position();
        values.put(reference, PlusValue.decode(r));
        octets.put(reference, r.since(from));
    }

    /**
     * Reads the body of a notification.
     *
     * @param body the octets after the number of the subscription
     * @return the notification
     * @throws MalformedMessageException if it does not decode
     */
    public static Notification decode(S7Data body) {
        Reader r = new Reader(body);
        r.skip(RESERVED);
        int tick = r.u8();
        long sequence = Vlq.u32(r);
        int counter = r.u8();
        if (counter == 0) {
            r.skip(7); // The rest of the time.
            counter = r.u8();
        }
        Map<Long, PlusValue> values = new LinkedHashMap<>();
        Map<Long, S7Data> octets = new LinkedHashMap<>();
        List<Long> errors = new ArrayList<>();
        int kind;
        while (r.remaining() > 0 && (kind = r.u8()) != 0) {
            switch (kind) {
                case VALUE -> value(r, r.u32(), values, octets);
                case VALUE_SHORT -> value(r, Vlq.u32(r), values, octets);
                case ERROR, ERROR_OLD -> errors.add(r.u32());
                default -> throw new MalformedMessageException("unknown item in a notification");
            }
        }
        return new Notification(tick, sequence, counter, values, octets, errors);
    }

    /**
     * Writes the notification.
     *
     * @param subscription the number of the subscription
     * @return the message
     */
    public S7Data encode(long subscription) {
        Writer w = new Writer().u8(PlusMessage.NOTIFICATION).u32(subscription).zeros(RESERVED).u8(tick);
        Vlq.u32(w, sequence);
        w.u8(counter);
        values.forEach((reference, value) -> {
            w.u8(VALUE).u32(reference);
            value.encode(w);
        });
        errors.forEach(reference -> w.u8(ERROR).u32(reference));
        return w.u8(0).zeros(4).data();
    }
}
