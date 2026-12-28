package com.monindo.protocol.s7comm.plus;

import com.monindo.protocol.s7comm.MalformedMessageException;
import com.monindo.protocol.s7comm.S7Data;
import com.monindo.protocol.s7comm.codec.Reader;
import com.monindo.protocol.s7comm.codec.Writer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A typed value. An element is a {@link Long} (every number, as its bits), an {@link S7Data} (text and octets) or a
 * {@link Struct}.
 *
 * @param shape    {@link #SCALAR}, {@link #ARRAY}, {@link #LIST} or {@link #SPARSE}
 * @param type     the type code
 * @param elements the elements: one for a scalar, none for a null
 * @param keys     the keys of a sparse array, else empty
 */
public record PlusValue(int shape, int type, List<Object> elements, List<Long> keys) {

    /** Shape: one value. */
    public static final int SCALAR = 0;
    /** Shape: an array. */
    public static final int ARRAY = 0x10;
    /** Shape: an array that the protocol uses for addresses. */
    public static final int LIST = 0x20;
    /** Shape: an array with a key for each element. */
    public static final int SPARSE = 0x40;

    /** Type: no value. */
    public static final int NULL = 0x00;
    /** Type: a bit in an octet. */
    public static final int BOOL = 0x01;
    /** Type: 8 bits, unsigned. */
    public static final int USINT = 0x02;
    /** Type: 16 bits, unsigned. */
    public static final int UINT = 0x03;
    /** Type: 32 bits, unsigned. */
    public static final int UDINT = 0x04;
    /** Type: 64 bits, unsigned. */
    public static final int ULINT = 0x05;
    /** Type: 8 bits, signed. */
    public static final int SINT = 0x06;
    /** Type: 16 bits, signed. */
    public static final int INT = 0x07;
    /** Type: 32 bits, signed. */
    public static final int DINT = 0x08;
    /** Type: 64 bits, signed. */
    public static final int LINT = 0x09;
    /** Type: 8 bits. */
    public static final int BYTE = 0x0A;
    /** Type: 16 bits. */
    public static final int WORD = 0x0B;
    /** Type: 32 bits. */
    public static final int DWORD = 0x0C;
    /** Type: 64 bits. */
    public static final int LWORD = 0x0D;
    /** Type: a floating point number of 32 bits. */
    public static final int REAL = 0x0E;
    /** Type: a floating point number of 64 bits. */
    public static final int LREAL = 0x0F;
    /** Type: nanoseconds from 1970. */
    public static final int TIMESTAMP = 0x10;
    /** Type: a duration in nanoseconds. */
    public static final int TIMESPAN = 0x11;
    /** Type: the number of an object. */
    public static final int RID = 0x12;
    /** Type: the number of an attribute. */
    public static final int AID = 0x13;
    /** Type: octets. */
    public static final int BLOB = 0x14;
    /** Type: text in UTF-8. */
    public static final int WSTRING = 0x15;
    /** Type: a structure. */
    public static final int STRUCT = 0x17;
    /** Type: text. */
    public static final int S7STRING = 0x19;

    private static final int SHAPES = 0x70;
    private static final int DEPTH = 16;
    private static final int SECOND_COUNT = 0x400;

    /**
     * A structure.
     *
     * @param id      its number
     * @param members the members by key, empty for a packed structure
     * @param packed  the octets of a packed structure, or {@code null}
     */
    public record Struct(long id, Map<Long, PlusValue> members, S7Data packed) {

        /** Copies the members. Their order stays. */
        public Struct {
            members = java.util.Collections.unmodifiableMap(new LinkedHashMap<>(members));
        }
    }

    /** Copies the lists. */
    public PlusValue {
        elements = List.copyOf(elements);
        keys = List.copyOf(keys);
    }

    /**
     * One number.
     *
     * @param type the type code
     * @param bits the number
     * @return the value
     */
    public static PlusValue number(int type, long bits) {
        return new PlusValue(SCALAR, type, List.of(bits), List.of());
    }

    /**
     * One text.
     *
     * @param text the text
     * @return the value
     */
    public static PlusValue text(String text) {
        return new PlusValue(SCALAR, WSTRING, List.of(S7Data.of(text.getBytes(StandardCharsets.UTF_8))), List.of());
    }

    /**
     * Octets.
     *
     * @param octets the octets
     * @return the value
     */
    public static PlusValue blob(S7Data octets) {
        return new PlusValue(SCALAR, BLOB, List.of(octets), List.of());
    }

    /**
     * A structure.
     *
     * @param id      its number
     * @param members the members by key
     * @return the value
     */
    public static PlusValue struct(long id, Map<Long, PlusValue> members) {
        return new PlusValue(SCALAR, STRUCT, List.of(new Struct(id, members, null)), List.of());
    }

    /**
     * An array of numbers.
     *
     * @param shape   {@link #ARRAY} or {@link #LIST}
     * @param type    the type code
     * @param numbers the numbers
     * @return the value
     */
    public static PlusValue array(int shape, int type, List<Long> numbers) {
        return new PlusValue(shape, type, List.copyOf(numbers), List.of());
    }

    /**
     * An array of octets.
     *
     * @param octets the octets
     * @return the value, of type {@link #USINT}
     */
    public static PlusValue octets(S7Data octets) {
        List<Long> l = new ArrayList<>(octets.length());
        for (byte b : octets.bytes()) {
            l.add((long) (b & 0xFF));
        }
        return array(ARRAY, USINT, l);
    }

    /**
     * The single number.
     *
     * @return the number
     * @throws MalformedMessageException if the value is something else
     */
    public long asNumber() {
        if (elements.size() == 1 && elements.get(0) instanceof Long l) {
            return l;
        }
        throw new MalformedMessageException("a number was expected");
    }

    /**
     * The numbers, each in {@link Long}.
     *
     * @return the numbers
     * @throws MalformedMessageException if the value holds something else
     */
    public List<Long> asNumbers() {
        List<Long> l = new ArrayList<>(elements.size());
        for (Object o : elements) {
            if (!(o instanceof Long n)) {
                throw new MalformedMessageException("numbers were expected");
            }
            l.add(n);
        }
        return l;
    }

    /**
     * The octets: of a {@link #BLOB} or a text, or the octets of an array of 8-bit numbers.
     *
     * @return the octets
     * @throws MalformedMessageException if the value is something else
     */
    public S7Data asOctets() {
        if (elements.size() == 1 && elements.get(0) instanceof S7Data d) {
            return d;
        }
        if (type != USINT && type != BYTE && type != SINT && type != BOOL) {
            throw new MalformedMessageException("octets were expected");
        }
        Writer w = new Writer();
        asNumbers().forEach(n -> w.u8(n.intValue()));
        return w.data();
    }

    /**
     * The text of a {@link #WSTRING}.
     *
     * @return the text; octets that are not UTF-8 become a replacement character
     * @throws MalformedMessageException if the value is something else
     */
    public String asText() {
        if (type != WSTRING || shape != SCALAR) {
            throw new MalformedMessageException("a text was expected");
        }
        return new String(asOctets().bytes(), StandardCharsets.UTF_8);
    }

    /**
     * The structure.
     *
     * @return the structure
     * @throws MalformedMessageException if the value is something else
     */
    public Struct asStruct() {
        if (elements.size() == 1 && elements.get(0) instanceof Struct s) {
            return s;
        }
        throw new MalformedMessageException("a structure was expected");
    }

    /**
     * Reads a value.
     *
     * @param r the reader
     * @return the value
     * @throws MalformedMessageException if the octets are not a value
     */
    public static PlusValue decode(Reader r) {
        return decode(r, DEPTH);
    }

    private static PlusValue decode(Reader r, int depth) {
        if (depth == 0) {
            throw new MalformedMessageException("structures too deep");
        }
        int flags = r.u8();
        if ((flags & 0x0F) != 0) {
            throw new MalformedMessageException("unknown flags of a value");
        }
        int shape = flags & SHAPES;
        int type = r.u8();
        List<Object> l = new ArrayList<>();
        switch (shape) {
            case SCALAR -> {
                if (type != NULL) {
                    l.add(element(type, r, depth));
                }
                return new PlusValue(shape, type, l, List.of());
            }
            case ARRAY, LIST -> {
                long count = Vlq.u32(r);
                if (type == NULL || count > r.remaining()) {
                    throw new MalformedMessageException("array longer than the message");
                }
                for (long i = 0; i < count; i++) {
                    l.add(element(type, r, depth));
                }
                return new PlusValue(shape, type, l, List.of());
            }
            case SPARSE -> {
                if (type == NULL) {
                    throw new MalformedMessageException("sparse array without a type");
                }
                // Each element takes its key and at least one octet: the message bounds the count.
                List<Long> keys = new ArrayList<>();
                long key;
                while ((key = Vlq.u32(r)) != 0) {
                    keys.add(key);
                    l.add(element(type, r, depth));
                }
                return new PlusValue(shape, type, l, keys);
            }
            default -> throw new MalformedMessageException("unknown form of value");
        }
    }

    private static Object element(int type, Reader r, int depth) {
        return switch (type) {
            case BOOL, USINT, BYTE -> (long) r.u8();
            case SINT -> (long) (byte) r.u8();
            case UINT, WORD -> (long) r.u16();
            case INT -> (long) (short) r.u16();
            case UDINT, AID -> Vlq.u32(r);
            case DINT -> Vlq.i32(r);
            case DWORD, REAL, RID -> r.u32();
            case ULINT -> Vlq.u64(r);
            case LINT, TIMESPAN -> Vlq.i64(r);
            case LWORD, LREAL, TIMESTAMP -> r.u32() << 32 | r.u32();
            case BLOB -> blob(r, depth);
            case WSTRING, S7STRING -> r.octets(length(r));
            case STRUCT -> structure(r, depth);
            default -> throw new MalformedMessageException("unknown type of value");
        };
    }

    private static int length(Reader r) {
        long n = Vlq.u32(r);
        if (n > r.remaining()) {
            throw new MalformedMessageException("value longer than the message");
        }
        return (int) n;
    }

    private static S7Data blob(Reader r, int depth) {
        long root = Vlq.u32(r);
        if (root <= 1) {
            return r.octets(length(r));
        }
        r.skip(8);
        long flags = Vlq.u32(r);
        if (flags != 0) {
            return r.octets(length(r));
        }
        while (Vlq.u32(r) != 0) {
            decode(r, depth - 1);
        }
        return S7Data.empty();
    }

    private static boolean isPacked(long id) {
        return id > 0x9000_0000L && id < 0x9FFF_FFFFL || id > 0x0200_0000L && id < 0x02FF_FFFFL;
    }

    private static Struct structure(Reader r, int depth) {
        long id = r.u32();
        if (isPacked(id)) {
            r.skip(8);
            long flags = Vlq.u32(r);
            int count = length(r);
            if ((flags & SECOND_COUNT) != 0) {
                count = length(r);
            }
            return new Struct(id, Map.of(), r.octets(count));
        }
        Map<Long, PlusValue> members = new LinkedHashMap<>();
        long key;
        while ((key = Vlq.u32(r)) != 0) {
            members.put(key, decode(r, depth - 1));
        }
        return new Struct(id, members, null);
    }

    /**
     * Writes the value.
     *
     * @param w the writer
     */
    public void encode(Writer w) {
        w.u8(shape).u8(type);
        if (shape == ARRAY || shape == LIST) {
            Vlq.u32(w, elements.size());
        }
        for (int i = 0; i < elements.size(); i++) {
            if (shape == SPARSE) {
                Vlq.u32(w, keys.get(i));
            }
            element(w, elements.get(i));
        }
        if (shape == SPARSE) {
            w.u8(0);
        }
    }

    private void element(Writer w, Object o) {
        switch (o) {
            case Long n -> number(w, n);
            case S7Data d -> {
                if (type == BLOB) {
                    w.u8(0);
                }
                Vlq.u32(w, d.length());
                w.octets(d);
            }
            case Struct s when s.packed() == null -> {
                w.u32(s.id());
                s.members().forEach((key, value) -> {
                    Vlq.u32(w, key);
                    value.encode(w);
                });
                w.u8(0);
            }
            default -> throw new IllegalArgumentException("this value cannot be sent");
        }
    }

    private void number(Writer w, long n) {
        switch (type) {
            case BOOL, USINT, BYTE, SINT -> w.u8((int) n);
            case UINT, WORD, INT -> w.u16((int) n);
            case UDINT, AID -> Vlq.u32(w, n);
            case DINT, LINT, TIMESPAN -> Vlq.i64(w, n);
            case ULINT -> Vlq.u64(w, n);
            case DWORD, REAL, RID -> w.u32(n);
            case LWORD, LREAL, TIMESTAMP -> w.u64(n);
            default -> throw new IllegalArgumentException("not a type of number");
        }
    }

    /**
     * The value as octets.
     *
     * @return the octets
     */
    public S7Data encoded() {
        Writer w = new Writer();
        encode(w);
        return w.data();
    }
}
