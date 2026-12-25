/**
 * The types that the S7comm client and the S7comm server share: addresses, data types, values, what a CPU tells about
 * itself, the exceptions and the diagnostics.
 *
 * <p>You do not add this module yourself. The client module ({@code com.monindo.protocol.s7comm.client}) and the server
 * module ({@code com.monindo.protocol.s7comm.server}) require it transitively.
 *
 * <p>The packages that this page does not list are internal. The module exports them to the client and server modules
 * only, and a release can change them without notice.
 *
 * <h2>Rules for all types</h2>
 * <ul>
 * <li>The value types are immutable. You can share them between threads.</li>
 * <li>Constructors and factories check their arguments. A value outside its range causes an
 *     {@link java.lang.IllegalArgumentException}.</li>
 * <li>Do not give {@code null} as an argument, unless the method says that it accepts it.</li>
 * <li>Exception messages and diagnostic details never contain octets that a peer sent. You can log them.</li>
 * </ul>
 *
 * <p>S7comm does not authenticate the devices or the messages. Use these libraries on a network that only trusted
 * devices can reach.
 */
@SuppressWarnings("module") // the qualified targets are built after this module
module com.monindo.protocol.s7comm.common {
    exports com.monindo.protocol.s7comm;
    exports com.monindo.protocol.s7comm.diagnostics;

    exports com.monindo.protocol.s7comm.codec to com.monindo.protocol.s7comm.client, com.monindo.protocol.s7comm.server;
    exports com.monindo.protocol.s7comm.plus to com.monindo.protocol.s7comm.client, com.monindo.protocol.s7comm.server;
    exports com.monindo.protocol.s7comm.registry to com.monindo.protocol.s7comm.client,
            com.monindo.protocol.s7comm.server;
    exports com.monindo.protocol.s7comm.support to com.monindo.protocol.s7comm.client,
            com.monindo.protocol.s7comm.server;
    exports com.monindo.protocol.s7comm.transport to com.monindo.protocol.s7comm.client,
            com.monindo.protocol.s7comm.server;
}
