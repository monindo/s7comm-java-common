package com.monindo.protocol.s7comm;

import com.monindo.protocol.s7comm.S7AddressException.Part;
import java.util.Objects;
import java.util.Optional;

/**
 * The absolute address of a variable of a CPU, with its data type.
 *
 * <p>{@link #parse(String)} reads the notation of STEP 7, then a colon and the data type:
 * <table class="striped">
 * <caption>Addresses</caption>
 * <thead><tr><th scope="col">Text</th><th scope="col">Meaning</th></tr></thead>
 * <tbody>
 * <tr><th scope="row">{@code DB1.DBX0.3}</th><td>Bit 3 of octet 0 of data block 1</td></tr>
 * <tr><th scope="row">{@code DB1.DBW2}</th><td>The word at octet 2, as {@link S7Type#WORD}</td></tr>
 * <tr><th scope="row">{@code DB1.DBW2:INT}</th><td>The same word, as {@link S7Type#INT}</td></tr>
 * <tr><th scope="row">{@code DB1.DBD4:REAL[10]}</th><td>Ten {@link S7Type#REAL} values from octet 4</td></tr>
 * <tr><th scope="row">{@code DB1.DBB10:STRING[20]}</th><td>A text of up to 20 characters</td></tr>
 * <tr><th scope="row">{@code DB1.DBB10:STRING[20][3]}</th><td>Three such texts, one after the other</td></tr>
 * <tr><th scope="row">{@code M10.2}, {@code IB0}, {@code QW4}, {@code PIW256}</th>
 *     <td>Marker bit, input octet, output word, word of an input module</td></tr>
 * <tr><th scope="row">{@code T5}, {@code C5}</th><td>Timer 5, counter 5</td></tr>
 * </tbody>
 * </table>
 *
 * <p>The German letters {@code E}, {@code A} and {@code Z} are also accepted. The letter after the area gives the size:
 * {@code X} or nothing for a bit, {@code B}, {@code W} and {@code D}. A type of another size than 1, 2 or 4 octets goes
 * with {@code B}. In the periphery the letter is always there, also for a bit: {@code PX0.1} or {@code PIX0.1}.
 *
 * <p>{@link #toString()} gives a text that {@link #parse(String)} reads back to the same address.
 *
 * <p>A data block with optimized access has no absolute addresses. The CPU refuses to read it.
 * {@snippet class=JavadocSnippetsTest region=addresses}
 *
 * @param area      the memory area
 * @param dataBlock the number of the data block, or 0 in another area
 * @param start     the first octet, or the number of the first timer or counter
 * @param bit       the bit in the first octet, 0 to 7; 0 for every type except {@link S7Type#BOOL}
 * @param type      the data type
 * @param length    the largest number of characters of a {@link S7Type#STRING} or {@link S7Type#WSTRING}, or 0
 * @param count     the number of values, 1 or more
 */
public record S7Address(S7Area area, int dataBlock, int start, int bit, S7Type type, int length, int count) {

    /** The highest octet address of an area. */
    public static final int MAX_OCTET = 0x1FFFFF;
    private static final int MAX_NUMBER = 0xFFFF;
    private static final String PAST_END = "the address ends after the end of the area";
    /** The longest {@link S7Type#STRING}. */
    public static final int MAX_STRING = 254;
    /** The longest {@link S7Type#WSTRING}. */
    public static final int MAX_WSTRING = 16_382;

    /** Why a client cannot write an address. */
    public enum NotWritable {
        /** A CPU refuses to write its timers. */
        TIMER,
        /** A CPU refuses to write its counters. */
        COUNTER,
        /** Several bits that do not fill whole octets: the write would change the other bits. Write them one by one. */
        PARTIAL_OCTETS
    }

    /**
     * Checks the address.
     *
     * @throws S7AddressException   if a value is out of its range, or the type does not go with the area
     * @throws NullPointerException if the area or the type is {@code null}
     */
    public S7Address {
        Objects.requireNonNull(area, "area");
        Objects.requireNonNull(type, "type");
        check(area == S7Area.DATA_BLOCK ? dataBlock >= 1 && dataBlock <= MAX_NUMBER : dataBlock == 0, Part.DATA_BLOCK,
                "the data block number must be 1 to 65535, and 0 outside a data block");
        check(start >= 0, Part.OFFSET, "the address must not be negative");
        check(area.numbered() == (type == S7Type.TIMER || type == S7Type.COUNTER)
                && (area == S7Area.TIMERS) == (type == S7Type.TIMER), Part.TYPE, "the data type does not go with the area");
        check(bit >= 0 && bit <= 7 && (bit == 0 || type == S7Type.BOOL), Part.BIT, "only a BOOL has a bit, 0 to 7");
        int max = type == S7Type.STRING ? MAX_STRING : type == S7Type.WSTRING ? MAX_WSTRING : 0;
        check(type.hasLength() ? length >= 1 && length <= max : length == 0, Part.LENGTH,
                "a STRING has a length of 1 to 254, a WSTRING of 1 to 16382, another type has none");
        check(count >= 1, Part.COUNT, "the count must be 1 or more");
        long last = (area.numbered() ? MAX_NUMBER : MAX_OCTET) + 1L;
        check(end(area, start, bit, type, length, 1) <= last, Part.OFFSET, PAST_END);
        check(end(area, start, bit, type, length, count) <= last, Part.COUNT, PAST_END);
    }

    private static long end(S7Area area, int start, int bit, S7Type type, int length, int count) {
        return (long) start + (area.numbered() ? count : span(type, length, bit, count));
    }

    private static void check(boolean ok, Part part, String message) {
        if (!ok) {
            throw new S7AddressException(part, -1, message);
        }
    }

    private static long span(S7Type type, int length, int bit, long count) {
        return switch (type) {
            case BOOL -> (bit + count + 7) / 8;
            case STRING -> (length + 2 + (length & 1)) * count - (length & 1);
            case WSTRING -> (2L * length + 4) * count;
            default -> type.octets() * count;
        };
    }

    /**
     * Returns the address of one value in a data block.
     *
     * @param dataBlock the number of the data block
     * @param start     the first octet
     * @param type      the data type; not {@link S7Type#STRING} nor {@link S7Type#WSTRING}, which need a length
     * @return the address
     * @throws S7AddressException if a value is out of its range
     */
    public static S7Address db(int dataBlock, int start, S7Type type) {
        return new S7Address(S7Area.DATA_BLOCK, dataBlock, start, 0, type, 0, 1);
    }

    /**
     * Returns the address of a run of octets.
     *
     * @param area      the area; not the timers nor the counters
     * @param dataBlock the number of the data block, or 0 in another area
     * @param start     the first octet
     * @param count     the number of octets
     * @return the address, of type {@link S7Type#BYTE}
     * @throws S7AddressException if a value is out of its range
     */
    public static S7Address octets(S7Area area, int dataBlock, int start, int count) {
        return new S7Address(area, dataBlock, start, 0, S7Type.BYTE, 0, count);
    }

    /**
     * Starts an address from separate fields.
     *
     * @param area the area
     * @return a builder
     */
    public static Builder builder(S7Area area) {
        return new Builder(area);
    }

    /**
     * Makes an address from separate fields, for example those of a form. {@link #build()} checks them all.
     * {@snippet class=JavadocSnippetsTest region=address-builder}
     */
    public static final class Builder {

        private final S7Area area;
        private int dataBlock;
        private int offset;
        private int bit;
        private S7Type type;
        private int length;
        private int count = 1;

        private Builder(S7Area area) {
            this.area = Objects.requireNonNull(area, "area");
        }

        /**
         * Sets the number of the data block. Only a data block has one.
         *
         * @param number 1 to 65535
         * @return this builder
         */
        public Builder dataBlock(int number) {
            this.dataBlock = number;
            return this;
        }

        /**
         * Sets the first octet, or the number of the first timer or counter. The default is 0.
         *
         * @param first 0 or more
         * @return this builder
         */
        public Builder offset(int first) {
            this.offset = first;
            return this;
        }

        /**
         * Sets the bit of a {@link S7Type#BOOL}. The default is 0.
         *
         * @param number 0 to 7
         * @return this builder
         */
        public Builder bit(int number) {
            this.bit = number;
            return this;
        }

        /**
         * Sets the data type. Timers and counters need none.
         *
         * @param newType the type
         * @return this builder
         */
        public Builder type(S7Type newType) {
            this.type = Objects.requireNonNull(newType, "type");
            return this;
        }

        /**
         * Sets the largest number of characters of a {@link S7Type#STRING} or {@link S7Type#WSTRING}, as the program
         * declares it. These types need it.
         *
         * @param characters 1 to 254, or to 16382 for a {@link S7Type#WSTRING}
         * @return this builder
         */
        public Builder length(int characters) {
            this.length = characters;
            return this;
        }

        /**
         * Sets the number of values. The default is 1.
         *
         * @param values 1 or more
         * @return this builder
         */
        public Builder count(int values) {
            this.count = values;
            return this;
        }

        /**
         * Makes the address.
         *
         * @return the address
         * @throws S7AddressException if a field is missing or out of its range; it names the field
         */
        public S7Address build() {
            S7Type t = type != null || !area.numbered() ? type : natural(area, "");
            check(t != null, Part.TYPE, "the data type is missing");
            return new S7Address(area, dataBlock, offset, bit, t, length, count);
        }
    }

    /**
     * Reads an address. The description of the class gives the notation.
     *
     * <p>A {@link S7Type#STRING} or {@link S7Type#WSTRING} without a length has 254 characters, as in STEP 7. A client
     * reads it so. It writes it only if the CPU holds a text of this length.
     *
     * @param text the address, in upper or lower case
     * @return the address
     * @throws S7AddressException if the text is not an address, or a value is out of its range; it names the part and its
     *                            position
     */
    public static S7Address parse(String text) {
        Text t = new Text(text);
        S7Area area;
        String size;
        int dataBlock = 0;
        if (t.accept("DB")) {
            area = S7Area.DATA_BLOCK;
            t.begin(Part.DATA_BLOCK);
            dataBlock = t.number();
            t.begin(Part.SIZE);
            t.expect(".DB");
            size = t.size();
        } else if (t.accept("P")) {
            area = S7Area.PERIPHERY;
            t.oneOf("IQEA");
            t.begin(Part.SIZE);
            size = t.size();
        } else {
            area = switch (t.oneOf("IEQAMTCZ")) {
                case "I", "E" -> S7Area.INPUTS;
                case "Q", "A" -> S7Area.OUTPUTS;
                case "M" -> S7Area.MARKERS;
                case "T" -> S7Area.TIMERS;
                case "C", "Z" -> S7Area.COUNTERS;
                default -> throw t.wrong("unknown area");
            };
            t.begin(Part.SIZE);
            String letter = area.numbered() ? "" : t.oneOf("XBWD");
            size = area.numbered() || !letter.isEmpty() ? letter : "X";
        }
        t.begin(Part.OFFSET);
        int start = t.number();
        S7Type natural = natural(area, size);
        t.begin(Part.BIT);
        boolean point = t.peek() == '.';
        t.check((natural == S7Type.BOOL) == point, "a bit address, and only it, ends with a point and the bit");
        t.accept(".");
        int bit = point ? t.number() : 0;
        t.begin(Part.TYPE);
        S7Type type = natural;
        if (t.accept(":")) {
            t.begin(Part.TYPE);
            type = t.type();
            t.check(type != null, "unknown data type");
            if (!fits(size, natural, type)) {
                throw new S7AddressException(Part.SIZE, t.where(Part.SIZE),
                        "the size letter of the address does not go with the data type");
            }
        }
        int length = 0;
        if (type.hasLength()) {
            t.begin(Part.LENGTH);
            length = t.bracket(MAX_STRING);
        }
        t.begin(Part.COUNT);
        int count = t.bracket(1);
        t.check(t.atEnd(), "unexpected characters at the end");
        try {
            return new S7Address(area, dataBlock, start, bit, type, length, count);
        } catch (S7AddressException e) {
            throw new S7AddressException(e.part(), t.where(e.part()), e.getMessage());
        }
    }

    /** Reads the text from left to right, and knows which part it is in. */
    private static final class Text {
        private static final int MAX_DIGITS = 7;
        private final String s;
        private final int[] starts = new int[Part.values().length];
        private final int end;
        private Part part = Part.AREA;
        private int at;

        Text(String text) {
            this.s = text;
            this.end = text.stripTrailing().length();
            this.at = Math.min(end, text.length() - text.stripLeading().length());
            begin(Part.AREA);
        }

        void begin(Part next) {
            part = next;
            starts[next.ordinal()] = at;
        }

        int where(Part p) {
            return starts[p.ordinal()];
        }

        S7AddressException wrong(String why) {
            return new S7AddressException(part, at, "not an S7 address, for example DB1.DBD4:REAL or M10.2: " + why
                    + " at character " + (at + 1));
        }

        void check(boolean ok, String why) {
            if (!ok) {
                throw wrong(why);
            }
        }

        boolean atEnd() {
            return at >= end;
        }

        /** The next character, an ASCII letter in upper case; 0 at the end. */
        private char peek() {
            char c = atEnd() ? 0 : s.charAt(at);
            return c >= 'a' && c <= 'z' ? (char) (c - 32) : c;
        }

        boolean accept(String expected) {
            int from = at;
            for (int i = 0; i < expected.length(); i++) {
                if (peek() != expected.charAt(i)) {
                    at = from;
                    return false;
                }
                at++;
            }
            return true;
        }

        void expect(String expected) {
            check(accept(expected), "missing " + expected);
        }

        String oneOf(String letters) {
            char c = peek();
            if (c == 0 || letters.indexOf(c) < 0) {
                return "";
            }
            at++;
            return String.valueOf(c);
        }

        String size() {
            String letter = oneOf("XBWD");
            check(!letter.isEmpty(), "missing size letter");
            return letter;
        }

        int number() {
            int from = at;
            int v = 0;
            while (peek() >= '0' && peek() <= '9') {
                check(at - from < MAX_DIGITS, "number too long");
                v = v * 10 + (peek() - '0');
                at++;
            }
            check(at > from, "missing number");
            return v;
        }

        /** The type of the next name, or {@code null}; then the position does not change. */
        S7Type type() {
            int from = at;
            while (peek() == '_' || peek() >= '0' && peek() <= '9' || peek() >= 'A' && peek() <= 'Z') {
                at++;
            }
            S7Type t = S7Type.find(s.substring(from, at));
            if (t == null) {
                at = from;
            }
            return t;
        }

        /** The number in brackets, or the default if no bracket follows. */
        int bracket(int defaultValue) {
            if (!accept("[")) {
                return defaultValue;
            }
            int v = number();
            expect("]");
            return v;
        }
    }

    private static S7Type natural(S7Area area, String size) {
        return switch (size) {
            case "X" -> S7Type.BOOL;
            case "B" -> S7Type.BYTE;
            case "W" -> S7Type.WORD;
            case "D" -> S7Type.DWORD;
            default -> area == S7Area.TIMERS ? S7Type.TIMER : S7Type.COUNTER;
        };
    }

    private static boolean fits(String size, S7Type natural, S7Type type) {
        return switch (size) {
            case "B" -> type != S7Type.BOOL && type != S7Type.TIMER && type != S7Type.COUNTER;
            case "W", "D" -> type.octets() == natural.octets() && type != S7Type.TIMER && type != S7Type.COUNTER;
            default -> type == natural;
        };
    }

    /**
     * Tells whether a client can write the address, without a connection. The CPU can still refuse the write.
     *
     * @return why no client can write it, or empty
     */
    public Optional<NotWritable> notWritable() {
        return switch (type) {
            case TIMER -> Optional.of(NotWritable.TIMER);
            case COUNTER -> Optional.of(NotWritable.COUNTER);
            case BOOL -> count > 1 && (bit != 0 || count % 8 != 0) ? Optional.of(NotWritable.PARTIAL_OCTETS)
                    : Optional.empty();
            default -> Optional.empty();
        };
    }

    /**
     * Returns the number of octets that the values take in the memory of the CPU.
     *
     * @return the number of octets
     */
    public int octets() {
        return (int) span(type, length, bit, count);
    }

    /**
     * Returns the distance between two values that follow each other.
     *
     * @return the number of octets; 0 for a {@link S7Type#BOOL}
     */
    public int elementOctets() {
        return switch (type) {
            case BOOL -> 0;
            // An element of an array starts at an even address.
            case STRING -> length + 2 + (length & 1);
            case WSTRING -> 2 * length + 4;
            default -> type.octets();
        };
    }

    /**
     * Returns the address in the notation of {@link #parse(String)}.
     *
     * @return the text
     */
    @Override
    public String toString() {
        String letter = switch (type) {
            case BOOL -> "X";
            case TIMER, COUNTER -> "";
            default -> type.octets() == 2 ? "W" : type.octets() == 4 ? "D" : "B";
        };
        StringBuilder sb = new StringBuilder();
        if (area == S7Area.DATA_BLOCK) {
            sb.append("DB").append(dataBlock).append(".DB").append(letter);
        } else {
            sb.append(area.symbol()).append("X".equals(letter) && area != S7Area.PERIPHERY ? "" : letter);
        }
        sb.append(start);
        if (type == S7Type.BOOL) {
            sb.append('.').append(bit);
        }
        boolean plain = area.numbered() || type == S7Type.BOOL || type == S7Type.BYTE || type == S7Type.WORD
                || type == S7Type.DWORD;
        if (!plain || count > 1) {
            sb.append(':').append(type.name());
        }
        if (type.hasLength()) {
            sb.append('[').append(length).append(']');
        }
        if (count > 1) {
            sb.append('[').append(count).append(']');
        }
        return sb.toString();
    }
}
