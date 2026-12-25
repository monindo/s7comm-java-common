package com.monindo.protocol.s7comm.plus;

import com.monindo.protocol.s7comm.MalformedMessageException;
import com.monindo.protocol.s7comm.S7Data;
import com.monindo.protocol.s7comm.codec.Reader;

/** The messages that a CPU sends about the session itself. */
public final class SystemEvent {

    private static final int HEADER = 16;
    private static final long RETURN_VALUE = 40_305;

    private SystemEvent() {
    }

    /**
     * Finds the result in an event.
     *
     * @param event the data of the event
     * @return the result, or {@code null} for an event that only informs
     * @throws MalformedMessageException if the event does not decode
     */
    public static ReturnValue result(S7Data event) {
        Reader r = new Reader(event);
        r.skip(HEADER);
        if (r.remaining() < 4 || r.u32() != PlusValue.STRUCT) {
            return null;
        }
        r.u32();
        long id;
        while ((id = r.u32()) != 0) {
            r.skip(1);
            if (r.u8() != 0) {
                throw new MalformedMessageException("unknown flags in a system event");
            }
            r.skip(1);
            int type = r.u8();
            int size = switch (type) {
                case PlusValue.BOOL, PlusValue.USINT, PlusValue.SINT, PlusValue.BYTE -> 1;
                case PlusValue.UINT, PlusValue.INT, PlusValue.WORD -> 2;
                case PlusValue.UDINT, PlusValue.DINT, PlusValue.DWORD, PlusValue.REAL, PlusValue.RID, PlusValue.AID -> 4;
                case PlusValue.ULINT, PlusValue.LINT, PlusValue.LWORD, PlusValue.LREAL, PlusValue.TIMESTAMP,
                        PlusValue.TIMESPAN -> 8;
                default -> throw new MalformedMessageException("unknown type in a system event");
            };
            if (id == RETURN_VALUE && size == 8) {
                return new ReturnValue(r.u32() << 32 | r.u32());
            }
            r.skip(size);
        }
        throw new MalformedMessageException("system event without a result");
    }
}
