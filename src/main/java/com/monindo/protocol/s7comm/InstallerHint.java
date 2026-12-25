package com.monindo.protocol.s7comm;

/**
 * A likely cause of a failure, for the person who installs the CPU or the application.
 * {@link S7Exception#hints()} gives them. An application can show each one in the language of its user.
 */
public enum InstallerHint {
    /**
     * An S7-1200 or S7-1500 does not permit PUT/GET communication. Permit it in the protection settings of the CPU.
     */
    PUT_GET_OFF,
    /** The data block has optimized access, so it has no addresses. Turn the optimized access of the block off. */
    OPTIMIZED_BLOCK,
    /** The block is not in the CPU. Check its number, and that the program was loaded. */
    BLOCK_MISSING,
    /** The address is after the end of the data block or of the area. Check the offset and the size. */
    OFFSET_PAST_END,
    /** The program or the CPU protects the variable against writes. */
    WRITE_PROTECTED,
    /** The rack, the slot or the TSAP is not that of the CPU. */
    WRONG_RACK_OR_SLOT,
    /** All connections of the CPU are in use. Close another client, or reserve more connections in the CPU. */
    NO_FREE_CONNECTION,
    /** The protection level of the CPU refuses the service without a password. */
    PROTECTION_LEVEL,
    /** The password is not that of the CPU. */
    WRONG_PASSWORD,
    /** The length of the text in the address is not the length that the program declares. */
    WRONG_TEXT_LENGTH,
    /** The CPU needs a password, and the client has none. */
    PASSWORD_MISSING,
    /** Nobody confirmed the certificate of the CPU. Compare it with the project of the CPU. */
    CERTIFICATE_NOT_TRUSTED,
    /** The firmware of the CPU needs a newer Java for the password. Use Java 25 or later. */
    JAVA_TOO_OLD,
    /** The program of the CPU was changed. Check the names and the data types in the application. */
    PROGRAM_CHANGED
}
