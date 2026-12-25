package com.monindo.protocol.s7comm.support;

import com.monindo.protocol.s7comm.S7Data;
import com.monindo.protocol.s7comm.codec.Pdu;
import com.monindo.protocol.s7comm.codec.UserData;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Removes what an anomaly report must not show from a copy of a received message: values of variables, passwords,
 * program blocks, names, and everything that the library cannot type. Zeros replace the octets, so the length and the
 * structure stay. Data block numbers, addresses, codes and lengths stay. It never throws.
 */
public final class MessageRedaction {

    /** Where a message starts. */
    public enum Layer {
        /** A transport packet, without the TPKT header. */
        COTP,
        /** An S7 message, joined from its transport packets. */
        S7
    }

    /**
     * Octets that zeros replaced.
     *
     * @param offset the first octet
     * @param length the number of octets
     */
    public record Range(int offset, int length) {
    }

    /**
     * A redacted copy.
     *
     * @param octets the octets
     * @param zeros  what zeros replaced, in order
     */
    public record Redacted(S7Data octets, List<Range> zeros) {

        /** Copies the list. */
        public Redacted {
            zeros = List.copyOf(zeros);
        }
    }

    private static final int DATA_TPDU = 0xF0;
    private static final int COTP_DATA_HEADER = 3;
    private static final int ITEM_HEADER = 4;
    private static final int USER_DATA_PARAMETERS = 8;
    private static final int LIST_HEADER = 8;
    private static final int GROUP_CYCLIC = 2;

    private final byte[] b;
    private final List<Range> zeros = new ArrayList<>();

    private MessageRedaction(byte[] octets) {
        this.b = octets;
    }

    /**
     * Makes a redacted copy.
     *
     * @param message the message as received
     * @param layer   where it starts
     * @return the copy
     */
    public static Redacted redact(S7Data message, Layer layer) {
        MessageRedaction r = new MessageRedaction(message.bytes());
        if (layer == Layer.S7) {
            r.message(0);
        } else if (r.b.length > COTP_DATA_HEADER && (r.b[1] & 0xF0) == DATA_TPDU) {
            r.message(COTP_DATA_HEADER);
        }
        return new Redacted(S7Data.of(r.b), r.zeros);
    }

    private int u8(int at) {
        return at < b.length ? b[at] & 0xFF : 0;
    }

    private int u16(int at) {
        return u8(at) << 8 | u8(at + 1);
    }

    private void zero(int from, int to) {
        int start = Math.min(from, b.length);
        int end = Math.min(to, b.length);
        if (end > start) {
            Arrays.fill(b, start, end, (byte) 0);
            zeros.add(new Range(start, end - start));
        }
    }

    private void message(int at) {
        int type = u8(at + 1);
        if (u8(at) != 0x32 || b.length < at + Pdu.JOB_HEADER) {
            zero(at + 2, b.length); // Another protocol, or a later part of a message.
            return;
        }
        int parameters = at + (type == Pdu.ACK || type == Pdu.ACK_DATA ? Pdu.ACK_HEADER : Pdu.JOB_HEADER);
        int data = parameters + u16(at + 6);
        if (type == Pdu.USER_DATA) {
            userData(parameters, data);
            return;
        }
        switch (u8(parameters)) {
            case Pdu.READ, Pdu.WRITE -> {
                if (u8(parameters) == Pdu.READ || type == Pdu.JOB) {
                    items(data);
                }
            }
            case Pdu.SETUP, Pdu.STOP, Pdu.PROGRAM_INVOCATION, Pdu.START_UPLOAD, Pdu.UPLOAD, Pdu.END_UPLOAD ->
                    zero(data, b.length);
            default -> zero(parameters + 1, b.length);
        }
    }

    /** The values of a read or of a write. The headers of the items stay. */
    private void items(int from) {
        int at = from;
        while (at + ITEM_HEADER < b.length) {
            int size = u8(at + 1);
            int length = size >= 3 && size <= 5 ? (u16(at + 2) + 7) / 8 : u16(at + 2);
            zero(at + ITEM_HEADER, at + ITEM_HEADER + length);
            at += ITEM_HEADER + length + (length & 1);
        }
    }

    private void userData(int parameters, int data) {
        if (data - parameters < USER_DATA_PARAMETERS) {
            zero(data, b.length);
            return;
        }
        int kind = u8(parameters + 5) >> 4;
        int group = u8(parameters + 5) & 0xF;
        int service = group << 8 | u8(parameters + 6);
        int content = data + ITEM_HEADER;
        if (kind == UserData.REQUEST && (group == GROUP_CYCLIC || group == UserData.BLOCKS
                || service == (UserData.CPU << 8 | 1))) {
            return; // Addresses and numbers only.
        }
        zero(service == (UserData.CPU << 8 | 1) ? content + LIST_HEADER : content, b.length);
    }
}
