package com.monindo.protocol.s7comm.codec;

import com.monindo.protocol.s7comm.MalformedMessageException;
import com.monindo.protocol.s7comm.S7Data;
import java.util.ArrayList;
import java.util.List;

/** A COTP class 0 TPDU: the content of one TPKT packet. */
public sealed interface Cotp {

    /** The parameter value that asks for TPDUs of 1024 octets. */
    int TPDU_1024 = 0x0A;
    /** Octets of a data TPDU before its content. */
    int DATA_HEADER = 3;
    /** The largest TPDU on TCP when nothing was negotiated. */
    int DEFAULT_TPDU = 65_531;

    /**
     * A connection request or confirm.
     *
     * @param confirm     {@code true} for the confirm
     * @param destination the destination reference
     * @param source      the source reference
     * @param tpduSize    the TPDU size as a power of two, or 0 without the parameter
     * @param calling     the calling TSAP, empty without the parameter
     * @param called      the called TSAP, empty without the parameter
     */
    record Connect(boolean confirm, int destination, int source, int tpduSize, S7Data calling, S7Data called)
            implements Cotp {

        @Override
        public S7Data encode() {
            Writer p = new Writer();
            if (tpduSize != 0) {
                p.u8(0xC0).u8(1).u8(tpduSize);
            }
            if (calling.length() > 0) {
                p.u8(0xC1).u8(calling.length()).octets(calling);
            }
            if (called.length() > 0) {
                p.u8(0xC2).u8(called.length()).octets(called);
            }
            return new Writer().u8(6 + p.size()).u8(confirm ? 0xD0 : 0xE0).u16(destination).u16(source).u8(0)
                    .octets(p.data()).data();
        }

        /** {@return the largest TPDU in octets, header included} */
        public int maxTpdu() {
            return tpduSize == 0 ? DEFAULT_TPDU : 1 << tpduSize;
        }
    }

    /**
     * A disconnect request: the peer refuses or ends the connection.
     *
     * @param destination the destination reference
     * @param source      the source reference
     * @param reason      the reason octet
     */
    record Disconnect(int destination, int source, int reason) implements Cotp {
        @Override
        public S7Data encode() {
            return new Writer().u8(6).u8(0x80).u16(destination).u16(source).u8(reason).data();
        }
    }

    /**
     * Data.
     *
     * @param last    {@code true} on the last TPDU of a message
     * @param content the octets
     */
    record Data(boolean last, S7Data content) implements Cotp {
        @Override
        public S7Data encode() {
            return new Writer().u8(2).u8(0xF0).u8(last ? 0x80 : 0).octets(content).data();
        }
    }

    /** {@return the octets of the TPDU, without the TPKT header} */
    S7Data encode();

    /**
     * Decodes a TPDU.
     *
     * @param tpdu the content of one TPKT packet
     * @return the TPDU
     * @throws MalformedMessageException if it is not a TPDU that S7 uses
     */
    static Cotp decode(S7Data tpdu) {
        Reader r = new Reader(tpdu);
        int length = r.u8();
        if (length > r.remaining()) {
            throw new MalformedMessageException("COTP header longer than the packet");
        }
        Reader h = new Reader(r.octets(length));
        int code = h.u8();
        switch (code & 0xF0) {
            case 0xF0 -> {
                if (length != 2) {
                    throw new MalformedMessageException("COTP data header of a wrong length");
                }
                return new Data((h.u8() & 0x80) != 0, r.rest());
            }
            case 0x80 -> {
                return new Disconnect(h.u16(), h.u16(), h.u8());
            }
            case 0xD0, 0xE0 -> {
                return connect((code & 0xF0) == 0xD0, h);
            }
            default -> throw new MalformedMessageException("unknown COTP packet type");
        }
    }

    private static Connect connect(boolean confirm, Reader h) {
        int destination = h.u16();
        int source = h.u16();
        if ((h.u8() & 0xF0) != 0) {
            throw new MalformedMessageException("COTP class other than 0");
        }
        int size = 0;
        S7Data calling = S7Data.empty();
        S7Data called = S7Data.empty();
        while (h.remaining() > 0) {
            int code = h.u8();
            S7Data value = h.octets(h.u8());
            switch (code) {
                case 0xC0 -> {
                    if (value.length() != 1 || value.unsigned(0, 1) < 7 || value.unsigned(0, 1) > 13) {
                        throw new MalformedMessageException("wrong TPDU size");
                    }
                    size = (int) value.unsigned(0, 1);
                }
                case 0xC1 -> calling = value;
                case 0xC2 -> called = value;
                default -> {
                    // Other parameters have no meaning for S7.
                }
            }
        }
        return new Connect(confirm, destination, source, size, calling, called);
    }

    /**
     * Cuts a message into data TPDUs.
     *
     * @param message the message
     * @param maxTpdu the largest TPDU, header included
     * @return the TPDUs, encoded, in order
     */
    static List<S7Data> split(S7Data message, int maxTpdu) {
        int step = maxTpdu - DATA_HEADER;
        List<S7Data> out = new ArrayList<>(1);
        int from = 0;
        do {
            int n = Math.min(step, message.length() - from);
            out.add(new Data(from + n == message.length(), message.slice(from, n)).encode());
            from += n;
        } while (from < message.length());
        return out;
    }

    /** Joins the data TPDUs of a message, up to a bound. Used by one thread. */
    final class Joiner {

        private final int maxOctets;
        private Writer parts;

        /**
         * A joiner.
         *
         * @param maxOctets the longest message
         */
        public Joiner(int maxOctets) {
            this.maxOctets = maxOctets;
        }

        /**
         * Adds a TPDU.
         *
         * @param data the TPDU
         * @return the message, or {@code null} while it is not complete
         * @throws MalformedMessageException if the message is longer than the bound
         */
        public S7Data add(Data data) {
            int size = data.content().length() + (parts == null ? 0 : parts.size());
            if (size > maxOctets) {
                throw new MalformedMessageException("message longer than the negotiated PDU length");
            }
            if (parts == null) {
                if (data.last()) {
                    return data.content();
                }
                if (size == 0) {
                    return null; // STEP 7 sends an empty TPDU after each answer.
                }
                parts = new Writer();
            }
            parts.octets(data.content());
            if (!data.last()) {
                return null;
            }
            S7Data whole = parts.data();
            parts = null;
            return whole;
        }
    }
}
