package com.monindo.protocol.s7comm.plus;

import com.monindo.protocol.s7comm.S7PlusErrorException;
import com.monindo.protocol.s7comm.registry.PlusCodes;

/**
 * The result of a request.
 *
 * @param bits the 64 bits
 */
public record ReturnValue(long bits) {

    private static final int INVALID_CHECKSUM = -17;
    private static final int ACCESS_DENIED = -100;

    /** The bits of an answer whose items failed in part. */
    public static final long SOME_FAILED = 0x2027_8000_009A_0013L;
    /** The bits of a refusal: no such object. */
    public static final long NO_OBJECT = 0x8020_AB00_1992_FFF4L;
    /** The bits of a refusal: access denied. */
    public static final long DENIED = 0x8020_AB00_1992_FF9CL;
    /** The bits of a refusal: no such variable. */
    public static final long NO_VARIABLE = 0x8020_AB00_1992_FF01L;
    /** The bits of a refusal: wrong type of value. */
    public static final long WRONG_TYPE = 0x8020_AB00_1992_FFFEL;
    /** The bits of a refusal: invalid checksum. */
    public static final long WRONG_CHECK = 0x8020_AB00_1992_FFEFL;
    /** The bits of a refusal: too many sessions. */
    public static final long TOO_MANY = 0x8020_AB00_1992_FF8FL;
    /** The bits of a refusal of a password. */
    public static final long WRONG_PASSWORD = 0x8020_AB00_1992_FF8AL;

    /** {@return {@code true} if the request failed} */
    public boolean failed() {
        return bits < 0;
    }

    /** {@return {@code true} if the CPU tells that the checksum of an item is wrong} */
    public boolean isInvalidChecksum() {
        return code() == INVALID_CHECKSUM;
    }

    /**
     * Tells whether the error of an item with a checksum can come from a change of the program. CPUs have no error that means
     * only this.
     *
     * @return {@code false} if the error has another reason for certain
     */
    public boolean canBeChecksum() {
        return code() != ACCESS_DENIED;
    }

    /** {@return the signed code} */
    public int code() {
        return PlusCodes.code(bits);
    }

    /**
     * Refuses a failure.
     *
     * @param what what was asked, for the message
     * @throws S7PlusErrorException if the request failed
     */
    public void check(String what) {
        if (failed()) {
            throw new S7PlusErrorException(what, bits);
        }
    }
}
