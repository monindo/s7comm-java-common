package com.monindo.protocol.s7comm;

import java.io.Serial;

/**
 * The connection ended before the request completed: the peer closed the TCP connection, the network failed, the
 * connection could not open, or the application closed the client or the server.
 *
 * <p>A request that was already sent can have reached the device. The client can send a read again by itself (see
 * the retries of the client builder). It never sends a write again: read the value first, then decide.
 */
public final class ConnectionClosedException extends S7Exception {

    @Serial
    private static final long serialVersionUID = 1L;

    /**
     * Creates the failure of a request that can have reached the CPU.
     *
     * @param message what happened, without peer data
     */
    public ConnectionClosedException(String message) {
        this(message, Delivery.UNKNOWN);
    }

    /**
     * Creates the failure.
     *
     * @param message  what happened, without peer data
     * @param delivery if the request can have reached the CPU
     */
    public ConnectionClosedException(String message, Delivery delivery) {
        super(message, delivery, FailureClass.LINK);
    }

    /**
     * Creates the failure of a request that was not sent, because an earlier attempt to connect failed.
     *
     * @param message what happened, without peer data
     * @param earlier the failure of this attempt; it gives the class and the hints, and is the cause
     */
    public ConnectionClosedException(String message, S7Exception earlier) {
        super(message, Delivery.NOT_SENT, earlier.failureClass(), earlier.hints().toArray(InstallerHint[]::new));
        initCause(earlier);
    }
}
