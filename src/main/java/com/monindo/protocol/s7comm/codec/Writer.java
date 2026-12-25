package com.monindo.protocol.s7comm.codec;

import com.monindo.protocol.s7comm.S7Data;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;

/** Writes big-endian fields. Used by one thread. */
public final class Writer {

    private final ByteArrayOutputStream out = new ByteArrayOutputStream(64);

    /** A writer without octets. */
    public Writer() {
        // Nothing to set.
    }

    /**
     * Writes one octet.
     *
     * @param v the value; the low 8 bits count
     * @return this
     */
    public Writer u8(int v) {
        out.write(v);
        return this;
    }

    /**
     * Writes 16 bits.
     *
     * @param v the value; the low 16 bits count
     * @return this
     */
    public Writer u16(int v) {
        return u8(v >> 8).u8(v);
    }

    /**
     * Writes 32 bits.
     *
     * @param v the value; the low 32 bits count
     * @return this
     */
    public Writer u32(long v) {
        return u16((int) (v >> 16)).u16((int) v);
    }

    /**
     * Writes 64 bits.
     *
     * @param v the value
     * @return this
     */
    public Writer u64(long v) {
        return u32(v >> 32).u32(v);
    }

    /**
     * Writes octets.
     *
     * @param d the octets
     * @return this
     */
    public Writer octets(S7Data d) {
        out.writeBytes(d.bytes());
        return this;
    }

    /**
     * Writes zeros.
     *
     * @param count the number of octets
     * @return this
     */
    public Writer zeros(int count) {
        out.writeBytes(new byte[count]);
        return this;
    }

    /**
     * Writes text as ISO 8859-1.
     *
     * @param s the text
     * @return this
     */
    public Writer text(String s) {
        out.writeBytes(s.getBytes(StandardCharsets.ISO_8859_1));
        return this;
    }

    /**
     * Writes text in a field of fixed size. A longer text is cut.
     *
     * @param s    the text
     * @param size the number of octets
     * @param fill the octet that fills the field
     * @return this
     */
    public Writer text(String s, int size, int fill) {
        byte[] b = s.getBytes(StandardCharsets.ISO_8859_1);
        for (int i = 0; i < size; i++) {
            u8(i < b.length ? b[i] : fill);
        }
        return this;
    }

    /** {@return the number of octets written} */
    public int size() {
        return out.size();
    }

    /** {@return the octets written} */
    public S7Data data() {
        return S7Data.of(out.toByteArray());
    }
}
