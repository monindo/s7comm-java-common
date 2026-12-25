package com.monindo.protocol.s7comm.registry;

import java.util.Map;

/** The names of the codes of the protocol. An unknown code keeps its number. */
public final class CodeNames {

    private static final Map<Integer, String> RETURN_CODES = Map.ofEntries(
            Map.entry(0x00, "reserved; the value in a request"),
            Map.entry(0x01, "hardware fault"),
            Map.entry(0x03, "access to the object is not allowed"),
            Map.entry(0x05, "invalid address"),
            Map.entry(0x06, "data type not supported"),
            Map.entry(0x07, "data type or length not consistent"),
            Map.entry(0x0A, "object does not exist, or no data"),
            Map.entry(0xFF, "success"));

    private static final Map<Integer, String> ERRORS = Map.ofEntries(
            Map.entry(0x8001, "the block state does not allow the service"),
            Map.entry(0x8100, "service unknown to the module"),
            Map.entry(0x8104, "service not available on the module, or not enabled"),
            Map.entry(0x8301, "not enough memory"),
            Map.entry(0x8302, "not enough resources"),
            Map.entry(0x8304, "no further upload at the same time"),
            Map.entry(0x8305, "function not available"),
            Map.entry(0x8401, "wrong sequence of services"),
            Map.entry(0x8402, "the state of the object does not allow the service"),
            Map.entry(0x8404, "the function cannot be performed"),
            Map.entry(0x8500, "wrong frame or PDU size"),
            Map.entry(0x8701, "wrong address or length"),
            Map.entry(0x8702, "service not supported"),
            Map.entry(0x8703, "access refused"),
            Map.entry(0x8704, "object damaged"),
            Map.entry(0xD0A1, "not allowed at the present protection level"),
            Map.entry(0xD201, "syntax error in a block name"),
            Map.entry(0xD202, "syntax error in the parameters"),
            Map.entry(0xD209, "block not found"),
            Map.entry(0xD20C, "block cannot be copied"),
            Map.entry(0xD20E, "no further block"),
            Map.entry(0xD210, "invalid block number"),
            Map.entry(0xD240, "coordination rules violated"),
            Map.entry(0xD241, "not allowed at the present protection level"),
            Map.entry(0xD401, "information function not available"),
            Map.entry(0xD402, "information function not available"),
            Map.entry(0xD403, "already logged on or off"),
            Map.entry(0xD404, "too many users of the diagnosis"),
            Map.entry(0xD405, "service not supported, or syntax error"),
            Map.entry(0xD406, "information not available now"),
            Map.entry(0xD601, "syntax error in the parameters"),
            Map.entry(0xD602, "wrong password"),
            Map.entry(0xD603, "access already given"),
            Map.entry(0xD604, "access already enabled"),
            Map.entry(0xD605, "no password is set"),
            Map.entry(0xD801, "a variable address is not valid"),
            Map.entry(0xD802, "the job does not exist"),
            Map.entry(0xD803, "wrong job state"),
            Map.entry(0xD804, "cycle time not allowed"),
            Map.entry(0xD805, "no further cyclic job"),
            Map.entry(0xD806, "the job state does not allow the function"),
            Map.entry(0xD807, "stopped by overload: the read takes longer than the cycle"),
            Map.entry(0xDC01, "date or time not valid"));

    private static final Map<Integer, String> DISCONNECTS = Map.ofEntries(
            Map.entry(0x00, "not specified"),
            Map.entry(0x01, "congestion at the TSAP"),
            Map.entry(0x02, "no session entity at the TSAP"),
            Map.entry(0x03, "address unknown"),
            Map.entry(0x80, "normal end"),
            Map.entry(0x81, "congestion"),
            Map.entry(0x82, "negotiation failed"),
            Map.entry(0x83, "source reference used twice"),
            Map.entry(0x84, "references do not match"),
            Map.entry(0x85, "protocol error"),
            Map.entry(0x87, "reference overflow"),
            Map.entry(0x88, "refused on this network connection"),
            Map.entry(0x8A, "wrong header length"));

    private static final Map<Integer, String> LANGUAGES = Map.ofEntries(
            Map.entry(0x00, "not defined"),
            Map.entry(0x01, "STL"),
            Map.entry(0x02, "LAD"),
            Map.entry(0x03, "FBD"),
            Map.entry(0x04, "SCL"),
            Map.entry(0x05, "DB"),
            Map.entry(0x06, "GRAPH"),
            Map.entry(0x07, "SDB"),
            Map.entry(0x08, "DB of the CPU"),
            Map.entry(0x11, "SDB after a memory reset"),
            Map.entry(0x12, "SDB of the routing"),
            Map.entry(0x29, "protected"));

    private CodeNames() {
    }

    private static String name(Map<Integer, String> names, int code) {
        return names.getOrDefault(code, "code " + code);
    }

    /**
     * The name of an item return code.
     *
     * @param code the code
     * @return the name
     */
    public static String returnCode(int code) {
        return name(RETURN_CODES, code);
    }

    /**
     * The name of an error word: the class and code of the header, or the error of a user-data answer.
     *
     * @param error the error word
     * @return the name
     */
    public static String error(int error) {
        return name(ERRORS, error);
    }

    /**
     * The name of the reason of a disconnect request.
     *
     * @param reason the reason octet
     * @return the name
     */
    public static String disconnect(int reason) {
        return name(DISCONNECTS, reason);
    }

    /**
     * The name of a block language.
     *
     * @param code the code
     * @return the name
     */
    public static String language(int code) {
        return name(LANGUAGES, code);
    }
}
