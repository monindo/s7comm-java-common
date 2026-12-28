package com.monindo.protocol.s7comm.codec;

import com.monindo.protocol.s7comm.MalformedMessageException;
import com.monindo.protocol.s7comm.ReturnCode;
import com.monindo.protocol.s7comm.S7Data;

/**
 * A user-data message: a request, an answer or a message of a CPU service.
 *
 * @param kind        {@link #INDICATION}, {@link #REQUEST} or {@link #ANSWER}
 * @param group       the function group
 * @param subfunction the subfunction
 * @param sequence    the sequence number
 * @param unit        the data unit reference
 * @param more        {@code true} if more parts follow
 * @param error       the error word, or 0
 * @param code        the return code of the data item
 * @param data        the data
 */
public record UserData(int kind, int group, int subfunction, int sequence, int unit, boolean more, int error,
        ReturnCode code, S7Data data) {

    /** A message that nobody asked for. */
    public static final int INDICATION = 0;
    /** A request. */
    public static final int REQUEST = 4;
    /** An answer. */
    public static final int ANSWER = 8;

    /** Function group: blocks. */
    public static final int BLOCKS = 3;
    /** Function group: CPU functions. */
    public static final int CPU = 4;
    /** Function group: security. */
    public static final int SECURITY = 5;
    /** Function group: clock. */
    public static final int CLOCK = 7;

    /** Octets of an answer before its data. */
    public static final int ANSWER_OVERHEAD = Pdu.JOB_HEADER + 12 + DataItem.HEADER;

    /**
     * A first request.
     *
     * @param group       the function group
     * @param subfunction the subfunction
     * @param data        the data, or empty
     * @return the message
     */
    public static UserData request(int group, int subfunction, S7Data data) {
        return new UserData(REQUEST, group, subfunction, 0, 0, false, 0,
                data.length() == 0 ? ReturnCode.NOT_FOUND : ReturnCode.SUCCESS, data);
    }

    /**
     * The request for the next part of this answer. Its parameters have the long form, whatever the sequence number of
     * the answer is: only that form asks for a next part.
     *
     * @param reference the reference
     * @return the PDU of the request
     */
    public Pdu next(int reference) {
        return new UserData(REQUEST, group, subfunction, sequence, 0, false, 0, ReturnCode.NOT_FOUND, S7Data.empty())
                .pdu(reference, false);
    }

    /**
     * An answer to this request.
     *
     * @param seq       the sequence number
     * @param part      the data
     * @param moreParts {@code true} if more parts follow
     * @return the message
     */
    public UserData answer(int seq, S7Data part, boolean moreParts) {
        return new UserData(ANSWER, group, subfunction, seq, moreParts ? 1 : 0, moreParts, 0,
                part.length() == 0 ? ReturnCode.NOT_FOUND : ReturnCode.SUCCESS, part);
    }

    /**
     * A later message of a subscription.
     *
     * @param id          the identifier of the subscription
     * @param subfunction the subfunction of the request that gave the addresses
     * @param values      the data
     * @return the message
     */
    public static UserData indication(int id, int subfunction, S7Data values) {
        return new UserData(INDICATION, Cyclic.GROUP, subfunction, id, 0, false, 0, ReturnCode.SUCCESS, values);
    }

    /**
     * A refusal of this request.
     *
     * @param errorWord the error
     * @return the message
     */
    public UserData refuse(int errorWord) {
        return new UserData(ANSWER, group, subfunction, sequence, 0, false, errorWord, ReturnCode.NOT_FOUND,
                S7Data.empty());
    }

    /**
     * The PDU of the message.
     *
     * @param reference the reference
     * @return the PDU
     */
    public Pdu pdu(int reference) {
        // A first request has the short form: it follows no answer.
        return pdu(reference, kind == REQUEST && sequence == 0);
    }

    private Pdu pdu(int reference, boolean brief) {
        Writer p = new Writer().u8(0).u8(1).u8(0x12).u8(brief ? 4 : 8).u8(brief ? 0x11 : 0x12).u8(kind << 4 | group)
                .u8(subfunction).u8(sequence);
        if (!brief) {
            p.u8(unit).u8(more ? 1 : 0).u16(error);
        }
        Writer d = new Writer();
        new DataItem(code, data.length() == 0 ? 0 : DataItem.OCTET_STRING, data).encode(d, true);
        return new Pdu(Pdu.USER_DATA, reference, 0, p.data(), d.data());
    }

    /**
     * Tells whether a user-data PDU is a mode transition: a message of another form, which a CPU sends when its state
     * changes.
     *
     * @param pdu the PDU
     * @return {@code true} for a mode transition
     */
    public static boolean isModeTransition(Pdu pdu) {
        return pdu.type() == Pdu.USER_DATA && pdu.function() == 1;
    }

    /**
     * Decodes a user-data PDU.
     *
     * @param pdu the PDU
     * @return the message
     * @throws MalformedMessageException if the parameters or the data do not fit
     */
    public static UserData decode(Pdu pdu) {
        Reader p = new Reader(pdu.parameters());
        int head = (int) p.number(3);
        int length = p.u8();
        if (pdu.type() != Pdu.USER_DATA || head != 0x000112 || length != p.remaining() || length != 4 && length != 8) {
            throw new MalformedMessageException("wrong user-data parameters");
        }
        p.skip(1);
        int kind = p.u8();
        int sub = p.u8();
        int seq = p.u8();
        int unit = length == 8 ? p.u8() : 0;
        boolean more = length == 8 && p.u8() != 0;
        int error = length == 8 ? p.u16() : 0;
        DataItem item = new DataItem(ReturnCode.NOT_FOUND, 0, S7Data.empty());
        if (pdu.data().length() > 0) {
            Reader d = new Reader(pdu.data());
            item = DataItem.decode(d, true);
            if (d.remaining() > 0) {
                throw new MalformedMessageException("octets after the user data");
            }
        }
        return new UserData(kind >> 4, kind & 0xF, sub, seq, unit, more, error, item.code(), item.data());
    }
}
