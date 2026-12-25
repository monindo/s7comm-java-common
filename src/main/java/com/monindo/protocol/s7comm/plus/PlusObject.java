package com.monindo.protocol.s7comm.plus;

import com.monindo.protocol.s7comm.MalformedMessageException;
import com.monindo.protocol.s7comm.codec.Reader;
import com.monindo.protocol.s7comm.codec.Writer;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * An object with its attributes and its children.
 *
 * @param relation   its number
 * @param type       its class
 * @param attributes the attributes by number
 * @param members    the members, when the object is a type
 * @param children   the objects inside it
 */
public record PlusObject(long relation, long type, Map<Long, PlusValue> attributes, List<TypeMember> members,
        List<PlusObject> children) {

    /** The octet that starts an object. */
    public static final int START = 0xA1;
    private static final int END = 0xA2;
    private static final int ATTRIBUTE = 0xA3;
    private static final int RELATION = 0xA4;
    private static final int TYPE_LIST = 0xAB;
    private static final int NAME_LIST = 0xAC;
    private static final int DEPTH = 16;

    /** Copies the collections. */
    public PlusObject {
        attributes = java.util.Collections.unmodifiableMap(new LinkedHashMap<>(attributes));
        members = List.copyOf(members);
        children = List.copyOf(children);
    }

    /**
     * An object without members and children.
     *
     * @param relation   its number
     * @param type       its class
     * @param attributes the attributes by number
     * @param children   the objects inside it
     * @return the object
     */
    public static PlusObject of(long relation, long type, Map<Long, PlusValue> attributes, PlusObject... children) {
        return new PlusObject(relation, type, attributes, List.of(), List.of(children));
    }

    /**
     * Reads the objects of a message. It stops at the first octet that does not start one.
     *
     * @param r the reader
     * @return the objects that follow each other, or none
     * @throws MalformedMessageException if an object does not decode
     */
    public static List<PlusObject> decodeAll(Reader r) {
        List<PlusObject> l = new ArrayList<>();
        while (r.remaining() > 0 && r.u8() == START) {
            l.add(decode(r, DEPTH));
        }
        return l;
    }

    private static PlusObject decode(Reader r, int depth) {
        if (depth == 0) {
            throw new MalformedMessageException("objects too deep");
        }
        long relation = r.u32();
        long type = Vlq.u32(r);
        Vlq.u32(r);
        Vlq.u32(r);
        Map<Long, PlusValue> attributes = new LinkedHashMap<>();
        List<PlusObject> children = new ArrayList<>();
        List<TypeMember> types = List.of();
        List<String> names = List.of();
        while (true) {
            int tag = r.u8();
            switch (tag) {
                case END -> {
                    return new PlusObject(relation, type, attributes, TypeMember.named(types, names), children);
                }
                case ATTRIBUTE -> attributes.put(Vlq.u32(r), PlusValue.decode(r));
                case RELATION -> {
                    Vlq.u32(r);
                    r.u32();
                }
                case TYPE_LIST -> types = TypeMember.decodeTypes(r);
                case NAME_LIST -> names = TypeMember.decodeNames(r);
                case START -> children.add(decode(r, depth - 1));
                default -> throw new MalformedMessageException("unknown element in an object");
            }
        }
    }

    /**
     * Writes the object.
     *
     * @param w the writer
     */
    public void encode(Writer w) {
        w.u8(START).u32(relation);
        Vlq.u32(w, type);
        w.u8(0).u8(0);
        attributes.forEach((id, value) -> {
            w.u8(ATTRIBUTE);
            Vlq.u32(w, id);
            value.encode(w);
        });
        if (!members.isEmpty()) {
            w.u8(TYPE_LIST);
            TypeMember.encodeTypes(w, members);
            w.u8(NAME_LIST);
            TypeMember.encodeNames(w, members);
        }
        children.forEach(c -> c.encode(w));
        w.u8(END);
    }

    /**
     * Finds the first object of a class, in the depth.
     *
     * @param objects where to look
     * @param type    the class
     * @return the object, or {@code null}
     */
    public static PlusObject find(List<PlusObject> objects, long type) {
        for (PlusObject o : objects) {
            PlusObject f = o.type == type ? o : find(o.children, type);
            if (f != null) {
                return f;
            }
        }
        return null;
    }

    /**
     * The name of the object. Most CPUs send UTF-8, some objects have UTF-16.
     *
     * @return the name, or an empty text
     */
    public String name() {
        PlusValue v = attributes.get(Ids.NAME);
        if (v == null || v.type() != PlusValue.WSTRING || v.shape() != PlusValue.SCALAR) {
            return "";
        }
        byte[] b = v.asOctets().bytes();
        for (byte x : b) {
            if (x == 0) {
                return new String(b, java.nio.charset.StandardCharsets.UTF_16BE);
            }
        }
        return v.asText();
    }
}
