package com.monindo.protocol.s7comm;

import java.util.Arrays;
import java.util.HexFormat;

/**
 * An immutable run of octets, in the order of the memory of the CPU. S7 numbers are big-endian:
 * {@link #unsigned(int, int)} reads them.
 *
 * <p>{@link #of(byte[])} and {@link #bytes()} copy the array, so no caller can change the octets of an instance.
 * {@link #toString()} gives the length only, so that a log does not hold data from a peer. Use {@link #hex()} when you
 * want to see the octets.
 * {@snippet class=JavadocSnippetsTest region=data}
 */
public final class S7Data {

    private static final S7Data EMPTY = new S7Data(new byte[0]);

    private final byte[] octets;

    private S7Data(byte[] octets) {
        this.octets = octets;
    }

    /**
     * Returns data that holds a copy of the octets. A later change of the array does not change the data.
     *
     * @param octets the octets, copied
     * @return the data
     */
    public static S7Data of(byte[] octets) {
        return octets.length == 0 ? EMPTY : new S7Data(octets.clone());
    }

    /**
     * Returns the octets that a hexadecimal text gives.
     *
     * @param hex an even number of hexadecimal digits, without separators
     * @return the data
     * @throws IllegalArgumentException if the text is not hexadecimal
     */
    public static S7Data ofHex(String hex) {
        return of(HexFormat.of().parseHex(hex));
    }

    /**
     * Returns data with no octet.
     *
     * @return the empty data
     */
    public static S7Data empty() {
        return EMPTY;
    }

    /**
     * Returns a copy of the octets.
     *
     * @return the octets
     */
    public byte[] bytes() {
        return octets.clone();
    }

    /**
     * Returns the number of octets.
     *
     * @return the length
     */
    public int length() {
        return octets.length;
    }

    /**
     * Returns a part of the data.
     *
     * @param offset index of the first octet, from 0
     * @param length number of octets
     * @return the part
     * @throws MalformedMessageException if the part does not lie fully inside the data
     */
    public S7Data slice(int offset, int length) {
        if (offset < 0 || length < 0 || offset > octets.length - length) {
            throw new MalformedMessageException("part outside the data");
        }
        return length == 0 ? EMPTY : new S7Data(Arrays.copyOfRange(octets, offset, offset + length));
    }

    /**
     * Reads an unsigned big-endian number: the octet at {@code offset} is the most significant one.
     *
     * @param offset index of the first octet, from 0
     * @param size   number of octets, 1 to 4
     * @return the value, 0 to 0xFFFF_FFFF
     * @throws MalformedMessageException if the value does not lie fully inside the data, or if {@code size} is not
     *                                   1 to 4
     */
    public long unsigned(int offset, int size) {
        if (offset < 0 || size < 1 || size > 4 || offset > octets.length - size) {
            throw new MalformedMessageException("value outside the data");
        }
        long v = 0;
        for (int i = 0; i < size; i++) {
            v = v << 8 | octets[offset + i] & 0xFF;
        }
        return v;
    }

    /**
     * Returns the octets as lower-case hexadecimal.
     *
     * @return the hexadecimal text
     */
    public String hex() {
        return HexFormat.of().formatHex(octets);
    }

    /**
     * Compares the octets.
     *
     * @param other the object to compare
     * @return {@code true} if {@code other} is an {@code S7Data} with the same octets in the same order
     */
    @Override
    public boolean equals(Object other) {
        return other instanceof S7Data d && Arrays.equals(octets, d.octets);
    }

    /**
     * Returns a hash code of the octets.
     *
     * @return the hash code
     */
    @Override
    public int hashCode() {
        return Arrays.hashCode(octets);
    }

    /**
     * Returns the length, for example {@code S7Data[4 octets]}. The text never holds the octets.
     *
     * @return the text
     */
    @Override
    public String toString() {
        return "S7Data[" + octets.length + " octets]";
    }
}
