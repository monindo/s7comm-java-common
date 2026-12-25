package com.monindo.protocol.s7comm;

import java.io.Serial;
import java.util.List;

/**
 * The base class of the failures that come from the network or from a device. The subclasses tell the cause; the
 * <a href="package-summary.html#exceptions">package description</a> lists them with what to do.
 *
 * <p>The exceptions are unchecked. A method that returns a {@link java.util.concurrent.CompletionStage} does not
 * throw them: the stage completes exceptionally with them.
 *
 * <p>The messages never hold octets or text that a peer sent, so you can log them as they are. When a setting of the
 * library can change the outcome, the message names that setting.
 */
public class S7Exception extends RuntimeException {

    @Serial
    private static final long serialVersionUID = 1L;

    /** If the request can have reached the CPU. */
    private final Delivery delivery;
    /** What the failure is about. */
    private final FailureClass failureClass;
    /** The likely causes. */
    private final InstallerHint[] hints;

    /**
     * Creates a failure.
     *
     * @param message what failed, without peer data
     */
    public S7Exception(String message) {
        this(message, Delivery.UNKNOWN);
    }

    /**
     * Creates a failure with its cause.
     *
     * @param message what failed, without peer data
     * @param cause   the failure that caused this one, for example an {@link java.io.IOException}
     */
    public S7Exception(String message, Throwable cause) {
        super(message, cause);
        this.delivery = Delivery.UNKNOWN;
        this.failureClass = FailureClass.CONNECTION;
        this.hints = new InstallerHint[0];
    }

    /**
     * Creates a failure that knows if the request was sent.
     *
     * @param message  what failed, without peer data
     * @param delivery if the request can have reached the CPU; {@code null} is {@link Delivery#UNKNOWN}
     */
    public S7Exception(String message, Delivery delivery) {
        this(message, delivery, FailureClass.CONNECTION);
    }

    /**
     * Creates a failure of a subclass.
     *
     * @param message      what failed, without peer data
     * @param delivery     if the request can have reached the CPU; {@code null} is {@link Delivery#UNKNOWN}
     * @param failureClass what the failure is about
     * @param hints        the likely causes, the most likely first
     */
    protected S7Exception(String message, Delivery delivery, FailureClass failureClass, InstallerHint... hints) {
        super(message);
        this.delivery = delivery == null ? Delivery.UNKNOWN : delivery;
        this.failureClass = failureClass;
        this.hints = hints.clone();
    }

    /**
     * Tells if the request can have reached the CPU. For a write, it speaks of the write itself, not of a read that the
     * client did before it.
     *
     * @return {@link Delivery#NOT_SENT} only if no octet of the request was sent, by any attempt
     */
    public Delivery delivery() {
        return delivery;
    }

    /**
     * Tells what the failure is about.
     *
     * @return the class; {@link FailureClass#CONNECTION} for a failure without a subclass
     */
    public FailureClass failureClass() {
        return failureClass;
    }

    /**
     * Returns the likely causes, for the person who installs the CPU or the application. They come from the code that the
     * CPU gave: they are no proof.
     *
     * @return the causes, the most likely first; empty when the code tells nothing
     */
    public List<InstallerHint> hints() {
        return List.of(hints);
    }
}
