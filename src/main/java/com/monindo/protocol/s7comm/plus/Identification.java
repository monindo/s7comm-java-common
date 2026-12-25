package com.monindo.protocol.s7comm.plus;

import com.monindo.protocol.s7comm.CpuIdentity;
import com.monindo.protocol.s7comm.MalformedMessageException;
import com.monindo.protocol.s7comm.S7Data;
import com.monindo.protocol.s7comm.codec.Reader;
import com.monindo.protocol.s7comm.codec.Writer;
import com.monindo.protocol.s7comm.support.Diagnostics;
import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Identification record 0 of a CPU. */
public final class Identification {

    private static final int BLOCK = 0x0020;
    private static final int ORDER = 20;
    private static final int SERIAL = 16;
    private static final Pattern FIRMWARE = Pattern.compile("([A-Z]?)(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})");

    private Identification() {
    }

    private static String text(Reader r, int length) {
        return Diagnostics.sanitize(new String(r.octets(length).bytes(), StandardCharsets.ISO_8859_1)
                .replace('\0', ' ').strip());
    }

    /**
     * Reads the record.
     *
     * @param record the octets
     * @return the identity; what the record does not hold is empty
     * @throws MalformedMessageException if it is another record
     */
    public static CpuIdentity decode(S7Data record) {
        Reader r = new Reader(record);
        if (r.u16() != BLOCK) {
            throw new MalformedMessageException("not the identification record");
        }
        r.skip(6);
        String order = text(r, ORDER);
        String serial = text(r, SERIAL);
        r.skip(2);
        int letter = r.u8();
        String prefix = letter == 'V' || letter < 'A' || letter > 'Z' ? "" : String.valueOf((char) letter);
        String firmware = prefix + r.u8() + "." + r.u8() + "." + r.u8();
        return new CpuIdentity(order, firmware, "", "", "", serial, "");
    }

    /**
     * Writes the record.
     *
     * @param cpu the identity; a firmware that is not of the form {@code 1.2.3} becomes 0
     * @return the octets
     */
    public static S7Data encode(CpuIdentity cpu) {
        Writer w = new Writer().u16(BLOCK).u16(0x38).u8(1).u8(0).u16(42).text(cpu.orderNumber(), ORDER, ' ')
                .text(cpu.serialNumber(), SERIAL, ' ').u16(1);
        Matcher m = FIRMWARE.matcher(cpu.firmware());
        if (m.matches()) {
            w.u8(m.group(1).isEmpty() ? 'V' : m.group(1).charAt(0)).u8(Integer.parseInt(m.group(2))).u8(Integer.parseInt(m.group(3)))
                    .u8(Integer.parseInt(m.group(4)));
        } else {
            w.u8('V').zeros(3);
        }
        return w.zeros(10).data();
    }
}
