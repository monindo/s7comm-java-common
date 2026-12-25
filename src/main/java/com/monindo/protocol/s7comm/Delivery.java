package com.monindo.protocol.s7comm;

/**
 * Tells if a request that failed can have reached the CPU. After a failed write, it tells an operator if the command can
 * have been done.
 *
 * <p>{@link S7Exception#delivery()} gives it. {@link #NOT_SENT} is a promise. When there is any doubt, the value is
 * {@link #UNKNOWN}.
 */
public enum Delivery {
    /** No octet of the request left this library: the CPU did not get it. It is safe to send the request again. */
    NOT_SENT,
    /**
     * The request was sent, or its send started, and no answer tells what happened. The CPU can have done it or not. Read
     * the value to know.
     */
    UNKNOWN,
    /** The CPU answered the request. The failure is about this answer: a refusal, or an answer that is not correct. */
    ANSWERED
}
