package com.monindo.protocol.s7comm.codec;

import com.monindo.protocol.s7comm.MalformedMessageException;
import com.monindo.protocol.s7comm.S7Data;

/**
 * An S7 PDU.
 *
 * @param type       one of the constants of this class
 * @param reference  the reference, 0 to 0xFFFF
 * @param error      the error class and code, 0 without error; always 0 in a job and in user data
 * @param parameters the parameters
 * @param data       the data
 */
public record Pdu(int type, int reference, int error, S7Data parameters, S7Data data) {

    /** A request. */
    public static final int JOB = 1;
    /** An answer without data. */
    public static final int ACK = 2;
    /** An answer. */
    public static final int ACK_DATA = 3;
    /** User data: requests, answers and messages of the CPU services. */
    public static final int USER_DATA = 7;

    /** Octets of the header of a job. */
    public static final int JOB_HEADER = 10;
    /** Octets of the header of an answer. */
    public static final int ACK_HEADER = 12;

    /** Setup communication. */
    public static final int SETUP = 0xF0;
    /** Read variables. */
    public static final int READ = 0x04;
    /** Write variables. */
    public static final int WRITE = 0x05;
    /** Start upload. */
    public static final int START_UPLOAD = 0x1D;
    /** Upload. */
    public static final int UPLOAD = 0x1E;
    /** End upload. */
    public static final int END_UPLOAD = 0x1F;
    /** Program invocation service. */
    public static final int PROGRAM_INVOCATION = 0x28;
    /** PLC stop. */
    public static final int STOP = 0x29;

    /**
     * A job.
     *
     * @param parameters the parameters; the first octet is the function
     * @param data       the data
     * @return the PDU, with reference 0
     */
    public static Pdu job(S7Data parameters, S7Data data) {
        return new Pdu(JOB, 0, 0, parameters, data);
    }

    /**
     * An answer to this job.
     *
     * @param error  the error word, or 0
     * @param params the parameters
     * @param body   the data
     * @return the PDU
     */
    public Pdu answer(int error, S7Data params, S7Data body) {
        return new Pdu(ACK_DATA, reference, error, params, body);
    }

    /**
     * The same PDU with a reference.
     *
     * @param newReference the reference
     * @return the PDU
     */
    public Pdu withReference(int newReference) {
        return new Pdu(type, newReference, error, parameters, data);
    }

    /** {@return the function: the first octet of the parameters, or -1 without parameters} */
    public int function() {
        return parameters.length() == 0 ? -1 : (int) parameters.unsigned(0, 1);
    }

    /** {@return the number of octets of the encoded PDU} */
    public int length() {
        return header() + parameters.length() + data.length();
    }

    private int header() {
        return type == ACK || type == ACK_DATA ? ACK_HEADER : JOB_HEADER;
    }

    /** {@return the octets of the PDU} */
    public S7Data encode() {
        Writer w = new Writer().u8(0x32).u8(type).u16(0).u16(reference).u16(parameters.length()).u16(data.length());
        if (header() == ACK_HEADER) {
            w.u16(error);
        }
        return w.octets(parameters).octets(data).data();
    }

    /**
     * Decodes a PDU.
     *
     * @param message the message
     * @return the PDU
     * @throws MalformedMessageException if the message is not an S7 PDU, or its lengths do not fit
     */
    public static Pdu decode(S7Data message) {
        Reader r = new Reader(message);
        int protocol = r.u8();
        if (protocol != 0x32) {
            throw new MalformedMessageException(protocol == 0x72 ? "S7comm-plus message (protocol 0x72)"
                    : "not an S7 message");
        }
        int type = r.u8();
        if (type < JOB || type > ACK_DATA && type != USER_DATA) {
            throw new MalformedMessageException("unknown S7 message type");
        }
        r.skip(2);
        int reference = r.u16();
        int params = r.u16();
        int data = r.u16();
        int error = type == ACK || type == ACK_DATA ? r.u16() : 0;
        if (params + data != r.remaining()) {
            throw new MalformedMessageException("the lengths of the S7 header do not fit the message");
        }
        return new Pdu(type, reference, error, r.octets(params), r.octets(data));
    }
}
