package com.monindo.protocol.s7comm.plus;

import com.monindo.protocol.s7comm.MalformedMessageException;
import com.monindo.protocol.s7comm.S7Address;
import com.monindo.protocol.s7comm.S7Area;
import com.monindo.protocol.s7comm.S7Data;
import com.monindo.protocol.s7comm.S7Type;
import com.monindo.protocol.s7comm.S7Value;
import com.monindo.protocol.s7comm.codec.Reader;
import com.monindo.protocol.s7comm.codec.Values;
import com.monindo.protocol.s7comm.codec.Writer;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** The data types of the members, and their values. */
public final class PlusTypes {

    /** Code of a bit. */
    public static final int BOOL = 1;
    /** Code of a bit that takes one octet, in an optimized block. */
    public static final int BOOL_OCTET = 40;
    /** Code of a structure. */
    public static final int STRUCT = 17;

    private static final Map<Integer, S7Type> TYPES = Map.ofEntries(Map.entry(BOOL, S7Type.BOOL), Map.entry(2, S7Type.BYTE),
            Map.entry(3, S7Type.CHAR), Map.entry(4, S7Type.WORD), Map.entry(5, S7Type.INT), Map.entry(6, S7Type.DWORD),
            Map.entry(7, S7Type.DINT), Map.entry(8, S7Type.REAL), Map.entry(9, S7Type.DATE),
            Map.entry(10, S7Type.TIME_OF_DAY), Map.entry(11, S7Type.TIME), Map.entry(12, S7Type.S5TIME),
            Map.entry(14, S7Type.DATE_AND_TIME), Map.entry(19, S7Type.STRING), Map.entry(BOOL_OCTET, S7Type.BOOL),
            Map.entry(48, S7Type.LREAL), Map.entry(49, S7Type.ULINT), Map.entry(50, S7Type.LINT),
            Map.entry(51, S7Type.LWORD), Map.entry(52, S7Type.USINT), Map.entry(53, S7Type.UINT),
            Map.entry(54, S7Type.UDINT), Map.entry(55, S7Type.SINT), Map.entry(61, S7Type.WCHAR),
            Map.entry(62, S7Type.WSTRING), Map.entry(64, S7Type.LTIME), Map.entry(65, S7Type.LTIME_OF_DAY),
            Map.entry(66, S7Type.LDT), Map.entry(128, S7Type.DWORD), Map.entry(129, S7Type.DWORD),
            Map.entry(130, S7Type.DWORD), Map.entry(134, S7Type.DWORD), Map.entry(168, S7Type.WORD),
            Map.entry(169, S7Type.WORD), Map.entry(170, S7Type.WORD), Map.entry(171, S7Type.DWORD),
            Map.entry(173, S7Type.UINT), Map.entry(174, S7Type.UINT), Map.entry(175, S7Type.UINT),
            Map.entry(192, S7Type.INT), Map.entry(193, S7Type.INT), Map.entry(195, S7Type.INT),
            Map.entry(196, S7Type.INT), Map.entry(197, S7Type.INT), Map.entry(200, S7Type.BYTE),
            Map.entry(201, S7Type.UDINT), Map.entry(208, S7Type.UINT), Map.entry(209, S7Type.UINT),
            Map.entry(210, S7Type.UINT));

    private PlusTypes() {
    }

    /**
     * The type of the values of a member.
     *
     * @param code the code of the data type
     * @return the type, or {@code null} for a structure and for a type without values here
     */
    public static S7Type of(int code) {
        if (code >= 144 && code <= 156) {
            return S7Type.WORD; // Hardware identifiers.
        }
        if (code >= 160 && code <= 164) {
            return S7Type.INT; // Numbers of organization blocks.
        }
        return TYPES.get(code);
    }

    /**
     * The code of a type, for a member that a server describes.
     *
     * @param type the type
     * @return the code
     * @throws IllegalArgumentException if a member cannot have the type
     */
    public static int code(S7Type type) {
        return TYPES.entrySet().stream().filter(e -> e.getValue() == type && e.getKey() < 128).mapToInt(Map.Entry::getKey)
                .min().orElseThrow(() -> new IllegalArgumentException("a variable cannot be a " + type));
    }

    /**
     * The value of a variable that nobody wrote yet.
     *
     * @param type   the data type
     * @param length the declared length of a text, else 0
     * @return the value
     */
    public static S7Value initial(S7Type type, int length) {
        return switch (type) {
            case BOOL -> S7Value.bool(false);
            case STRING, WSTRING -> S7Value.of(type, "");
            case DATE_AND_TIME -> S7Value.of(type, java.time.LocalDateTime.of(1990, 1, 1, 0, 0));
            default -> {
                S7Address a = place(type, length);
                yield Values.decode(a, new Writer().zeros(a.octets()).data());
            }
        };
    }

    /**
     * The octets that a variable takes.
     *
     * @param type   the data type
     * @param length the declared length of a text, else 0
     * @return the number of octets
     */
    public static int octets(S7Type type, int length) {
        return place(type, length).octets();
    }

    private static S7Address place(S7Type type, int length) {
        return new S7Address(S7Area.DATA_BLOCK, 1, 0, 0, type, length, 1);
    }

    /**
     * Converts a value to the form that a CPU accepts.
     *
     * @param type   the type of the variable
     * @param length the declared length of a text, else 0
     * @param value  one value
     * @return the value to send
     * @throws IllegalArgumentException if the value does not fit the variable
     */
    public static PlusValue encode(S7Type type, int length, S7Value value) {
        return encode(type, length, value, StandardCharsets.ISO_8859_1);
    }

    /**
     * Converts a value to the form that a CPU accepts.
     *
     * @param type    the type of the variable
     * @param length  the declared length of a text, else 0
     * @param value   one value
     * @param charset the character set of CHAR and STRING
     * @return the value to send
     * @throws IllegalArgumentException if the value does not fit the variable
     */
    public static PlusValue encode(S7Type type, int length, S7Value value, Charset charset) {
        Object v = value.elements().get(0);
        if (type == S7Type.BOOL && value.type() == S7Type.BOOL) {
            return PlusValue.number(PlusValue.BOOL, (Boolean) v ? 1 : 0);
        }
        S7Data memory = Values.encode(place(type, length), value, charset);
        return switch (type) {
            case CHAR -> PlusValue.number(PlusValue.USINT, memory.unsigned(0, 1));
            case STRING, DATE_AND_TIME -> PlusValue.octets(memory);
            case WSTRING -> PlusValue.array(PlusValue.ARRAY, PlusValue.UINT, words(memory));
            default -> PlusValue.decode(new Reader(new Writer().u8(0).u8(wire(type)).octets(number(type, memory)).data()));
        };
    }

    private static List<Long> words(S7Data memory) {
        List<Long> l = new ArrayList<>();
        for (int i = 0; i < memory.length(); i += 2) {
            l.add(memory.unsigned(i, 2));
        }
        return l;
    }

    /** The content of a value from the octets in memory: the types of variable length change. */
    private static S7Data number(S7Type type, S7Data memory) {
        Reader r = new Reader(memory);
        Writer w = new Writer();
        switch (wire(type)) {
            case PlusValue.UDINT -> Vlq.u32(w, r.u32());
            case PlusValue.DINT -> Vlq.i64(w, (int) r.u32());
            case PlusValue.ULINT -> Vlq.u64(w, r.u32() << 32 | r.u32());
            case PlusValue.LINT, PlusValue.TIMESPAN -> Vlq.i64(w, r.u32() << 32 | r.u32());
            default -> w.octets(memory);
        }
        return w.data();
    }

    private static int wire(S7Type type) {
        return switch (type) {
            case BYTE -> PlusValue.BYTE;
            case WORD, S5TIME -> PlusValue.WORD;
            case DWORD -> PlusValue.DWORD;
            case LWORD -> PlusValue.LWORD;
            case SINT -> PlusValue.SINT;
            case INT -> PlusValue.INT;
            case DINT, TIME -> PlusValue.DINT;
            case LINT -> PlusValue.LINT;
            case USINT -> PlusValue.USINT;
            case UINT, DATE, WCHAR -> PlusValue.UINT;
            case UDINT, TIME_OF_DAY -> PlusValue.UDINT;
            case ULINT, LTIME_OF_DAY -> PlusValue.ULINT;
            case REAL -> PlusValue.REAL;
            case LREAL -> PlusValue.LREAL;
            case LTIME -> PlusValue.TIMESPAN;
            case LDT -> PlusValue.TIMESTAMP;
            default -> throw new IllegalArgumentException("a " + type + " cannot be sent");
        };
    }

    /**
     * Converts a value of a CPU.
     *
     * @param type  the type of the variable
     * @param value the value that the CPU sent
     * @return one value
     * @throws MalformedMessageException if the value is not one of the type
     */
    public static S7Value decode(S7Type type, PlusValue value) {
        return decode(type, value, StandardCharsets.ISO_8859_1);
    }

    /**
     * Converts a value of a CPU.
     *
     * @param type    the type of the variable
     * @param value   the value that the CPU sent
     * @param charset the character set of CHAR and STRING
     * @return one value
     * @throws MalformedMessageException if the value is not one of the type
     */
    public static S7Value decode(S7Type type, PlusValue value, Charset charset) {
        if (type == S7Type.BOOL) {
            return S7Value.bool(value.asNumber() != 0);
        }
        S7Data memory = memory(value);
        int length = 0;
        if (type == S7Type.STRING && memory.length() >= 2) {
            length = (int) memory.unsigned(0, 1);
        } else if (type == S7Type.WSTRING && memory.length() >= 4) {
            length = (int) memory.unsigned(0, 2);
        }
        S7Address a;
        try {
            a = place(type, length);
        } catch (IllegalArgumentException e) {
            throw new MalformedMessageException("the CPU sent a text without a length");
        }
        if (type.hasLength() && memory.length() < a.octets()) {
            // A CPU can leave out what follows the characters.
            memory = new Writer().octets(memory).zeros(a.octets() - memory.length()).data();
        }
        return Values.decode(a, type.hasLength() ? memory.slice(0, a.octets()) : memory, charset);
    }

    /** The octets that the value takes in the memory of a CPU. */
    private static S7Data memory(PlusValue value) {
        if (value.type() == PlusValue.BLOB) {
            return value.asOctets();
        }
        Writer w = new Writer();
        for (long n : value.asNumbers()) {
            switch (value.type()) {
                case PlusValue.USINT, PlusValue.SINT, PlusValue.BYTE, PlusValue.BOOL -> w.u8((int) n);
                case PlusValue.UINT, PlusValue.INT, PlusValue.WORD -> w.u16((int) n);
                case PlusValue.UDINT, PlusValue.DINT, PlusValue.DWORD, PlusValue.REAL, PlusValue.RID, PlusValue.AID ->
                    w.u32(n);
                default -> w.u64(n);
            }
        }
        return w.data();
    }
}
