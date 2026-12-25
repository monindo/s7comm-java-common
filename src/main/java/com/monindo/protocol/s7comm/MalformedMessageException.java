package com.monindo.protocol.s7comm;

import java.io.Serial;

/**
 * A message from the peer does not decode: a length, a count or a value does not follow the protocol or is over a
 * bound of the library. The library refuses the message.
 *
 * <p>This failure means that the peer does not follow the protocol, or that a value in its memory is not valid for the
 * data type of the address. {@link S7Data#unsigned(int, int)} also throws it when the data is too short for the value.
 */
public final class MalformedMessageException extends S7Exception {

    @Serial
    private static final long serialVersionUID = 1L;

    /**
     * Creates the failure of a request that is about an answer.
     *
     * @param message what is wrong, without peer data
     */
    public MalformedMessageException(String message) {
        this(message, Delivery.ANSWERED);
    }

    /**
     * Creates the failure.
     *
     * @param message  what happened, without peer data
     * @param delivery if the request can have reached the CPU
     */
    public MalformedMessageException(String message, Delivery delivery) {
        super(message, delivery, FailureClass.DATA);
    }
}
