package com.monindo.protocol.s7comm.codec;

import com.monindo.protocol.s7comm.MalformedMessageException;
import com.monindo.protocol.s7comm.S7Data;

/** Reads big-endian fields. Each read checks what remains first. Used by one thread. */
public final class Reader {

    private final S7Data data;
    private int position;

    /**
     * A reader at the start of the data.
     *
     * @param data the data
     */
    public Reader(S7Data data) {
        this.data = data;
    }

    /** {@return the number of octets that remain} */
    public int remaining() {
        return data.length() - position;
    }

    /** {@return the number of octets that were read} */
    public int position() {
        return position;
    }

    /**
     * Gives octets that were read already.
     *
     * @param from the {@link #position()} before them
     * @return the octets from there to the present position
     */
    public S7Data since(int from) {
        return data.slice(from, position - from);
    }

    /** {@return the next octet} */
    public int u8() {
        return (int) number(1);
    }

    /** {@return the next 16-bit number} */
    public int u16() {
        return (int) number(2);
    }

    /** {@return the next 32-bit number} */
    public long u32() {
        return number(4);
    }

    /**
     * Reads a number.
     *
     * @param size the number of octets, 1 to 4
     * @return the number
     */
    public long number(int size) {
        require(size);
        long v = data.unsigned(position, size);
        position += size;
        return v;
    }

    /**
     * Reads octets.
     *
     * @param length the number of octets
     * @return the octets
     */
    public S7Data octets(int length) {
        require(length);
        S7Data d = data.slice(position, length);
        position += length;
        return d;
    }

    /** {@return the octets that remain} */
    public S7Data rest() {
        return octets(remaining());
    }

    /**
     * Skips octets.
     *
     * @param length the number of octets
     */
    public void skip(int length) {
        require(length);
        position += length;
    }

    private void require(int length) {
        if (length < 0 || length > remaining()) {
            throw new MalformedMessageException("message cut short");
        }
    }
}
