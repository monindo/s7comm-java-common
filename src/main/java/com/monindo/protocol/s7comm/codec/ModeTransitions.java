package com.monindo.protocol.s7comm.codec;

import com.monindo.protocol.s7comm.CpuState;
import com.monindo.protocol.s7comm.MalformedMessageException;
import com.monindo.protocol.s7comm.S7Data;

/**
 * The message that a CPU sends when its operating state changes. Its codes are not those of the status lists: here 0 is
 * STOP and 2 is RUN.
 */
public final class ModeTransitions {

    private static final int STATE = 6;
    private static final int LENGTH = 8;

    private ModeTransitions() {
    }

    /**
     * Makes the message.
     *
     * @param state the new state
     * @return the PDU
     * @throws IllegalArgumentException if no message has this state
     */
    public static Pdu encode(CpuState state) {
        int code = switch (state) {
            case STOP -> 0;
            case STARTUP -> 1;
            case RUN -> 2;
            case HOLD -> 4;
            case DEFECTIVE, UNKNOWN -> throw new IllegalArgumentException("a CPU does not announce the state " + state);
        };
        return new Pdu(Pdu.USER_DATA, 0, 0, new Writer().u8(1).u8(0).u8(0x10).u8(0x10).u16(0).u8(code).u8(0).data(),
                S7Data.empty());
    }

    /**
     * Reads the message.
     *
     * @param pdu a PDU that {@link UserData#isModeTransition} accepts
     * @return the new state; {@link CpuState#UNKNOWN} for a code that has no state here, for example those of a redundant
     *         system that couples its CPUs
     * @throws MalformedMessageException if the parameters are too short
     */
    public static CpuState decode(Pdu pdu) {
        if (pdu.parameters().length() < LENGTH) {
            throw new MalformedMessageException("a mode transition of a wrong length");
        }
        return switch ((int) pdu.parameters().unsigned(STATE, 1)) {
            case 0 -> CpuState.STOP;
            case 1, 3, 6 -> CpuState.STARTUP;
            case 2, 9 -> CpuState.RUN;
            case 4 -> CpuState.HOLD;
            default -> CpuState.UNKNOWN;
        };
    }
}
