package com.monindo.protocol.s7comm.registry;

/** The return values of S7comm-plus. */
public final class PlusCodes {

    private static final int SOURCE = 32;

    private PlusCodes() {
    }

    /**
     * The reason in a return value.
     *
     * @param returnValue the 64 bits
     * @return the signed code
     */
    public static int code(long returnValue) {
        // The object system of the CPU uses 16 bits, the other sources 32.
        return (returnValue >> SOURCE & 0xFF) == 0 ? (short) returnValue : (int) returnValue;
    }

    /**
     * The meaning of a reason.
     *
     * @param code the signed code
     * @return the meaning in a few words
     */
    public static String name(int code) {
        return switch (code) {
            case -2 -> "the variable does not accept this type of value";
            case -4 -> "not enough memory, or too many items";
            case -12 -> "no such object";
            case -17 -> "the checksum of the variable is not valid";
            case -100 -> "access denied; a password can be necessary";
            case -113 -> "too many sessions";
            case -118, 22 -> "wrong password";
            case -255 -> "no such variable";
            case -501 -> "a limit of the CPU is exceeded";
            case -520 -> "the CPU accepts TLS only";
            case 17 -> "a password is not necessary yet";
            case 19 -> "a part of the request failed";
            default -> "unknown reason";
        };
    }
}
