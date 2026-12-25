package com.monindo.protocol.s7comm.plus;

import com.monindo.protocol.s7comm.MalformedMessageException;
import com.monindo.protocol.s7comm.S7Data;
import com.monindo.protocol.s7comm.codec.Reader;
import com.monindo.protocol.s7comm.codec.Writer;

/**
 * A request, an answer or a notification.
 *
 * @param kind     {@link #REQUEST}, {@link #ANSWER} or {@link #NOTIFICATION}
 * @param function the function, 0 for a notification
 * @param sequence the sequence number, 0 for a notification
 * @param session  the session of a request, or the object of a notification
 * @param flags    the flags, 0 for a notification
 * @param body     what follows
 */
public record PlusMessage(int kind, int function, int sequence, long session, int flags, S7Data body) {

    /** Kind: a request. */
    public static final int REQUEST = 0x31;
    /** Kind: an answer. */
    public static final int ANSWER = 0x32;
    /** Kind: a notification. */
    public static final int NOTIFICATION = 0x33;
    /** Kind: an answer of some older firmware. */
    private static final int OLD_ANSWER = 0x02;

    /** Flags of the first request. */
    public static final int FLAGS_FIRST = 0x30;
    /** Flags of the creation of a session. */
    public static final int FLAGS_CREATE = 0x36;
    /** Flags of a request. */
    public static final int FLAGS = 0x34;
    /** Flags of a request without an answer. */
    public static final int FLAGS_SILENT = 0x74;
    private static final int NO_ANSWER = 0x40;

    /**
     * An answer to this request.
     *
     * @param content its body
     * @return the answer
     */
    public PlusMessage answer(S7Data content) {
        return new PlusMessage(ANSWER, function, sequence, 0, 0, content);
    }

    /** {@return {@code true} if the request wants no answer} */
    public boolean silent() {
        return (flags & NO_ANSWER) != 0;
    }

    /** {@return the octets of a request or an answer} */
    public S7Data encode() {
        Writer w = new Writer().u8(kind).u16(0).u16(function).u16(0).u16(sequence);
        if (kind == REQUEST) {
            w.u32(session);
        }
        return w.u8(flags).octets(body).data();
    }

    /**
     * Reads a message.
     *
     * @param data the data of its frames
     * @return the message
     * @throws MalformedMessageException if it has no known kind
     */
    public static PlusMessage decode(S7Data data) {
        Reader r = new Reader(data);
        int kind = r.u8();
        if (kind == NOTIFICATION) {
            return new PlusMessage(kind, 0, 0, r.u32(), 0, r.rest());
        }
        if (kind != REQUEST && kind != ANSWER && kind != OLD_ANSWER) {
            throw new MalformedMessageException("unknown kind of message");
        }
        r.skip(2);
        int function = r.u16();
        r.skip(2);
        int sequence = r.u16();
        long session = kind == REQUEST ? r.u32() : 0;
        return new PlusMessage(kind == REQUEST ? REQUEST : ANSWER, function, sequence, session, r.u8(), r.rest());
    }
}
