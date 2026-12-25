package com.monindo.protocol.s7comm.plus;

import com.monindo.protocol.s7comm.MalformedMessageException;
import com.monindo.protocol.s7comm.S7Data;
import com.monindo.protocol.s7comm.codec.Reader;
import com.monindo.protocol.s7comm.codec.Writer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * A member of a structure type.
 *
 * @param name       its name
 * @param id         its number in the type
 * @param check      its checksum
 * @param dataType   the code of its data type, see {@link PlusTypes}
 * @param flags      the attribute flags; bits 12 to 15 give the form of the place
 * @param bits       the flags of the bit offset
 * @param length     the declared length of a text
 * @param optimized  the place in an optimized block
 * @param standard   the place in a standard block
 * @param dimensions the dimensions of an array, the last index of the name first; empty for another member
 * @param count      the number of elements of an array, 0 for another member
 * @param type       the number of the type of a structure, or 0
 */
public record TypeMember(String name, long id, long check, int dataType, int flags, int bits, int length, long optimized,
        long standard, List<Dimension> dimensions, long count, long type) {

    /** The most members that a type of a CPU can have here. */
    static final int MOST_MEMBERS = 65_536;
    private static final int AXES = 6;
    private static final int TYPE_BLOCK = 228;
    private static final int NAME_BLOCK = 0xF000;
    private static final int BLOCK_START = 0x8000_0002;
    private static final int TAIL = 16;

    /**
     * One dimension of an array.
     *
     * @param lower the lowest index
     * @param count the number of indexes
     */
    public record Dimension(int lower, long count) {
    }

    /** Copies the list. */
    public TypeMember {
        dimensions = List.copyOf(dimensions);
    }

    private static long le32(Reader r) {
        return Integer.reverseBytes((int) r.u32()) & 0xFFFF_FFFFL;
    }

    private static int le16(Reader r) {
        return Short.reverseBytes((short) r.u16()) & 0xFFFF;
    }

    private static void le32(Writer w, long v) {
        w.u32(Integer.reverseBytes((int) v));
    }

    private static void le16(Writer w, int v) {
        w.u16(Short.reverseBytes((short) v));
    }

    /**
     * Reads a type list, after its tag. The members have no name yet.
     *
     * @param r the reader
     * @return the members
     * @throws MalformedMessageException if the list does not decode
     */
    static List<TypeMember> decodeTypes(Reader r) {
        List<TypeMember> l = new ArrayList<>();
        int length;
        boolean first = true;
        while ((length = r.u16()) != 0) {
            Reader block = new Reader(r.octets(length));
            if (first) {
                block.u32();
                first = false;
            }
            while (block.remaining() > 0) {
                if (l.size() == MOST_MEMBERS) {
                    throw new MalformedMessageException("type with too many members");
                }
                l.add(member(block));
            }
        }
        return l;
    }

    private static TypeMember member(Reader r) {
        long id = le32(r);
        long check = le32(r);
        int dataType = r.u8();
        int flags = r.u16();
        int bits = r.u8();
        int form = flags >> 12;
        if (form == 1 || form == 8) {
            int a = le16(r);
            int b = le16(r);
            return new TypeMember("", id, check, dataType, flags, bits, 0, form == 8 ? a : b, form == 8 ? b : a,
                    List.of(), 0, 0);
        }
        int first = le16(r);
        int second = le16(r);
        long optimized = le32(r);
        long standard = le32(r);
        List<Dimension> dimensions = List.of();
        long count = 0;
        long type = 0;
        switch (form) {
            case 2, 9 -> {
                // Two lengths only.
            }
            case 3, 6, 10, 13 -> {
                int lower = (int) le32(r);
                count = le32(r);
                dimensions = List.of(new Dimension(lower, count));
            }
            case 4, 7, 11, 14 -> {
                le32(r);
                count = le32(r);
                dimensions = axes(r);
            }
            case 5, 12, 15 -> {
                type = le32(r);
                r.skip(form == 15 ? TAIL + 8 : TAIL);
            }
            default -> {
                type = le32(r);
                r.skip(TAIL + 8);
                count = le32(r);
                r.skip(12);
                dimensions = axes(r);
            }
        }
        if (form == 6 || form == 7 || form == 13 || form == 14) {
            r.skip(8);
            type = le32(r);
            r.skip(TAIL);
        }
        int length = form == 2 ? second : first;
        return new TypeMember("", id, check, dataType, flags, bits, length, optimized, standard, dimensions, count, type);
    }

    private static List<Dimension> axes(Reader r) {
        int[] lower = new int[AXES];
        for (int i = 0; i < AXES; i++) {
            lower[i] = (int) le32(r);
        }
        List<Dimension> l = new ArrayList<>();
        for (int i = 0; i < AXES; i++) {
            long n = le32(r);
            if (n > 0) {
                l.add(new Dimension(lower[i], n));
            }
        }
        return l;
    }

    /**
     * Reads a name list, after its tag.
     *
     * @param r the reader
     * @return the names
     * @throws MalformedMessageException if the list does not decode
     */
    static List<String> decodeNames(Reader r) {
        List<String> l = new ArrayList<>();
        int length;
        while ((length = r.u16()) != 0) {
            Reader block = new Reader(r.octets(length));
            while (block.remaining() > 0) {
                S7Data name = block.octets(block.u8());
                if (block.u8() != 0) {
                    throw new MalformedMessageException("name without its end");
                }
                l.add(new String(name.bytes(), StandardCharsets.UTF_8));
            }
        }
        return l;
    }

    /** Joins the two lists. */
    static List<TypeMember> named(List<TypeMember> types, List<String> names) {
        List<TypeMember> l = new ArrayList<>(types.size());
        for (int i = 0; i < types.size(); i++) {
            TypeMember m = types.get(i);
            l.add(i < names.size() ? m.withName(names.get(i)) : m);
        }
        return l;
    }

    private TypeMember withName(String n) {
        return new TypeMember(n, id, check, dataType, flags, bits, length, optimized, standard, dimensions, count, type);
    }

    /** Writes a type list. */
    static void encodeTypes(Writer w, List<TypeMember> members) {
        Writer block = new Writer().u32(Integer.reverseBytes(BLOCK_START) & 0xFFFF_FFFFL);
        for (TypeMember m : members) {
            Writer one = new Writer();
            m.encode(one);
            if (block.size() > 4 && block.size() + one.size() > TYPE_BLOCK) {
                w.u16(block.size()).octets(block.data());
                block = new Writer();
            }
            block.octets(one.data());
        }
        w.u16(block.size()).octets(block.data()).u16(0);
    }

    private void encode(Writer w) {
        le32(w, id);
        le32(w, check);
        w.u8(dataType).u16(flags).u8(bits);
        int form = flags >> 12;
        if (form == 8) {
            le16(w, (int) optimized);
            le16(w, (int) standard);
            return;
        }
        le16(w, length);
        le16(w, form == 9 ? length + 2 : 0);
        le32(w, optimized);
        le32(w, standard);
        switch (form) {
            case 9 -> {
                // Nothing more.
            }
            case 10, 13 -> {
                le32(w, dimensions.get(0).lower());
                le32(w, count);
            }
            case 11, 14 -> {
                le32(w, 0);
                le32(w, count);
                for (int i = 0; i < AXES; i++) {
                    le32(w, i < dimensions.size() ? dimensions.get(i).lower() : 0);
                }
                for (int i = 0; i < AXES; i++) {
                    le32(w, i < dimensions.size() ? dimensions.get(i).count() : 0);
                }
            }
            case 12 -> {
                le32(w, type);
                w.zeros(TAIL);
            }
            default -> throw new IllegalArgumentException("this form of member cannot be sent");
        }
        if (form == 13 || form == 14) {
            w.zeros(8);
            le32(w, type);
            w.zeros(TAIL);
        }
    }

    /** Writes a name list. */
    static void encodeNames(Writer w, List<TypeMember> members) {
        Writer block = new Writer();
        for (TypeMember m : members) {
            byte[] b = m.name.getBytes(StandardCharsets.UTF_8);
            if (block.size() + b.length + 2 > NAME_BLOCK) {
                w.u16(block.size()).octets(block.data());
                block = new Writer();
            }
            block.u8(b.length).octets(S7Data.of(b)).u8(0);
        }
        w.u16(block.size()).octets(block.data()).u16(0);
    }
}
