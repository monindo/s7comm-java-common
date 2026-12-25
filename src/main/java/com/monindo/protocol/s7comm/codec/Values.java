package com.monindo.protocol.s7comm.codec;

import com.monindo.protocol.s7comm.MalformedMessageException;
import com.monindo.protocol.s7comm.S7Address;
import com.monindo.protocol.s7comm.S7Data;
import com.monindo.protocol.s7comm.S7Type;
import com.monindo.protocol.s7comm.S7Value;
import com.monindo.protocol.s7comm.S7ValueException;
import com.monindo.protocol.s7comm.TextLengthException;
import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.time.DateTimeException;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;

/** Values as octets in the memory of a CPU. */
public final class Values {

    private static final LocalDate FIRST_DATE = LocalDate.of(1990, 1, 1);
    private static final long DAY_NANOS = 86_400_000_000_000L;
    private static final long NANOS = 1_000_000_000L;

    private static final String PARTIAL = "a write of several bits must fill whole octets, or it changes other bits";

    private Values() {
    }

    /**
     * Decodes the values of an address.
     *
     * @param a the address
     * @param d the octets, as many as {@link S7Address#octets()}
     * @return the values
     * @throws MalformedMessageException if the octets are not a value of the type
     */
    public static S7Value decode(S7Address a, S7Data d) {
        return decode(a, d, StandardCharsets.ISO_8859_1);
    }

    /**
     * Decodes the values of an address.
     *
     * @param a       the address
     * @param d       the octets, as many as {@link S7Address#octets()}
     * @param charset the character set of CHAR and STRING, with one octet for each character
     * @return the values
     * @throws MalformedMessageException if the octets are not a value of the type
     */
    public static S7Value decode(S7Address a, S7Data d, Charset charset) {
        if (d.length() != a.octets()) {
            throw new MalformedMessageException("wrong number of octets for the address");
        }
        List<Object> l = new ArrayList<>(a.count());
        for (int i = 0; i < a.count(); i++) {
            if (a.type() == S7Type.BOOL) {
                int bit = a.bit() + i;
                l.add((d.unsigned(bit / 8, 1) >> bit % 8 & 1) != 0);
            } else {
                int from = i * a.elementOctets();
                l.add(element(a, new Reader(d.slice(from, Math.min(a.elementOctets(), d.length() - from))), charset));
            }
        }
        try {
            return S7Value.of(a.type(), l);
        } catch (IllegalArgumentException e) {
            throw new MalformedMessageException("the octets are not a valid " + a.type());
        }
    }

    /**
     * Decodes a single bit that was read as a bit.
     *
     * @param d one octet
     * @return the value
     */
    public static S7Value bit(S7Data d) {
        return S7Value.bool((d.unsigned(0, 1) & 1) != 0);
    }

    private static Object element(S7Address a, Reader r, Charset charset) {
        return switch (a.type()) {
            case BYTE, USINT, WORD, UINT, DWORD, UDINT -> r.number(a.type().octets());
            case SINT -> (long) (byte) r.u8();
            case INT -> (long) (short) r.u16();
            case DINT -> (long) (int) r.u32();
            case LINT, LWORD, ULINT -> u64(r);
            case REAL -> (double) Float.intBitsToFloat((int) r.u32());
            case LREAL -> Double.longBitsToDouble(u64(r));
            case CHAR -> characters(r.octets(1), charset);
            case WCHAR -> String.valueOf((char) r.u16());
            case STRING -> characters(text(a, r, r.u8(), r.u8(), 1), charset);
            case WSTRING -> wide(text(a, r, r.u16(), r.u16(), 2));
            case S5TIME, TIMER -> s5time(r.u16());
            case TIME -> Duration.ofMillis((int) r.u32());
            case LTIME -> Duration.ofNanos(u64(r));
            case DATE -> FIRST_DATE.plusDays(r.u16());
            case TIME_OF_DAY -> timeOfDay(r.u32() * 1_000_000);
            case LTIME_OF_DAY -> timeOfDay(u64(r));
            case DATE_AND_TIME -> Bcd.dateAndTime(r.octets(8));
            case LDT -> {
                long n = u64(r);
                yield LocalDateTime.ofEpochSecond(Math.floorDiv(n, NANOS), (int) Math.floorMod(n, NANOS),
                        ZoneOffset.UTC);
            }
            case DTL -> dtl(r);
            case COUNTER -> (long) Bcd.decode(r.u16() & 0xFFF, 3);
            case BOOL -> throw new IllegalStateException("bits are not elements");
        };
    }

    private static long u64(Reader r) {
        return r.u32() << 32 | r.u32();
    }

    private static S7Data text(S7Address a, Reader r, int max, int length, int width) {
        if (length > max || length > a.length()) {
            throw new MalformedMessageException("the text has " + length + " characters: the address " + a
                    + " is not a " + a.type() + ", or is one with another length");
        }
        return r.octets(length * width);
    }

    /** Never gives a replacement character: the application could write it back. */
    private static String characters(S7Data d, Charset charset) {
        try {
            return charset.newDecoder().decode(ByteBuffer.wrap(d.bytes())).toString();
        } catch (CharacterCodingException e) {
            throw new MalformedMessageException("an octet of the text is no character of " + charset + "; see textCharset");
        }
    }

    private static String wide(S7Data d) {
        StringBuilder sb = new StringBuilder(d.length() / 2);
        for (int i = 0; i < d.length(); i += 2) {
            sb.append((char) d.unsigned(i, 2));
        }
        return sb.toString();
    }

    private static S7Data octets(String text, Charset charset) {
        try {
            ByteBuffer b = charset.newEncoder().encode(CharBuffer.wrap(text));
            byte[] octets = new byte[b.remaining()];
            b.get(octets);
            if (octets.length != text.length()) {
                throw new CharacterCodingException();
            }
            return S7Data.of(octets);
        } catch (CharacterCodingException e) {
            throw new S7ValueException(S7ValueException.Reason.TEXT_NOT_ENCODABLE, "a character of the text is not in "
                    + charset + "; see textCharset, or use a WSTRING");
        }
    }

    private static Duration s5time(int raw) {
        long base = switch (raw >> 12 & 3) {
            case 0 -> 10;
            case 1 -> 100;
            case 2 -> 1_000;
            default -> 10_000;
        };
        return Duration.ofMillis(base * Bcd.decode(raw & 0xFFF, 3));
    }

    private static LocalTime timeOfDay(long nanos) {
        if (nanos < 0 || nanos >= DAY_NANOS) {
            throw new MalformedMessageException("wrong time of day");
        }
        return LocalTime.ofNanoOfDay(nanos);
    }

    private static LocalDateTime dtl(Reader r) {
        int year = r.u16();
        int month = r.u8();
        int day = r.u8();
        r.skip(1);
        try {
            return LocalDateTime.of(year, month, day, r.u8(), r.u8(), r.u8(), (int) Math.min(r.u32(), NANOS));
        } catch (DateTimeException e) {
            throw new MalformedMessageException("wrong date or time");
        }
    }

    /**
     * A run of octets that a write changes.
     *
     * @param address the address of the octets, or of the bit
     * @param data    the new octets
     */
    public record Part(S7Address address, S7Data data) {
    }

    /**
     * Encodes values for a write in a CPU. A text gives one part for each element: the present length and the characters.
     * The largest length and the octets after the characters are not in it, because the client does not own them.
     *
     * @param a the address
     * @param v the values
     * @return what the write changes
     * @throws S7ValueException         if a client cannot write the address
     * @throws IllegalArgumentException as {@link #encode}
     */
    public static List<Part> parts(S7Address a, S7Value v) {
        return parts(a, v, StandardCharsets.ISO_8859_1);
    }

    /**
     * As {@link #parts(S7Address, S7Value)}, with another character set.
     *
     * @param a       the address
     * @param v       the values
     * @param charset the character set of CHAR and STRING, with one octet for each character
     * @return what the write changes
     * @throws S7ValueException         if a client cannot write the address, or a character is not in the character set
     * @throws IllegalArgumentException as {@link #encode}
     */
    public static List<Part> parts(S7Address a, S7Value v, Charset charset) {
        a.notWritable().ifPresent(why -> {
            throw new S7ValueException(S7ValueException.Reason.NOT_WRITABLE, switch (why) {
                case TIMER, COUNTER -> "a CPU refuses to write " + a + ": write a variable that its program uses";
                case PARTIAL_OCTETS -> PARTIAL;
            });
        });
        S7Data whole = encode(a, v, charset);
        if (!a.type().hasLength()) {
            return List.of(new Part(a, whole));
        }
        int width = a.type() == S7Type.STRING ? 1 : 2;
        List<Part> parts = new ArrayList<>(a.count());
        for (int i = 0; i < a.count(); i++) {
            int from = i * a.elementOctets() + width;
            int length = width + width * ((String) v.elements().get(i)).length();
            parts.add(new Part(S7Address.octets(a.area(), a.dataBlock(), a.start() + from, length),
                    whole.slice(from, length)));
        }
        return parts;
    }

    /**
     * The lengths in front of the texts of an address.
     *
     * @param a the address
     * @return the octets of the two lengths of each element; empty when the type is not a text with a length
     */
    public static List<S7Address> headers(S7Address a) {
        if (!a.type().hasLength()) {
            return List.of();
        }
        int octets = a.type() == S7Type.STRING ? 2 : 4;
        return IntStream.range(0, a.count()).mapToObj(i -> S7Address.octets(a.area(), a.dataBlock(),
                a.start() + i * a.elementOctets(), octets)).toList();
    }

    /**
     * Checks that the CPU holds a text of the length of the address.
     *
     * @param a      the address
     * @param header the octets of one of its {@link #headers}
     * @throws TextLengthException if it does not
     */
    public static void checkHeader(S7Address a, S7Data header) {
        int width = header.length() / 2;
        int max = (int) header.unsigned(0, width);
        int current = (int) header.unsigned(width, width);
        if (max != a.length() || current > max) {
            throw new TextLengthException(a, max, current);
        }
    }

    /**
     * Encodes values for an address, with everything that a text has in memory: use {@link #parts} for a write in a CPU.
     *
     * @param a the address
     * @param v the values
     * @return the octets, as many as {@link S7Address#octets()}
     * @throws IllegalArgumentException if the type or the number of values is not that of the address, a text is longer
     *                                  than the address allows, or bits do not fill whole octets
     */
    public static S7Data encode(S7Address a, S7Value v) {
        return encode(a, v, StandardCharsets.ISO_8859_1);
    }

    /**
     * Encodes the values of an address.
     *
     * @param a       the address
     * @param v       the values
     * @param charset the character set of CHAR and STRING
     * @return the octets
     * @throws IllegalArgumentException if they do not go together
     */
    public static S7Data encode(S7Address a, S7Value v, Charset charset) {
        if (v.type() != a.type() || v.count() != a.count()) {
            throw new S7ValueException(S7ValueException.Reason.WRONG_KIND, a + " needs " + a.count() + " " + a.type() + ", not " + v.count() + " "
                    + v.type());
        }
        Writer w = new Writer();
        if (a.type() == S7Type.BOOL) {
            bits(a, v, w);
            return w.data();
        }
        for (Object o : v.elements()) {
            if (w.size() % 2 != 0 && a.type() == S7Type.STRING) {
                w.u8(0); // An element of an array starts at an even address.
            }
            element(a, o, w, charset);
        }
        return w.data();
    }

    private static void bits(S7Address a, S7Value v, Writer w) {
        if (v.count() == 1) {
            w.u8(v.asBoolean() ? 1 : 0);
            return;
        }
        if (a.bit() != 0 || v.count() % 8 != 0) {
            throw new IllegalArgumentException(PARTIAL);
        }
        for (int i = 0; i < v.count(); i += 8) {
            int octet = 0;
            for (int bit = 0; bit < 8; bit++) {
                octet |= (Boolean) v.elements().get(i + bit) ? 1 << bit : 0;
            }
            w.u8(octet);
        }
    }

    private static void element(S7Address a, Object o, Writer w, Charset charset) {
        switch (a.type()) {
            case BYTE, USINT, SINT -> w.u8(((Long) o).intValue());
            case WORD, UINT, INT -> w.u16(((Long) o).intValue());
            case DWORD, UDINT, DINT -> w.u32((Long) o);
            case LINT, LWORD, ULINT -> w.u64((Long) o);
            case REAL -> w.u32(Float.floatToIntBits(((Double) o).floatValue()));
            case LREAL -> w.u64(Double.doubleToLongBits((Double) o));
            case CHAR -> w.octets(octets((String) o, charset));
            case WCHAR -> w.u16(((String) o).charAt(0));
            case STRING -> {
                String s = fitting(a, (String) o);
                w.u8(a.length()).u8(s.length()).octets(octets(s, charset)).zeros(a.length() - s.length());
            }
            case WSTRING -> {
                String s = fitting(a, (String) o);
                w.u16(a.length()).u16(s.length());
                s.chars().forEach(w::u16);
                w.zeros(2 * (a.length() - s.length()));
            }
            case S5TIME, TIMER -> s5time((Duration) o, w);
            case TIME -> w.u32(((Duration) o).toMillis());
            case LTIME -> w.u64(((Duration) o).toNanos());
            case DATE -> w.u16((int) (((LocalDate) o).toEpochDay() - FIRST_DATE.toEpochDay()));
            case TIME_OF_DAY -> w.u32(((LocalTime) o).toNanoOfDay() / 1_000_000);
            case LTIME_OF_DAY -> w.u64(((LocalTime) o).toNanoOfDay());
            case DATE_AND_TIME -> Bcd.dateAndTime(w, (LocalDateTime) o);
            case LDT -> {
                LocalDateTime t = (LocalDateTime) o;
                w.u64(t.toEpochSecond(ZoneOffset.UTC) * NANOS + t.getNano());
            }
            case DTL -> {
                LocalDateTime t = (LocalDateTime) o;
                w.u16(t.getYear()).u8(t.getMonthValue()).u8(t.getDayOfMonth()).u8(Bcd.weekday(t.getDayOfWeek()))
                        .u8(t.getHour()).u8(t.getMinute()).u8(t.getSecond()).u32(t.getNano());
            }
            case COUNTER -> w.u16(Bcd.encode(((Long) o).intValue()));
            case BOOL -> throw new IllegalStateException("bits are not elements");
        }
    }

    private static String fitting(S7Address a, String s) {
        if (s.length() > a.length()) {
            throw new S7ValueException(S7ValueException.Reason.TEXT_TOO_LONG, "the text has " + s.length() + " characters, more than " + a + " allows");
        }
        return s;
    }

    private static void s5time(Duration d, Writer w) {
        long steps = d.toMillis() / 10;
        int base = 0;
        while (steps > 999) {
            steps /= 10;
            base++;
        }
        w.u16(base << 12 | Bcd.encode((int) steps));
    }
}
