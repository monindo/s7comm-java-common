package com.monindo.protocol.s7comm;

import com.monindo.protocol.s7comm.S7ValueException.Reason;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Objects;

/**
 * One or more values of one {@link S7Type}. Instances are immutable.
 * <table class="striped">
 * <caption>The Java type of the elements</caption>
 * <thead><tr><th scope="col">Data types</th><th scope="col">Java type</th></tr></thead>
 * <tbody>
 * <tr><th scope="row">{@code BOOL}</th><td>{@link Boolean}</td></tr>
 * <tr><th scope="row">{@code BYTE} to {@code LWORD}, {@code SINT} to {@code ULINT}, {@code COUNTER}</th>
 *     <td>{@link Long}</td></tr>
 * <tr><th scope="row">{@code REAL}, {@code LREAL}</th><td>{@link Double}</td></tr>
 * <tr><th scope="row">{@code CHAR}, {@code WCHAR}, {@code STRING}, {@code WSTRING}</th><td>{@link String}</td></tr>
 * <tr><th scope="row">{@code S5TIME}, {@code TIME}, {@code LTIME}, {@code TIMER}</th><td>{@link Duration}</td></tr>
 * <tr><th scope="row">{@code DATE}</th><td>{@link LocalDate}</td></tr>
 * <tr><th scope="row">{@code TIME_OF_DAY}, {@code LTIME_OF_DAY}</th><td>{@link LocalTime}</td></tr>
 * <tr><th scope="row">{@code DATE_AND_TIME}, {@code LDT}, {@code DTL}</th><td>{@link LocalDateTime}</td></tr>
 * </tbody>
 * </table>
 *
 * <p>A factory refuses a value that the type cannot hold exactly. It never rounds, except the conversion of a
 * {@code double} to a {@code REAL}, which has 24 bits of precision.
 * {@snippet class=JavadocSnippetsTest region=values}
 */
public final class S7Value {

    private static final LocalDate FIRST_DATE = LocalDate.of(1990, 1, 1);
    /** The last date of a DATE: 65535 days after the first one. */
    private static final LocalDate LAST_DATE = FIRST_DATE.plusDays(0xFFFF);
    private static final Duration LAST_S5TIME = Duration.ofSeconds(9_990);

    /** From milliseconds to nanoseconds. */
    private static final int NANO_DIGITS = 6;
    /** More digits than the largest integer of a CPU has. */
    private static final int MOST_DIGITS = 20;
    private static final BigInteger MIN_LONG = BigInteger.valueOf(Long.MIN_VALUE);
    private static final BigInteger MAX_LONG = BigInteger.valueOf(Long.MAX_VALUE);

    private final S7Type type;
    private final List<Object> elements;

    private S7Value(S7Type type, List<Object> elements) {
        this.type = type;
        this.elements = elements;
    }

    /**
     * Returns values of one type.
     *
     * @param type     the data type
     * @param elements one value or more, each of the Java type that the class description gives. An integer can be any
     *                 of {@link Long}, {@link Integer}, {@link Short} and {@link Byte}, and a floating point number
     *                 can also be a {@link Float}.
     * @return the values
     * @throws IllegalArgumentException if there is no value, or a {@link S7ValueException} if the type cannot hold one of
     *                                  them
     */
    public static S7Value of(S7Type type, Collection<?> elements) {
        Objects.requireNonNull(type, "type");
        if (elements.isEmpty()) {
            throw new IllegalArgumentException("no value");
        }
        List<Object> checked = new ArrayList<>(elements.size());
        for (Object o : elements) {
            checked.add(check(type, Objects.requireNonNull(o, "element")));
        }
        return new S7Value(type, List.copyOf(checked));
    }

    /**
     * Returns values of one type.
     *
     * @param type     the data type
     * @param elements one value or more, as in {@link #of(S7Type, Collection)}
     * @return the values
     * @throws IllegalArgumentException if there is no value, or the type cannot hold one of them
     */
    public static S7Value of(S7Type type, Object... elements) {
        return of(type, Arrays.asList(elements));
    }

    /**
     * Returns a {@link S7Type#BOOL}.
     *
     * @param value the value
     * @return the value
     */
    public static S7Value bool(boolean value) {
        return new S7Value(S7Type.BOOL, List.of(value));
    }

    /**
     * Returns an {@link S7Type#INT}.
     *
     * @param value the value, -32768 to 32767
     * @return the value
     * @throws IllegalArgumentException if the value is out of the range
     */
    public static S7Value int16(int value) {
        return of(S7Type.INT, (Object) value);
    }

    /**
     * Returns a {@link S7Type#DINT}.
     *
     * @param value the value
     * @return the value
     */
    public static S7Value dint(int value) {
        return of(S7Type.DINT, (Object) value);
    }

    /**
     * Returns a {@link S7Type#REAL}.
     *
     * @param value the value
     * @return the value
     */
    public static S7Value real(float value) {
        return of(S7Type.REAL, (Object) value);
    }

    /**
     * Returns a {@link S7Type#STRING}.
     *
     * @param value the text
     * @return the value
     * @throws S7ValueException if the text has more than 254 characters
     */
    public static S7Value string(String value) {
        return of(S7Type.STRING, (Object) value);
    }

    /**
     * Returns octets.
     *
     * @param data the octets, one or more
     * @return a value of type {@link S7Type#BYTE} with one element for each octet
     * @throws IllegalArgumentException if the data is empty
     */
    public static S7Value bytes(S7Data data) {
        List<Object> l = new ArrayList<>(data.length());
        for (byte b : data.bytes()) {
            l.add((long) (b & 0xFF));
        }
        return of(S7Type.BYTE, l);
    }

    /**
     * Returns the value of an address from an exact number. {@link #asDecimal()} is the way back.
     * {@snippet class=JavadocSnippetsTest region=decimals}
     *
     * <p>A {@link S7Type#BOOL} is 0 or 1. A duration is in milliseconds; an {@link S7Type#LTIME} can have six decimals. A
     * {@link S7Type#REAL} or {@link S7Type#LREAL} takes the nearest value that it has. All others are never rounded.
     *
     * @param address the address, with one value
     * @param number  the number
     * @return the value, of the type of the address
     * @throws S7ValueException if the type is a text or a date, if the address has several values, or if the type cannot
     *                          hold the number
     */
    public static S7Value of(S7Address address, BigDecimal number) {
        S7Type type = address.type();
        Objects.requireNonNull(number, "number");
        if (address.count() != 1) {
            throw new S7ValueException(Reason.WRONG_KIND, address + " needs " + address.count() + " values, not one number");
        }
        return new S7Value(type, List.of(switch (type.kind()) {
            case BOOLEAN -> whole(type, number, 0, BigInteger.ZERO, BigInteger.ONE).signum() != 0;
            case INTEGER -> integer(type, number);
            case REAL -> {
                double v = type == S7Type.REAL ? number.floatValue() : number.doubleValue();
                if (Double.isInfinite(v)) {
                    throw refused(Reason.OUT_OF_RANGE, type, "a number that is too large");
                }
                yield v;
            }
            case DURATION -> duration(type, Duration.ofNanos(whole(type, number, NANO_DIGITS, MIN_LONG, MAX_LONG)
                    .longValue()));
            case TEXT, DATE, TIME, DATE_TIME -> throw new S7ValueException(Reason.WRONG_KIND, "a " + type
                    + " is not a number");
        }));
    }

    private static Long integer(S7Type type, BigDecimal number) {
        int bits = 8 * type.octets();
        BigInteger half = BigInteger.ONE.shiftLeft(bits - 1);
        return switch (type) {
            case COUNTER -> whole(type, number, 0, BigInteger.ZERO, BigInteger.valueOf(999)).longValue();
            case SINT, INT, DINT, LINT -> whole(type, number, 0, half.negate(), half.subtract(BigInteger.ONE)).longValue();
            default -> whole(type, number, 0, BigInteger.ZERO, half.shiftLeft(1).subtract(BigInteger.ONE)).longValue();
        };
    }

    /** The number with its point moved to the right, as an integer. It never expands a very large or small number. */
    private static BigInteger whole(S7Type type, BigDecimal number, int digits, BigInteger min, BigInteger max) {
        if (number.signum() == 0) {
            return BigInteger.ZERO;
        }
        BigDecimal d = number.stripTrailingZeros();
        if ((long) d.precision() - d.scale() + digits > MOST_DIGITS) {
            throw refused(Reason.OUT_OF_RANGE, type, "a number that is too large");
        }
        if (d.scale() > digits) {
            throw refused(Reason.NOT_EXACT, type, "a number with more decimals");
        }
        BigInteger v = d.scaleByPowerOfTen(digits).toBigIntegerExact();
        if (v.compareTo(min) < 0 || v.compareTo(max) > 0) {
            throw refused(Reason.OUT_OF_RANGE, type, number.toPlainString());
        }
        return v;
    }

    private static Object check(S7Type type, Object o) {
        return switch (type.kind()) {
            case BOOLEAN -> cast(type, o, Boolean.class);
            case INTEGER -> integer(type, o);
            case REAL -> real(type, o);
            case TEXT -> text(type, cast(type, o, String.class));
            case DURATION -> duration(type, cast(type, o, Duration.class));
            case DATE -> {
                LocalDate d = cast(type, o, LocalDate.class);
                yield require(!d.isBefore(FIRST_DATE) && !d.isAfter(LAST_DATE), true, type, d);
            }
            case TIME -> {
                LocalTime t = cast(type, o, LocalTime.class);
                yield require(true, type == S7Type.LTIME_OF_DAY || t.getNano() % 1_000_000 == 0, type, t);
            }
            case DATE_TIME -> dateTime(type, cast(type, o, LocalDateTime.class));
        };
    }

    private static S7ValueException refused(Reason reason, S7Type type, Object value) {
        return new S7ValueException(reason, "a " + type + (reason == Reason.NOT_EXACT
                ? " cannot hold this value exactly: " : " cannot hold this value: ") + value);
    }

    private static <T> T require(boolean inRange, boolean exact, S7Type type, T value) {
        if (!inRange || !exact) {
            throw refused(inRange ? Reason.NOT_EXACT : Reason.OUT_OF_RANGE, type, value);
        }
        return value;
    }

    private static <T> T cast(S7Type type, Object o, Class<T> c) {
        if (!c.isInstance(o)) {
            throw new S7ValueException(Reason.WRONG_KIND, "a " + type + " needs a " + c.getSimpleName() + ", not a "
                    + o.getClass().getSimpleName());
        }
        return c.cast(o);
    }

    private static Long integer(S7Type type, Object o) {
        if (!(o instanceof Long || o instanceof Integer || o instanceof Short || o instanceof Byte)) {
            throw new S7ValueException(Reason.WRONG_KIND, "a " + type + " needs a Long, not a " + o.getClass().getSimpleName());
        }
        long v = ((Number) o).longValue();
        boolean ok = switch (type) {
            case SINT -> v >= Byte.MIN_VALUE && v <= Byte.MAX_VALUE;
            case INT -> v >= Short.MIN_VALUE && v <= Short.MAX_VALUE;
            case DINT -> v >= Integer.MIN_VALUE && v <= Integer.MAX_VALUE;
            case COUNTER -> v >= 0 && v <= 999;
            case LINT, LWORD, ULINT -> true;
            default -> v >= 0 && v < 1L << 8 * type.octets();
        };
        return require(ok, true, type, v);
    }

    private static Double real(S7Type type, Object o) {
        if (!(o instanceof Double || o instanceof Float)) {
            throw new S7ValueException(Reason.WRONG_KIND, "a " + type + " needs a Double, not a " + o.getClass().getSimpleName());
        }
        double v = ((Number) o).doubleValue();
        if (type == S7Type.REAL) {
            float f = (float) v;
            require(!Float.isInfinite(f) || Double.isInfinite(v), true, type, v);
            return (double) f;
        }
        return v;
    }

    private static String text(S7Type type, String s) {
        int max = type == S7Type.STRING ? S7Address.MAX_STRING : S7Address.MAX_WSTRING;
        if (type.hasLength() ? s.length() > max : s.length() != 1) {
            throw new S7ValueException(Reason.TEXT_TOO_LONG, "wrong number of characters for a " + type + ": "
                    + s.length());
        }
        return s;
    }

    private static Duration duration(S7Type type, Duration d) {
        return switch (type) {
            case LTIME -> require(d.compareTo(Duration.ofNanos(Long.MIN_VALUE)) >= 0
                    && d.compareTo(Duration.ofNanos(Long.MAX_VALUE)) <= 0, true, type, d);
            case TIME -> require(d.compareTo(Duration.ofMillis(Integer.MIN_VALUE)) >= 0
                    && d.compareTo(Duration.ofMillis(Integer.MAX_VALUE)) <= 0, d.getNano() % 1_000_000 == 0, type, d);
            // Three digits and a base of 10 ms, 100 ms, 1 s or 10 s.
            default -> {
                boolean inRange = !d.isNegative() && d.compareTo(LAST_S5TIME) <= 0;
                yield require(inRange, inRange && d.getNano() % 10_000_000 == 0
                        && d.toMillis() % s5Base(d.toMillis()) == 0, type, d);
            }
        };
    }

    /** The smallest base, in milliseconds, whose 999 steps reach the duration. */
    private static long s5Base(long millis) {
        long base = 10;
        while (millis > 999 * base) {
            base *= 10;
        }
        return base;
    }

    private static LocalDateTime dateTime(S7Type type, LocalDateTime t) {
        return type == S7Type.DATE_AND_TIME
                ? require(t.getYear() >= 1990 && t.getYear() <= 2089, t.getNano() % 1_000_000 == 0, type, t)
                : require(t.getYear() >= 1970 && t.isBefore(LocalDateTime.of(2262, 4, 11, 23, 47, 16)), true, type, t);
    }

    /**
     * Returns the data type.
     *
     * @return the type
     */
    public S7Type type() {
        return type;
    }

    /**
     * Returns the number of values.
     *
     * @return the number, 1 or more
     */
    public int count() {
        return elements.size();
    }

    /**
     * Returns all values. A {@link S7Type#ULINT} or {@link S7Type#LWORD} above {@link Long#MAX_VALUE} is a negative
     * {@link Long} here, with the same bits.
     *
     * @return the values, not modifiable
     */
    public List<Object> elements() {
        return List.copyOf(elements);
    }

    private <T> T single(Class<T> c) {
        if (elements.size() != 1) {
            throw new IllegalStateException("there are " + elements.size() + " values: use elements()");
        }
        if (!c.isInstance(elements.get(0))) {
            throw new IllegalStateException("a " + type + " is not a " + c.getSimpleName());
        }
        return c.cast(elements.get(0));
    }

    /**
     * Returns the single value as a boolean.
     *
     * @return the value
     * @throws IllegalStateException if the type is not {@link S7Type#BOOL}, or there is more than one value
     */
    public boolean asBoolean() {
        return single(Boolean.class);
    }

    /**
     * Returns the single value as an integer.
     *
     * @return the value
     * @throws IllegalStateException if the type is not an integer type, or there is more than one value
     * @throws S7ValueException      if a {@link S7Type#ULINT} or {@link S7Type#LWORD} is above {@link Long#MAX_VALUE}: use
     *                               {@link #asDecimal()}
     */
    public long asLong() {
        long v = single(Long.class);
        if (v < 0 && unsigned64()) {
            throw new S7ValueException(Reason.OUT_OF_RANGE, "the " + type + " is too large for a long: use asDecimal()");
        }
        return v;
    }

    /**
     * Returns the single value as a number. An integer of more than 53 bits gives the nearest number: use
     * {@link #asDecimal()} for the exact one.
     *
     * @return the value
     * @throws IllegalStateException if the type is not a number, or there is more than one value
     */
    public double asDouble() {
        Number n = single(Number.class);
        return n instanceof Long l && unsigned64() ? unsigned(l).doubleValue() : n.doubleValue();
    }

    /**
     * Returns the single value as an exact number. {@link #of(S7Address, BigDecimal)} is the way back.
     *
     * <p>A {@link S7Type#BOOL} is 0 or 1. A duration is in milliseconds. A {@link S7Type#REAL} or {@link S7Type#LREAL}
     * gives the shortest decimal number that means the same value: 0.1, and not 0.100000001490116.
     *
     * @return the number
     * @throws S7ValueException      if the type is a text or a date, or the value is NaN or an infinity; see
     *                               {@link #isFinite()}
     * @throws IllegalStateException if there is more than one value
     */
    public BigDecimal asDecimal() {
        return switch (single(Object.class)) {
            case Boolean b -> b ? BigDecimal.ONE : BigDecimal.ZERO;
            case Long l -> unsigned64() ? unsigned(l) : BigDecimal.valueOf(l);
            case Double d when !isFinite() -> throw new S7ValueException(Reason.NOT_FINITE, "the " + type
                    + " is not a finite number");
            case Double d -> new BigDecimal(type == S7Type.REAL ? Float.toString(d.floatValue()) : Double.toString(d));
            case Duration d -> {
                BigDecimal ms = BigDecimal.valueOf(d.toNanos(), NANO_DIGITS).stripTrailingZeros();
                yield ms.scale() < 0 ? ms.setScale(0) : ms;
            }
            default -> throw new S7ValueException(Reason.WRONG_KIND, "a " + type + " is not a number");
        };
    }

    /**
     * Tells whether no value is NaN or an infinity.
     *
     * @return {@code false} if a {@link S7Type#REAL} or {@link S7Type#LREAL} is NaN or an infinity
     */
    public boolean isFinite() {
        return elements.stream().noneMatch(e -> e instanceof Double d && (d.isNaN() || d.isInfinite()));
    }

    private boolean unsigned64() {
        return type == S7Type.ULINT || type == S7Type.LWORD;
    }

    private static BigDecimal unsigned(long v) {
        return new BigDecimal(Long.toUnsignedString(v));
    }

    /**
     * Returns the text. The characters of several {@link S7Type#CHAR} or {@link S7Type#WCHAR} make one text.
     *
     * @return the text
     * @throws IllegalStateException if the type is not a text type, or there is more than one {@link S7Type#STRING} or
     *                               {@link S7Type#WSTRING}
     */
    public String asText() {
        if (type == S7Type.CHAR || type == S7Type.WCHAR) {
            StringBuilder sb = new StringBuilder(elements.size());
            elements.forEach(sb::append);
            return sb.toString();
        }
        return single(String.class);
    }

    /**
     * Returns the single value as a duration.
     *
     * @return the value
     * @throws IllegalStateException if the type is not a duration, or there is more than one value
     */
    public Duration asDuration() {
        return single(Duration.class);
    }

    /**
     * Returns the single value as a date and time.
     *
     * @return the value
     * @throws IllegalStateException if the type is not a date and time, or there is more than one value
     */
    public LocalDateTime asDateTime() {
        return single(LocalDateTime.class);
    }

    /**
     * Returns the values of type {@link S7Type#BYTE} as octets.
     *
     * @return the octets
     * @throws IllegalStateException if the type is not {@link S7Type#BYTE}
     */
    public S7Data asData() {
        if (type != S7Type.BYTE) {
            throw new IllegalStateException("a " + type + " is not a BYTE");
        }
        byte[] b = new byte[elements.size()];
        for (int i = 0; i < b.length; i++) {
            b[i] = ((Long) elements.get(i)).byteValue();
        }
        return S7Data.of(b);
    }

    /**
     * Compares the type and the values.
     *
     * @param other the object to compare
     * @return {@code true} if {@code other} has the same type and the same values
     */
    @Override
    public boolean equals(Object other) {
        return other instanceof S7Value v && type == v.type && elements.equals(v.elements);
    }

    /**
     * Returns a hash code of the type and the values.
     *
     * @return the hash code
     */
    @Override
    public int hashCode() {
        return 31 * type.hashCode() + elements.hashCode();
    }

    /**
     * Returns the type and the number of values, for example {@code S7Value[REAL, 10 values]}. The text never holds the
     * values, because they can come from a peer.
     *
     * @return the text
     */
    @Override
    public String toString() {
        return "S7Value[" + type + ", " + elements.size() + (elements.size() == 1 ? " value]" : " values]");
    }
}
