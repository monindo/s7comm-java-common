package com.monindo.protocol.s7comm.codec;

import com.monindo.protocol.s7comm.MalformedMessageException;
import com.monindo.protocol.s7comm.S7Data;
import java.time.DateTimeException;
import java.time.DayOfWeek;
import java.time.LocalDateTime;

/** Numbers and dates in binary-coded decimal. */
public final class Bcd {

    /** CPUs send this octet in every century, and some servers refuse another one. */
    private static final int CENTURY = 0x19;

    private Bcd() {
    }

    /**
     * Reads digits.
     *
     * @param raw    the number that holds four bits for each digit
     * @param digits the number of digits, counted from the low end
     * @return the value
     * @throws MalformedMessageException if a digit is over 9
     */
    public static int decode(long raw, int digits) {
        int v = 0;
        for (int i = digits - 1; i >= 0; i--) {
            int digit = (int) (raw >> 4 * i) & 0xF;
            if (digit > 9) {
                throw new MalformedMessageException("wrong BCD digit");
            }
            v = v * 10 + digit;
        }
        return v;
    }

    /**
     * Writes digits.
     *
     * @param v the value, 0 to 9999
     * @return four bits for each digit
     */
    public static int encode(int v) {
        return v / 1000 % 10 << 12 | v / 100 % 10 << 8 | v / 10 % 10 << 4 | v % 10;
    }

    /**
     * Reads the 8 octets of a DATE_AND_TIME. The day of the week is not checked.
     *
     * @param d the octets
     * @return the date and time
     * @throws MalformedMessageException if a field is not valid
     */
    public static LocalDateTime dateAndTime(S7Data d) {
        Reader r = new Reader(d);
        int year = decode(r.u8(), 2);
        try {
            return LocalDateTime.of(year >= 90 ? 1900 + year : 2000 + year, decode(r.u8(), 2), decode(r.u8(), 2),
                    decode(r.u8(), 2), decode(r.u8(), 2), decode(r.u8(), 2), decode(r.u16() >> 4, 3) * 1_000_000);
        } catch (DateTimeException e) {
            throw new MalformedMessageException("wrong date or time");
        }
    }

    /**
     * Writes a DATE_AND_TIME.
     *
     * @param w the target
     * @param t the date and time, 1990 to 2089; digits under one millisecond are cut
     */
    public static void dateAndTime(Writer w, LocalDateTime t) {
        w.u8(encode(t.getYear() % 100)).u8(encode(t.getMonthValue())).u8(encode(t.getDayOfMonth()))
                .u8(encode(t.getHour())).u8(encode(t.getMinute())).u8(encode(t.getSecond()))
                .u16(encode(t.getNano() / 1_000_000) << 4 | weekday(t.getDayOfWeek()));
    }

    /**
     * The number of a day in the messages of a CPU.
     *
     * @param d the day
     * @return 1 for Sunday to 7 for Saturday
     */
    public static int weekday(DayOfWeek d) {
        return d.getValue() % 7 + 1;
    }

    /**
     * Reads the clock of a CPU.
     *
     * @param d the 10 octets: a reserved octet, a century that CPUs do not set right, and a DATE_AND_TIME
     * @return the date and time
     * @throws MalformedMessageException if a field is not valid
     */
    public static LocalDateTime clock(S7Data d) {
        if (d.length() != 10) {
            throw new MalformedMessageException("clock of a wrong length");
        }
        return dateAndTime(d.slice(2, 8));
    }

    /**
     * Writes the clock of a CPU.
     *
     * @param t the date and time, 1990 to 2089
     * @return the 10 octets
     */
    public static S7Data clock(LocalDateTime t) {
        Writer w = new Writer().u8(0).u8(CENTURY);
        dateAndTime(w, t);
        return w.data();
    }
}
