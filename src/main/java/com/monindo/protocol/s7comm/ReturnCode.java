package com.monindo.protocol.s7comm;

import com.monindo.protocol.s7comm.registry.CodeNames;

/**
 * The result that the CPU gives for one variable of a request.
 *
 * @param code the code, 0 to 255
 */
public record ReturnCode(int code) {

    /** The request succeeded. */
    public static final ReturnCode SUCCESS = new ReturnCode(0xFF);
    /** A hardware fault. */
    public static final ReturnCode HARDWARE_FAULT = new ReturnCode(0x01);
    /** The access is not allowed, for example a write to a protected data block or to a timer. */
    public static final ReturnCode ACCESS_DENIED = new ReturnCode(0x03);
    /** The address is not valid, for example after the end of the data block. */
    public static final ReturnCode INVALID_ADDRESS = new ReturnCode(0x05);
    /** The CPU does not support the data type. */
    public static final ReturnCode TYPE_NOT_SUPPORTED = new ReturnCode(0x06);
    /** The data type or the length does not go with the address. */
    public static final ReturnCode TYPE_INCONSISTENT = new ReturnCode(0x07);
    /** The object does not exist, for example a data block that is not loaded. */
    public static final ReturnCode NOT_FOUND = new ReturnCode(0x0A);

    /**
     * Checks the code.
     *
     * @throws IllegalArgumentException if the code is not 0 to 255
     */
    public ReturnCode {
        if (code < 0 || code > 0xFF) {
            throw new IllegalArgumentException("the return code must be 0 to 255");
        }
    }

    /**
     * Tells whether the request succeeded.
     *
     * @return {@code true} for the code 0xFF
     */
    public boolean success() {
        return code == 0xFF;
    }

    /**
     * Returns the code in hexadecimal and its meaning.
     *
     * @return the text, for example {@code 0x05 (invalid address)}
     */
    @Override
    public String toString() {
        return String.format("0x%02X (%s)", code, CodeNames.returnCode(code));
    }
}
