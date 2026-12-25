package com.monindo.protocol.s7comm;

/**
 * What a failure is about, so that an application can decide without reading a message.
 * {@link S7Exception#failureClass()} gives it.
 */
public enum FailureClass {
    /** The network or the CPU does not answer: a time-out, or a connection that did not open or that ended. */
    LINK,
    /** The CPU answers, but the settings of the connection are wrong: the rack, the slot, the TSAPs or the security. */
    CONNECTION,
    /** The CPU does not permit the access: its protection, PUT/GET, a password or a protected data block. */
    ACCESS,
    /** The address does not go with the program of the CPU. */
    ADDRESS,
    /** The octets are not a value of the data type, or a message does not follow the protocol. */
    DATA,
    /** A bound of the library was reached. The message names it. */
    BOUND,
    /** The CPU does not have the service, or cannot do it now. */
    SERVICE
}
