package com.monindo.protocol.s7comm.diagnostics;

import java.util.Objects;

/**
 * One diagnostic event of the client or of the server. The
 * <a href="package-summary.html">package description</a> tells how to receive the events.
 *
 * <p>The fields are safe to log: the library bounds their length and escapes the characters that are not printable
 * ASCII. The detail never holds a full message from the network.
 *
 * @param type   what happened
 * @param peer   the address and port of the peer as text, or empty when the event has no peer
 * @param detail a short explanation, or empty. When a setting of the library can change the outcome, the detail
 *               names it.
 */
public record DiagnosticEvent(Type type, String peer, String detail) {

    /**
     * The kinds of events. {@link Statistics} has one counter for each kind. The kinds whose name starts with
     * {@code SECURITY_} report traffic that the library refused, dropped or did not expect.
     */
    public enum Type {
        /** A request was sent or received. */
        REQUEST,
        /** A request succeeded. */
        SUCCESS,
        /** A request failed. */
        FAILURE,
        /** A request passed its deadline. */
        TIMEOUT,
        /** A request was sent again. */
        RETRY,
        /** An S7 connection opened. */
        CONNECTION_OPENED,
        /** An S7 connection closed. */
        CONNECTION_CLOSED,
        /** A socket failed. */
        NETWORK_ERROR,
        /** A message that does not decode was dropped or refused. */
        SECURITY_MALFORMED,
        /** A reply that matches no request was dropped, for example a late reply after a timeout. */
        SECURITY_UNMATCHED,
        /** A bound was reached. */
        SECURITY_OVERLOAD,
        /** A service that changes the state of the device was refused, for example by the access policy. */
        SECURITY_REFUSED,
        /** A message with unexpected but tolerated content, for example an alarm that nobody asked for. */
        SECURITY_UNEXPECTED,
        /** A listener or handler of the application threw an exception. */
        HANDLER_ERROR
    }

    /**
     * Checks the fields.
     *
     * @throws NullPointerException if a field is {@code null}
     */
    public DiagnosticEvent {
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(peer, "peer");
        Objects.requireNonNull(detail, "detail");
    }
}
