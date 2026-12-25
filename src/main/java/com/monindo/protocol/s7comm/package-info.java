/**
 * Addresses, data types and values of an S7 CPU, what a CPU tells about itself, and the exceptions of the S7comm
 * libraries.
 *
 * <h2>Addresses and values</h2>
 * <ul>
 * <li>{@link S7Address} names a variable of the CPU: a memory area, an octet and a data type.</li>
 * <li>{@link S7Value} holds the values of a variable, as Java types.</li>
 * <li>{@link S7Data} holds octets as they are in the memory of the CPU.</li>
 * <li>{@link Tsap} names the CPU in its rack.</li>
 * </ul>
 * {@snippet class=JavadocSnippetsTest region=addresses}
 *
 * <h2 id="exceptions">Exceptions</h2>
 * Every failure that comes from the network or from a device is an {@link S7Exception}. These exceptions are unchecked.
 * <table class="striped">
 * <caption>The exceptions and what to do</caption>
 * <thead>
 * <tr><th scope="col">Exception</th><th scope="col">Cause</th><th scope="col">What to do</th></tr>
 * </thead>
 * <tbody>
 * <tr><th scope="row">{@link S7ItemException}</th><td>The CPU refused one variable.</td>
 *     <td>Check the address, the size of the data block and its optimized access.</td></tr>
 * <tr><th scope="row">{@link TextLengthException}</th><td>The text in the CPU has another length than the address.</td>
 *     <td>Nothing was written. Use the length that the program of the CPU declares.</td></tr>
 * <tr><th scope="row">{@link S7ErrorException}</th><td>The CPU refused the whole request.</td>
 *     <td>Read the error. Check the protection settings of the CPU.</td></tr>
 * <tr><th scope="row">{@link S7PlusErrorException}</th><td>The CPU refused a request of S7comm-plus.</td>
 *     <td>Read the code. Check the protection settings of the CPU.</td></tr>
 * <tr><th scope="row">{@link S7SymbolException}</th><td>A name is not that of a variable, or the program changed.</td>
 *     <td>Check the name in the project. After a change of the program, also check the data type.</td></tr>
 * <tr><th scope="row">{@link S7CertificateException}</th><td>The certificate of the CPU is not trusted.</td>
 *     <td>Compare its SHA-256 with the project. If another one was trusted before, find out why.</td></tr>
 * <tr><th scope="row">{@link S7PasswordException}</th><td>The password is missing, wrong, or cannot be used.</td>
 *     <td>Read the reason. Do not try many passwords: a CPU can lock the access.</td></tr>
 * <tr><th scope="row">{@link ConnectionRefusedException}</th><td>The device refused the S7 connection.</td>
 *     <td>Check the rack and the slot, or the TSAPs.</td></tr>
 * <tr><th scope="row">{@link S7TimeoutException}</th><td>No answer arrived before the deadline.</td>
 *     <td>You do not know if a write was done: read the value again.</td></tr>
 * <tr><th scope="row">{@link ConnectionClosedException}</th><td>The connection ended before the answer.</td>
 *     <td>Send a read again. For a write, read the value first, then decide.</td></tr>
 * <tr><th scope="row">{@link OverloadException}</th><td>A bound of the library was reached.</td>
 *     <td>Send fewer requests at a time, or raise the bound.</td></tr>
 * <tr><th scope="row">{@link MalformedMessageException}</th><td>A message or a value does not decode.</td>
 *     <td>Check the data type of the address. Read the diagnostics.</td></tr>
 * </tbody>
 * </table>
 *
 * <p>{@link S7Exception#delivery()} tells if the request can have reached the CPU, {@link S7Exception#failureClass()}
 * what the failure is about, and {@link S7Exception#hints()} the likely causes.
 *
 * <p>A wrong use of the API throws at once, before any traffic: {@link java.lang.IllegalArgumentException} for a value
 * out of range ({@link S7AddressException}, {@link S7ValueException}), {@link java.lang.NullPointerException} for a missing value and {@link java.lang.IllegalStateException}
 * for a call at the wrong time.
 */
package com.monindo.protocol.s7comm;
