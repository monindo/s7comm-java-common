package com.monindo.protocol.s7comm;

/**
 * The kind of connection that a client asks for. A CPU keeps a number of connections for each kind. The CPU settings of
 * STEP 7 show these numbers.
 */
public enum ConnectionType {
    /** A programming device. Most CPUs always keep one connection free for it. */
    PG(1),
    /** An operator panel. */
    OP(2),
    /** Another S7 partner. */
    BASIC(3);

    private final int code;

    ConnectionType(int code) {
        this.code = code;
    }

    /**
     * Returns the first octet of the called TSAP.
     *
     * @return the code
     */
    public int code() {
        return code;
    }
}
