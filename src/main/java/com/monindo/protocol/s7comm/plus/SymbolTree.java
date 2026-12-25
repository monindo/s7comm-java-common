package com.monindo.protocol.s7comm.plus;

import com.monindo.protocol.s7comm.MalformedMessageException;
import com.monindo.protocol.s7comm.S7SymbolException;
import com.monindo.protocol.s7comm.S7Type;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * The names of the variables of a program, and the way from a name to an address.
 *
 * @param roots where names start: the data blocks by name, and the tags of the areas
 * @param types the structure types by number
 */
public record SymbolTree(List<Root> roots, Map<Long, List<TypeMember>> types) {

    /** A text that does not lead to a variable. */
    public static final class NameException extends IllegalArgumentException {

        @java.io.Serial
        private static final long serialVersionUID = 1L;
        /** Why. */
        private final S7SymbolException.Reason reason;

        NameException(S7SymbolException.Reason reason, String message) {
            super(message);
            this.reason = reason;
        }

        /** {@return why the name does not lead to a variable} */
        public S7SymbolException.Reason reason() {
            return reason;
        }
    }

    private static NameException wrong(S7SymbolException.Reason reason, String message) {
        return new NameException(reason, message);
    }

    private static final int DEPTH = 24;
    private static final int MOST_STEPS = 1 << 22;

    /**
     * A start of names.
     *
     * @param name the name of a data block, or an empty text for an area, whose tags have no other name
     * @param area the object that holds the values
     * @param type the number of its type
     */
    public record Root(String name, long area, long type) {
    }

    /**
     * A variable.
     *
     * @param name       its name
     * @param area       the object that holds it
     * @param ids        the ids that lead to it
     * @param type       the type of its values
     * @param dataType   the code of its data type
     * @param length     the declared length of a text, else 0
     * @param dimensions the dimensions of an array, the last index first; empty for one value
     * @param count      the number of values
     * @param check      the checksum for a request, or 0 if there is none: only a direct member of a data block has one
     */
    public record Variable(String name, long area, List<Long> ids, S7Type type, int dataType, int length,
            List<TypeMember.Dimension> dimensions, int count, long check) {

        /** Copies the lists. */
        public Variable {
            ids = List.copyOf(ids);
            dimensions = List.copyOf(dimensions);
        }

        /**
         * The name of one value.
         *
         * @param index the index of the value, from 0
         * @return the name, with its indexes if it is an element
         */
        public String elementName(int index) {
            return dimensions.isEmpty() ? name : name + label(dimensions, index);
        }

        /**
         * The address of one value.
         *
         * @param index the index of the value, from 0
         * @return the address
         */
        public ItemAddress address(int index) {
            if (dimensions.isEmpty()) {
                return ItemAddress.of(area, ids).withCheck(check);
            }
            List<Long> l = new ArrayList<>(ids);
            l.add(accessId(dataType, dimensions, index));
            return ItemAddress.of(area, l);
        }
    }

    /** Copies the collections. */
    public SymbolTree {
        roots = List.copyOf(roots);
        types = Map.copyOf(types);
    }

    private static boolean isBit(int dataType) {
        return dataType == PlusTypes.BOOL || dataType == PlusTypes.BOOL_OCTET;
    }

    /** Rows of bits start at a whole octet when the array has more than one dimension. */
    static long accessId(int dataType, List<TypeMember.Dimension> dimensions, long index) {
        if (dimensions.size() < 2 || !isBit(dataType)) {
            return index;
        }
        long row = dimensions.get(0).count();
        return index / row * ((row + 7) / 8 * 8) + index % row;
    }

    /**
     * A name as STEP 7 writes it: quotes when a character needs them.
     *
     * @param name the name
     * @return the name, quoted if necessary
     */
    public static String quoted(String name) {
        boolean plain = !name.isEmpty() && name.chars().allMatch(c -> Character.isLetterOrDigit(c) || c == '_');
        return plain ? name : '"' + name.replace("\"", "\"\"") + '"';
    }

    /**
     * Gives every variable below a name.
     *
     * @param block the name of a data block, or {@code null} for all of them and the tags
     * @param out   receives the variables
     * @throws MalformedMessageException if the types describe more than a CPU can hold
     */
    public void list(String block, Consumer<Variable> out) {
        int[] steps = {MOST_STEPS};
        for (Root r : roots) {
            if (block == null || !r.name.isEmpty() && r.name.equals(block)) {
                list(r.name.isEmpty() ? "" : quoted(r.name) + ".", r.area, List.of(), r.type, DEPTH, steps, out);
            }
        }
    }

    private void list(String prefix, long area, List<Long> ids, long type, int depth, int[] steps,
            Consumer<Variable> out) {
        if (depth == 0) {
            return; // Only a type that holds itself is so deep.
        }
        if (--steps[0] < 0) {
            throw new MalformedMessageException("the types of the CPU describe too many variables");
        }
        for (TypeMember m : types.getOrDefault(type, List.of())) {
            String name = prefix + quoted(m.name());
            List<Long> to = plus(ids, m.id());
            if (m.type() == 0) {
                Variable v = variable(name, area, to, m);
                if (v != null) {
                    out.accept(v);
                }
            } else if (m.dimensions().isEmpty()) {
                list(name + ".", area, to, m.type(), depth - 1, steps, out);
            } else {
                for (long i = 0; i < m.count(); i++) {
                    list(name + label(m.dimensions(), i) + ".", area, plus(to, i, 1), m.type(), depth - 1, steps,
                            out);
                }
            }
        }
    }

    private static List<Long> plus(List<Long> ids, long... more) {
        List<Long> l = new ArrayList<>(ids);
        for (long id : more) {
            l.add(id);
        }
        return l;
    }

    private static Variable variable(String name, long area, List<Long> ids, TypeMember m) {
        S7Type type = PlusTypes.of(m.dataType());
        boolean array = !m.dimensions().isEmpty();
        if (type == null || type.hasLength() && m.length() < 1 || array && (m.count() < 1 || m.count() > 1 << 20)) {
            return null;
        }
        // The rule for a member of a structure, an element of an array and a tag is not known.
        long check = !array && ids.size() == 1 && area >= Ids.DATA_BLOCK ? SymbolChecksum.item(m.check()) : 0;
        return new Variable(name, area, ids, type, m.dataType(), type.hasLength() ? m.length() : 0, m.dimensions(),
                array ? (int) m.count() : 1, check);
    }

    private static String label(List<TypeMember.Dimension> dimensions, long index) {
        StringBuilder sb = new StringBuilder();
        long rest = index;
        for (TypeMember.Dimension d : dimensions) {
            sb.insert(0, "," + (d.lower() + rest % d.count()));
            rest /= d.count();
        }
        return "[" + sb.substring(1) + "]";
    }

    /** The position of an element, or -1 if the array has no such index. */
    private static long position(TypeMember m, List<Integer> indexes) {
        List<TypeMember.Dimension> dimensions = m.dimensions();
        if (indexes.size() != dimensions.size()) {
            return -1;
        }
        long position = 0;
        for (int i = dimensions.size() - 1; i >= 0; i--) {
            TypeMember.Dimension d = dimensions.get(i);
            long index = (long) indexes.get(dimensions.size() - 1 - i) - d.lower();
            if (index < 0 || index >= d.count()) {
                return -1;
            }
            position = position * d.count() + index;
        }
        return position < m.count() ? position : -1;
    }

    /** One step of a name: a member, and the indexes that follow it. */
    private record Step(String name, List<Integer> indexes) {
    }

    /**
     * Finds a variable.
     *
     * @param name the name, for example {@code Tank.level[2]}; quotes are necessary around a name with a dot, and
     *             possible around every one
     * @return the variable; its name has quotes only where they are necessary, as in {@link #list}
     * @throws NameException if the text is not a name, or the program has no such variable
     */
    public Variable find(String name) {
        List<Step> steps = parse(name);
        Step first = steps.get(0);
        for (Root r : roots) {
            if (!r.name.isEmpty() && r.name.equals(first.name) && first.indexes.isEmpty()) {
                if (steps.size() == 1) {
                    throw wrong(S7SymbolException.Reason.NOT_A_VARIABLE, name + " is a data block: name one of its variables");
                }
                return find(name, r, steps.subList(1, steps.size()));
            }
        }
        for (Root r : roots) {
            if (r.name.isEmpty() && member(r.type, first.name) != null) {
                return find(name, r, steps);
            }
        }
        throw wrong(S7SymbolException.Reason.NOT_FOUND, "the CPU has no data block and no tag named " + quoted(first.name));
    }

    private TypeMember member(long type, String name) {
        for (TypeMember m : types.getOrDefault(type, List.of())) {
            if (m.name().equals(name)) {
                return m;
            }
        }
        return null;
    }

    private Variable find(String name, Root root, List<Step> steps) {
        long type = root.type;
        List<Long> ids = new ArrayList<>();
        for (int i = 0; i < steps.size(); i++) {
            Step s = steps.get(i);
            TypeMember m = member(type, s.name);
            if (m == null) {
                throw wrong(S7SymbolException.Reason.NOT_FOUND, name + ": there is no " + quoted(s.name));
            }
            ids.add(m.id());
            boolean last = i == steps.size() - 1;
            long at = s.indexes.isEmpty() ? 0 : position(m, s.indexes);
            if (at < 0) {
                throw wrong(S7SymbolException.Reason.NOT_FOUND, name + ": " + quoted(s.name) + " has no such element");
            }
            if (m.type() == 0) {
                return leaf(name, canonical(root, steps), root.area, ids, m, s, at, last);
            }
            if (s.indexes.isEmpty() != m.dimensions().isEmpty()) {
                throw wrong(S7SymbolException.Reason.NOT_A_VARIABLE, name + ": " + quoted(s.name)
                        + (m.dimensions().isEmpty() ? " is no array" : " is an array of structures: give an index"));
            }
            if (!s.indexes.isEmpty()) {
                ids.add(at);
                ids.add(1L);
            }
            type = m.type();
        }
        throw wrong(S7SymbolException.Reason.NOT_A_VARIABLE, name + " is a structure: name one of its members");
    }

    /** The one way to write a name that {@link #list} also uses. */
    private static String canonical(Root root, List<Step> steps) {
        StringBuilder sb = new StringBuilder(root.name.isEmpty() ? "" : quoted(root.name));
        for (Step s : steps) {
            sb.append(sb.isEmpty() ? "" : ".").append(quoted(s.name));
            if (!s.indexes.isEmpty()) {
                sb.append('[').append(String.join(",", s.indexes.stream().map(String::valueOf).toList())).append(']');
            }
        }
        return sb.toString();
    }

    private static Variable leaf(String given, String name, long area, List<Long> ids, TypeMember m, Step s, long at, boolean last) {
        Variable v = last ? variable(name, area, ids, m) : null;
        if (v == null) {
            throw wrong(last ? S7SymbolException.Reason.TYPE_NOT_SUPPORTED : S7SymbolException.Reason.NOT_FOUND, last ? given + " has a data type that the library does not read"
                    : given + ": " + quoted(s.name) + " is not a structure");
        }
        if (s.indexes.isEmpty()) {
            return v;
        }
        return new Variable(name, area, plus(ids, accessId(m.dataType(), m.dimensions(), at)), v.type, v.dataType, v.length,
                List.of(), 1, 0);
    }

    /**
     * Compares the names, the addresses and the types.
     *
     * @param o the other object
     * @return {@code true} if both lead to the same variables
     */
    @Override
    public boolean equals(Object o) {
        return o instanceof SymbolTree t && roots.equals(t.roots) && types.equals(t.types);
    }

    @Override
    public int hashCode() {
        return 31 * roots.hashCode() + types.hashCode();
    }

    private static String text(Step s) {
        return quoted(s.name) + (s.indexes.isEmpty() ? ""
                : "[" + String.join(",", s.indexes.stream().map(String::valueOf).toList()) + "]");
    }

    /**
     * Cuts a name into its parts.
     *
     * @param name the name
     * @return the parts, each with its index, and with quotes only where they are necessary
     * @throws NameException if the text is not a name
     */
    public static List<String> parts(String name) {
        return parse(name).stream().map(SymbolTree::text).toList();
    }

    /**
     * Writes a name in the usual way.
     *
     * @param name the name
     * @return the name with quotes only where they are necessary
     * @throws NameException if the text is not a name
     */
    public static String normalized(String name) {
        return String.join(".", parts(name));
    }

    /**
     * An entry one level below a name.
     *
     * @param name     the whole name
     * @param block    {@code true} for a data block
     * @param member   the member of a type, or {@code null} for a data block
     * @param element  {@code true} for one structure of an array of structures
     * @param variable the variable, or {@code null} if it is none, or one that the library does not read
     */
    public record Child(String name, boolean block, TypeMember member, boolean element, Variable variable) {
    }

    /** A structure, or an array of structures, that a name leads to. */
    private record Place(String prefix, long area, List<Long> ids, long type, TypeMember array) {
    }

    /**
     * Lists one level of the names.
     *
     * @param parent an empty text for the data blocks and the tags; else the name of a data block, of a structure or of an
     *               array of structures
     * @return the entries in the order of the program
     * @throws NameException if the name does not lead to something with entries
     */
    public List<Child> children(String parent) {
        List<Child> l = new ArrayList<>();
        if (parent.isEmpty()) {
            roots.stream().filter(r -> !r.name.isEmpty())
                    .forEach(r -> l.add(new Child(quoted(r.name), true, null, false, null)));
            roots.stream().filter(r -> r.name.isEmpty())
                    .forEach(r -> members(new Place("", r.area, List.of(), r.type, null), l));
            return l;
        }
        Place p = place(parent);
        if (p.array == null) {
            members(p, l);
        } else {
            for (long i = 0; i < p.array.count(); i++) {
                l.add(new Child(p.prefix + label(p.array.dimensions(), i), false, p.array, true, null));
            }
        }
        return l;
    }

    private void members(Place p, List<Child> out) {
        for (TypeMember m : types.getOrDefault(p.type, List.of())) {
            String name = p.prefix + quoted(m.name());
            out.add(new Child(name, false, m, false, m.type() != 0 ? null : variable(name, p.area, plus(p.ids, m.id()), m)));
        }
    }

    private Place place(String parent) {
        List<Step> steps = parse(parent);
        Step first = steps.get(0);
        Root root = roots.stream().filter(r -> !r.name.isEmpty() && r.name.equals(first.name) && first.indexes.isEmpty())
                .findFirst().orElse(null);
        int from = root == null ? 0 : 1;
        if (root == null) {
            root = roots.stream().filter(r -> r.name.isEmpty() && member(r.type, first.name) != null).findFirst()
                    .orElseThrow(() -> wrong(S7SymbolException.Reason.NOT_FOUND,
                            "the CPU has no data block and no tag named " + quoted(first.name)));
        }
        long type = root.type;
        List<Long> ids = new ArrayList<>();
        StringBuilder name = new StringBuilder(from == 0 ? "" : quoted(root.name) + ".");
        for (int i = from; i < steps.size(); i++) {
            Step s = steps.get(i);
            TypeMember m = member(type, s.name);
            long at = m == null ? -1 : s.indexes.isEmpty() ? 0 : position(m, s.indexes);
            if (at < 0 || m.type() == 0) {
                throw wrong(S7SymbolException.Reason.NOT_FOUND, parent + ": there is no structure " + quoted(s.name));
            }
            ids.add(m.id());
            if (s.indexes.isEmpty() && !m.dimensions().isEmpty()) {
                if (i < steps.size() - 1) {
                    throw wrong(S7SymbolException.Reason.NOT_FOUND, parent + ": " + quoted(s.name) + " needs an index");
                }
                return new Place(name + quoted(s.name), root.area, ids, m.type(), m);
            }
            if (!s.indexes.isEmpty()) {
                ids.add(at);
                ids.add(1L);
            }
            name.append(text(s)).append('.');
            type = m.type();
        }
        return new Place(name.toString(), root.area, ids, type, null);
    }

    private static List<Step> parse(String text) {
        List<Step> l = new ArrayList<>();
        int at = 0;
        do {
            StringBuilder name = new StringBuilder();
            if (at < text.length() && text.charAt(at) == '"') {
                at = quotedPart(text, at + 1, name);
            } else {
                while (at < text.length() && text.charAt(at) != '.' && text.charAt(at) != '[') {
                    name.append(text.charAt(at++));
                }
            }
            if (name.isEmpty()) {
                throw wrong(S7SymbolException.Reason.BAD_NAME, "not a name of a variable: " + text);
            }
            List<Integer> indexes = new ArrayList<>();
            if (at < text.length() && text.charAt(at) == '[') {
                int end = text.indexOf(']', at);
                try {
                    for (String n : text.substring(at + 1, end).split(",", -1)) {
                        indexes.add(Integer.parseInt(n.strip()));
                    }
                } catch (IndexOutOfBoundsException | NumberFormatException e) {
                    throw (NameException) wrong(S7SymbolException.Reason.BAD_NAME, "wrong index in " + text).initCause(e);
                }
                at = end + 1;
            }
            l.add(new Step(name.toString(), indexes));
            if (at < text.length() && text.charAt(at) != '.') {
                throw wrong(S7SymbolException.Reason.BAD_NAME, "not a name of a variable: " + text);
            }
        } while (at++ < text.length());
        return l;
    }

    private static int quotedPart(String text, int from, StringBuilder name) {
        int at = from;
        while (at < text.length()) {
            char c = text.charAt(at++);
            if (c != '"') {
                name.append(c);
            } else if (at < text.length() && text.charAt(at) == '"') {
                name.append(c);
                at++;
            } else {
                return at;
            }
        }
        throw wrong(S7SymbolException.Reason.BAD_NAME, "a quote has no end in " + text);
    }
}
