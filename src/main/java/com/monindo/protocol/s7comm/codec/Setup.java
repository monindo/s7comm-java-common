package com.monindo.protocol.s7comm.codec;

import com.monindo.protocol.s7comm.MalformedMessageException;
import com.monindo.protocol.s7comm.S7Data;

/**
 * The parameters of setup communication, in the job and in the answer.
 *
 * @param calling   the parallel jobs of the client
 * @param called    the parallel jobs of the server
 * @param pduLength the PDU length
 */
public record Setup(int calling, int called, int pduLength) {

    /** {@return the parameters} */
    public S7Data encode() {
        return new Writer().u8(Pdu.SETUP).u8(0).u16(calling).u16(called).u16(pduLength).data();
    }

    /**
     * Decodes the parameters.
     *
     * @param parameters the parameters of the PDU
     * @return the values
     * @throws MalformedMessageException if they are not those of setup communication
     */
    public static Setup decode(S7Data parameters) {
        Reader r = new Reader(parameters);
        if (r.u8() != Pdu.SETUP || parameters.length() != 8) {
            throw new MalformedMessageException("not a setup communication");
        }
        r.skip(1);
        return new Setup(r.u16(), r.u16(), r.u16());
    }
}
