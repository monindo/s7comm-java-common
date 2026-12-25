package com.monindo.protocol.s7comm.plus;

/** The identifiers of functions, objects, classes and attributes. */
public final class Ids {

    /** Function of an answer that refuses the request. */
    public static final int ERROR = 0x04B1;
    /** Function: explore objects. */
    public static final int EXPLORE = 0x04BB;
    /** Function: create an object. */
    public static final int CREATE_OBJECT = 0x04CA;
    /** Function: delete an object. */
    public static final int DELETE_OBJECT = 0x04D4;
    /** Function: write one attribute. */
    public static final int SET_VARIABLE = 0x04F2;
    /** Function: read one attribute, a form that the client does not send. */
    public static final int GET_VARIABLE = 0x04FC;
    /** Function: read the links of an object. */
    public static final int GET_LINK = 0x0524;
    /** Function: write variables. */
    public static final int SET_MULTI = 0x0542;
    /** Function: read variables. */
    public static final int GET_MULTI = 0x054C;
    /** Function: read one attribute. */
    public static final int GET_ATTRIBUTE = 0x0586;
    /** Function: write one attribute in a session with a session key. */
    public static final int SET_ATTRIBUTE = 0x057C;
    /** Function: read the addresses of variables. */
    public static final int GET_ADDRESS = 0x0590;
    /** Function: start TLS. */
    public static final int INIT_SSL = 0x05B3;

    /** The session number of a request before the session exists. */
    public static final long NO_SESSION = 288;
    /** The object that holds the sessions. */
    public static final long SESSIONS = 285;
    /** The relation that lets the CPU choose the number of a new object. */
    public static final long NEW_OBJECT = 211;
    /** Class of a session. */
    public static final long CLASS_SESSION = 287;
    /** Class of the container of the subscriptions. */
    public static final long CLASS_SUBSCRIPTIONS = 255;
    /** Class of a subscription. */
    public static final long CLASS_SUBSCRIPTION = 1001;
    /** Class of a data block. */
    public static final long CLASS_DATA_BLOCK = 2574;
    /** Class of the container of the types. */
    public static final long CLASS_TYPES = 534;
    /** Class of a type. */
    public static final long CLASS_TYPE = 511;
    /** Class of the program. */
    public static final long CLASS_PROGRAM = 2520;

    /** The class of the execution unit of a CPU. */
    public static final long CLASS_CPU_UNIT = 0x883;
    /** Object: the program. */
    public static final long PROGRAM = 3;
    /** Object: the identification of the CPU. */
    public static final long IDENTIFICATION = 49;
    /** Object: the clock of the CPU. */
    public static final long CPU_COMMON = 50;
    /** Object: the operating state of the CPU. */
    public static final long CPU_UNIT = 52;
    /** Object: the inputs. The outputs, markers, counters and timers follow. */
    public static final long INPUTS = 80;
    /** Object: the outputs. */
    public static final long OUTPUTS = 81;
    /** Object: the markers. */
    public static final long MARKERS = 82;
    /** Object: the container of the types. */
    public static final long TYPES = 537;
    /** Object: data block 0. The number of a block is added. */
    public static final long DATA_BLOCK = 0x8A0E_0000L;
    /** The type of the inputs. */
    public static final long TYPE_INPUTS = 0x9001_0000L;
    /** The type of the outputs. */
    public static final long TYPE_OUTPUTS = 0x9002_0000L;
    /** The type of the markers. */
    public static final long TYPE_MARKERS = 0x9003_0000L;

    /** Sub-area: the values in force of a data block. */
    public static final long VALUES = 2550;
    /** Sub-area: the values in force of the other areas. */
    public static final long AREA_VALUES = 3736;
    /** The first id of octets in a standard block. The offset and the length follow. */
    public static final long OCTETS = 3;

    /** Attribute: the name of an object. */
    public static final long NAME = 233;
    /** Attribute: the number of a block. */
    public static final long BLOCK_NUMBER = 2521;
    /** Attribute: the size of a type. */
    public static final long TYPE_SIZE = 1502;
    /** Attribute: the challenge for a password. */
    public static final long CHALLENGE = 303;
    /** Attribute: the legacy answer to a challenge. */
    public static final long LEGACY_ANSWER = 304;
    /** Attribute: the version structure of a session. */
    public static final long SESSION_VERSION = 306;
    /** Structure: the version of a session. */
    public static final long VERSION_STRUCT = 314;
    /** Member of the version structure: the version of the CPU. */
    public static final long SYSTEM_VERSION = 315;
    /** Member of the version structure: the version of the project, 0 without a project. */
    public static final long PROJECT_VERSION = 316;
    /** Member of the version structure: the device text. */
    public static final long DEVICE_TEXT = 319;
    /** Attribute: the protection in force. */
    public static final long PROTECTION = 1842;
    /** Attribute: the new answer to a challenge. */
    public static final long NEW_ANSWER = 1846;
    /** Attribute of a session: the structure with the session key. */
    public static final long SECURITY = 1830;
    /** Member of that structure: the sealed key. */
    public static final long SECURITY_BOX = 1805;
    /** Attribute of a session: 5 activates a session with a session key. */
    public static final long ACTIVATION = 323;
    /** Attribute: the clock. */
    public static final long CLOCK = 2421;
    /** Attribute: identification record 0. */
    public static final long RECORD_0 = 3753;
    /** Attribute: the operating state that a client asks for. */
    public static final long STATE_REQUEST = 0x877;
    /** Attribute: the operating state. */
    public static final long STATE = 0x8BD;
    /** Structure of the operating state. */
    public static final long STATE_STRUCT = 0xD99;
    /** Member of the operating state. */
    public static final long STATE_MEMBER = 0xD9E;
    /** Attribute of a subscription: its credit. */
    public static final long CREDIT = 1053;
    /** Attribute of a subscription: its items. */
    public static final long SUBSCRIPTION_ITEMS = 1048;
    /** Attribute of a subscription: its cycle in milliseconds. */
    public static final long SUBSCRIPTION_CYCLE = 1049;

    private Ids() {
    }

    /**
     * Tells which counter numbers a request.
     *
     * @param function the function
     * @return {@code true} for the counter of the reads
     */
    public static boolean isRead(int function) {
        return switch (function) {
            case EXPLORE, GET_MULTI, GET_ATTRIBUTE, GET_VARIABLE, GET_LINK, GET_ADDRESS -> true;
            default -> false;
        };
    }
}
