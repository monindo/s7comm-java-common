package com.monindo.protocol.s7comm;

import java.io.Serial;

/**
 * No answer arrived before the deadline of the request. The request timeout of the client limits sets the deadline.
 *
 * <p>The request can still have reached the device, and the device can have done it. After a write that times out,
 * read the value again before you decide what to do. The client never sends a write again by itself.
 */
public final class S7TimeoutException extends S7Exception {

    @Serial
    private static final long serialVersionUID = 1L;

    /**
     * Creates the failure of a request that can have reached the CPU.
     *
     * @param message what happened, without peer data
     */
    public S7TimeoutException(String message) {
        this(message, Delivery.UNKNOWN);
    }

    /**
     * Creates the failure.
     *
     * @param message  what happened, without peer data
     * @param delivery if the request can have reached the CPU
     */
    public S7TimeoutException(String message, Delivery delivery) {
        super(message, delivery, FailureClass.LINK);
    }
}
